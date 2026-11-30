package com.mall.aichat.service.impl;

import com.mall.aichat.chunker.DocumentChunkPipeline;
import com.mall.aichat.domain.KbDocument;
import com.mall.aichat.domain.KbDocumentChunk;
import com.mall.aichat.extractor.ExtractorFactory;
import com.mall.aichat.mapper.KbDocumentMapper;
import com.mall.aichat.service.IKbDocumentChunkService;
import com.mall.aichat.service.IKbDocumentService;
import com.mall.common.core.constant.Constants;
import com.mall.common.core.domain.R;
import com.mall.common.core.utils.DateUtils;
import com.mall.common.core.utils.StringUtils;
import com.mall.common.core.utils.uuid.IdUtils;
import com.mall.system.api.RemoteFileService;
import com.mall.system.api.domain.SysFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/**
 * 知识库文档 Service 业务层处理
 *
 * @author mall
 * @date 2026-07-05
 */
@Service
public class KbDocumentServiceImpl implements IKbDocumentService {
    private static final Logger log = LoggerFactory.getLogger(KbDocumentServiceImpl.class);

    @Autowired
    private KbDocumentMapper kbDocumentMapper;

    @Autowired(required = false)
    @Qualifier("knowledgeVectorStore")
    private VectorStore knowledgeVectorStore;

    @Autowired
    private IKbDocumentChunkService iKbDocumentChunkService;

    @Autowired
    private RemoteFileService remoteFileService;

    @Autowired
    private ExtractorFactory extractorFactory;

    @Autowired
    private DocumentChunkPipeline documentChunkPipeline;

    @Autowired
    private PlatformTransactionManager transactionManager;

    /**
     * 是否压缩中文字符间的多余空格（OCR 噪声清理）。
     * 该规则会破坏 markdown 表格 / 行内代码的空格语义，结构化入库场景可关闭。
     */
    @Value("${clean.compress-chinese-space:true}")
    private boolean compressChineseSpace;

    /**
     * 查询知识库文档
     *
     * @param id 知识库文档主键
     * @return 知识库文档
     */
    @Override
    public KbDocument selectKbDocumentById(String id) {
        return kbDocumentMapper.selectKbDocumentById(id);
    }

    /**
     * 查询知识库文档列表
     *
     * @param kbDocument 知识库文档
     * @return 知识库文档
     */
    @Override
    public List<KbDocument> selectKbDocumentList(KbDocument kbDocument) {
        return kbDocumentMapper.selectKbDocumentList(kbDocument);
    }

    /**
     * 新增知识库文档
     * <p>不使用类级长事务：文档行先行提交，处理失败时"失败"状态才能持久化
     * （原实现失败状态随事务回滚丢失）；切片写库在独立事务中先于向量写入提交，
     * 避免向量库不可回滚的写入先于 DB 提交而产生孤儿向量。</p>
     */
    @Override
    public int insertKbDocument(KbDocument kbDocument) {
        kbDocument.setCreateTime(DateUtils.getNowDate());
        kbDocument.setId(IdUtils.fastUUID());
        int i = kbDocumentMapper.insertKbDocument(kbDocument);
        try {
            processDocument(kbDocument);
        } catch (Exception e) {
            log.error("文档处理失败，清理已写入的半成品数据：id={}", kbDocument.getId(), e);
            cleanupFailedDocument(kbDocument);
            throw new RuntimeException("文档处理失败", e);
        }
        return i;
    }

