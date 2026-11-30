package com.mall.aichat.service.impl;

import com.mall.aichat.domain.KbDocumentChunk;
import com.mall.aichat.mapper.KbDocumentChunkMapper;
import com.mall.aichat.service.IKbDocumentChunkService;
import com.mall.common.core.utils.DateUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 文档切片Service业务层处理
 * 
 * @author mall
 * @date 2026-07-05
 */
@Service
public class KbDocumentChunkServiceImpl implements IKbDocumentChunkService 
{
    private static final Logger log = LoggerFactory.getLogger(KbDocumentChunkServiceImpl.class);

    @Autowired
    private KbDocumentChunkMapper kbDocumentChunkMapper;

    @Autowired(required = false)
    @Qualifier("knowledgeVectorStore")
    private VectorStore knowledgeVectorStore;

    /**
     * 查询文档切片
     * 
     * @param id 文档切片主键
     * @return 文档切片
     */
    @Override
    public KbDocumentChunk selectKbDocumentChunkById(String id)
    {
        return kbDocumentChunkMapper.selectKbDocumentChunkById(id);
    }

    /**
     * 查询文档切片列表
     * 
     * @param kbDocumentChunk 文档切片
     * @return 文档切片
     */
    @Override
    public List<KbDocumentChunk> selectKbDocumentChunkList(KbDocumentChunk kbDocumentChunk)
    {
        return kbDocumentChunkMapper.selectKbDocumentChunkList(kbDocumentChunk);
    }

    /**
     * 新增文档切片
     * 
     * @param kbDocumentChunk 文档切片
     * @return 结果
     */
    @Override
    public int insertKbDocumentChunk(KbDocumentChunk kbDocumentChunk)
    {
        kbDocumentChunk.setCreateTime(DateUtils.getNowDate());
        return kbDocumentChunkMapper.insertKbDocumentChunk(kbDocumentChunk);
    }

    /**
     * 修改文档切片
     * 
     * @param kbDocumentChunk 文档切片
     * @return 结果
     */
    @Override
    public int updateKbDocumentChunk(KbDocumentChunk kbDocumentChunk)
    {
        return kbDocumentChunkMapper.updateKbDocumentChunk(kbDocumentChunk);
    }

    /**
     * 批量删除文档切片
     * 
     * @param ids 需要删除的文档切片主键
     * @return 结果
     */
    @Override
    public int deleteKbDocumentChunkByIds(String[] ids) {
        int i = kbDocumentChunkMapper.deleteKbDocumentChunkByIds(ids);
        deleteVectors(List.of(ids));
        return i;
    }

    /**
     * 删除文档切片信息
     * 
     * @param id 文档切片主键
     * @return 结果
     */
    @Override
    public int deleteKbDocumentChunkById(String id)
    {
        int i = kbDocumentChunkMapper.deleteKbDocumentChunkById(id);
        // 与批量删除保持一致：向量库同步清理，防止残留孤儿向量被检索命中
        deleteVectors(List.of(id));
        return i;
    }

    @Override
    public int deleteKbDocumentChunkByKnowledgeIds(String[] knowledgeIds) {
        int i = kbDocumentChunkMapper.deleteKbDocumentChunkByKnowledgeIds(knowledgeIds);
        if (knowledgeVectorStore != null) {
            try {
                // 构建过滤条件：meta_knowledge_id == knowledgeId
                FilterExpressionBuilder b = new FilterExpressionBuilder();
                knowledgeVectorStore.delete(b.in("knowledgeId", knowledgeIds).build());
            } catch (Exception e) {
                log.error("向量库按知识库删除切片失败：{}", (Object) knowledgeIds, e);
            }
        }
        return i;
    }

    /**
     * 向量库删除：未配置 VectorStore 时跳过（NPE 防护）；删除失败仅记录日志，不影响主删除流程
     */
    private void deleteVectors(List<String> ids) {
        if (knowledgeVectorStore == null) {
            return;
        }
        try {
            knowledgeVectorStore.delete(ids);
        } catch (Exception e) {
            log.error("向量库删除切片失败：{}", ids, e);
        }
    }
}