    /**
     * 文档处理主流程：远程下载 -> 解析提取 -> 内容清洗 -> 结构化分块 -> 落库。
     * 任一步失败抛出异常，由调用方统一清理并标记失败状态。
     */
    private void processDocument(KbDocument kbDocument) throws Exception {
        // 获取并解析文件
        R<SysFile> fileR = remoteFileService.getFile(kbDocument.getFilePath());
        if (fileR.getCode() != Constants.SUCCESS || fileR.getData() == null) {
            throw new RuntimeException("远程获取文件失败：" + (fileR.getMsg() != null ? fileR.getMsg() : "未知错误"));
        }

        String fileUrl = fileR.getData().getUrl();
        // 提取纯文本/Markdown 内容（本地路径直接读，MinIO 等 HTTP URL 先下载到临时文件）
        String rawContent = extractContent(fileUrl);
        if (StringUtils.isEmpty(rawContent)) {
            throw new RuntimeException("文档内容提取失败，内容为空");
        }

        // 占位文案契约校验：PdfExtractor 失败/超限时返回占位串，非空会绕过 isEmpty 判断
        if (rawContent.startsWith("[文档解析失败]")) {
            throw new RuntimeException("文档解析失败：" + rawContent);
        }

        // 内容清洗 (移除冗余标签)
        String cleanedContent = this.cleanContent(rawContent);
        if (StringUtils.isEmpty(cleanedContent)) {
            throw new RuntimeException("文档内容清洗后为空");
        }

        // 切分：结构化分块优先（标题/水平线/代码块/表格），无结构时智能切分兜底。
        // metadata（knowledgeId/filename/source/category/title）已随 Document 带上
        List<Document> chunks = documentChunkPipeline.toChunks(cleanedContent, kbDocument);
        if (chunks.isEmpty()) {
            throw new RuntimeException("文档切分结果为空");
        }

        // 同步 MySQL Chunk 记录：独立事务一次性提交，全部成功才落库，避免中途失败留下半库脏数据
        List<KbDocumentChunk> dbChunks = chunks.stream().map(chunk -> {
            KbDocumentChunk dbChunk = new KbDocumentChunk();
            dbChunk.setId(chunk.getId());
            dbChunk.setDocumentId(kbDocument.getId());
            dbChunk.setKnowledgeId(kbDocument.getKnowledgeId());
            dbChunk.setContent(chunk.getText());
            // 切片继承文档的创建人，保证审计字段一致
            dbChunk.setCreateBy(kbDocument.getCreateBy());
            return dbChunk;
        }).toList();

        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
            dbChunks.forEach(iKbDocumentChunkService::insertKbDocumentChunk));

        // 向量写入放在 DB 提交之后：VectorStore 不可回滚，先写向量再写库会在 DB 失败时留下孤儿向量
        if (knowledgeVectorStore != null) {
            knowledgeVectorStore.add(chunks);
        } else {
            log.warn("VectorStore 未配置，跳过向量化步骤。");
        }
    }

    /**
     * 提取文件内容：本地路径直接读取；MinIO 等对象存储返回的是 HTTP URL，
     * 先下载到临时文件再解析（直接按本地路径读取会失败）。临时文件解析后立即删除。
     */
    private String extractContent(String fileUrl) throws Exception {
        if (fileUrl.startsWith("http://") || fileUrl.startsWith("https://")) {
            Path tempFile = Files.createTempFile("kb-doc-", null);
            try {
                downloadToFile(fileUrl, tempFile);
                String filename = fileUrl.substring(fileUrl.lastIndexOf('/') + 1);
                return extractorFactory.extract(new FileSystemResource(tempFile.toFile()), filename);
            } finally {
                Files.deleteIfExists(tempFile);
            }
        }
        FileSystemResource fileResource = new FileSystemResource(fileUrl);
        return extractorFactory.extract(fileResource, fileResource.getFilename());
    }

    /** 下载远程文件到本地（显式超时，防止挂死；直接写盘避免大文件占内存） */
    private void downloadToFile(String url, Path target) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(30))
            .build();
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(Duration.ofMinutes(10))
            .GET()
            .build();
        HttpResponse<Path> response = client.send(request, HttpResponse.BodyHandlers.ofFile(target));
        if (response.statusCode() != 200) {
            throw new IOException("下载文件失败，状态码: " + response.statusCode());
        }
    }

    /**
     * 失败清理：删除本文件已写入的 MySQL 切片与向量（按 ID 幂等删除，未写入时是 no-op），
     * 并把文档置为失败状态。文档行此前已提交，状态更新不会再被回滚。
     */
    private void cleanupFailedDocument(KbDocument kbDocument) {
        try {
            KbDocumentChunk query = new KbDocumentChunk();
            query.setDocumentId(kbDocument.getId());
            List<KbDocumentChunk> leftovers = iKbDocumentChunkService.selectKbDocumentChunkList(query);
            if (!leftovers.isEmpty()) {
                String[] ids = leftovers.stream().map(KbDocumentChunk::getId).toArray(String[]::new);
                iKbDocumentChunkService.deleteKbDocumentChunkByIds(ids);
            }
            kbDocument.setStatus(1L); // 失败
            kbDocumentMapper.updateKbDocument(kbDocument);
        } catch (Exception cleanupEx) {
            log.error("失败清理执行异常，需人工核对残留数据：id={}", kbDocument.getId(), cleanupEx);
        }
    }

    @Override
    public List<KbDocument> selectDocumentsByTags(String tags, String kbType, String status) {
        return kbDocumentMapper.selectDocumentsByTags(tags, kbType, status);
    }

    @Override
    public List<KbDocument> selectDocumentsByKbType(String kbType, String status) {
        return kbDocumentMapper.selectDocumentsByKbType(kbType, status);
    }

    /**
     * 规则清洗：处理明显的 OCR 噪声
     */
    private String cleanContent(String rawText) {
        if (rawText == null) return "";

        // 1. 移除 MinerU 等工具的特殊标签
        String cleanedText = rawText.replaceAll("(<\\|txt_contd_tgt\\|>|<\\|txt_contd_src\\|>)+", "");

        // 2. 移除仅含数字的独立行 (通常是页码)
        cleanedText = cleanedText.replaceAll("(?m)^\\s*\\d+\\s*$", "");

        // 3. 【新增】移除常见的 OCR 噪声字符，如连续的乱码符号
        cleanedText = cleanedText.replaceAll("[■□▲△○●⊛※]{2,}", "");

        // 4. 处理 OCR 常见的多余空格，特别是中文字符之间的空格（可配置，避免破坏表格/行内代码空格语义）
        if (compressChineseSpace) {
            cleanedText = cleanedText.replaceAll("([\\u4e00-\\u9fa5])\\s+([\\u4e00-\\u9fa5])", "$1$2");
        }

        // 5. Word 物理分页标记转 markdown 水平线：配合 extract.page-break-mark=true 使用，
        //    --- 会被 MarkdownDocumentReader 的 withHorizontalRuleCreateDocument(true) 识别为切块边界
        cleanedText = cleanedText.replace("\n[分页]\n\n", "\n\n---\n\n");

        // 6. 规范化空行
        cleanedText = cleanedText.replaceAll("\\n{3,}", "\n\n");

        return cleanedText.trim();
    }

    /**
     * 修改知识库文档
     *
     * @param kbDocument 知识库文档
     * @return 结果
     */
    @Override
    public int updateKbDocument(KbDocument kbDocument) {
        return kbDocumentMapper.updateKbDocument(kbDocument);
    }

    /**
     * 批量删除知识库文档
     *
     * @param ids 需要删除的知识库文档主键
     * @return 结果
     */
    @Override
    public int deleteKbDocumentByIds(String[] ids) {
        for (String id : ids) {
            KbDocument kbDocument = this.selectKbDocumentById(id);
            remoteFileService.delete(kbDocument.getFilePath());

            KbDocumentChunk kbDocumentChunk = new KbDocumentChunk();
            kbDocumentChunk.setDocumentId(id);
            List<KbDocumentChunk> kbDocumentChunks = iKbDocumentChunkService.selectKbDocumentChunkList(kbDocumentChunk);
            if (!kbDocumentChunks.isEmpty()) {
                iKbDocumentChunkService.deleteKbDocumentChunkByIds(kbDocumentChunks.stream().map(KbDocumentChunk::getId).toArray(String[]::new));
            }
        }
        return kbDocumentMapper.deleteKbDocumentByIds(ids);
    }

    /**
     * 删除知识库文档信息
     *
     * @param id 知识库文档主键
     * @return 结果
     */
    @Override
    public int deleteKbDocumentById(String id) {
        return kbDocumentMapper.deleteKbDocumentById(id);
    }

    @Override
    public int deleteKbDocumentByKnowledgeIds(String[] knowledgeIds) {
        KbDocument kbDocument = new KbDocument();
        for (String knowledgeId : knowledgeIds) {
            kbDocument.setKnowledgeId(knowledgeId);
            List<KbDocument> kbDocuments = this.selectKbDocumentList(kbDocument);
            for (KbDocument document : kbDocuments) {
                remoteFileService.delete(document.getFilePath());
            }
        }

        int i = kbDocumentMapper.deleteKbDocumentByKnowledgeIds(knowledgeIds);

        iKbDocumentChunkService.deleteKbDocumentChunkByKnowledgeIds(knowledgeIds);
        return i;
    }
}
