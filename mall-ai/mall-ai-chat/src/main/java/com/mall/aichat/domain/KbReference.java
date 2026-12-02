package com.mall.aichat.domain;

/**
 * 知识库检索引用信息
 * <p>描述本次检索命中的具体来源，例如“应用《xx知识库》- xx分块”，供前端展示引用来源。</p>
 *
 * @param knowledgeId   知识库ID
 * @param knowledgeName 知识库名称
 * @param documentName  文档名称（向量库 metadata 中的 filename）
 * @param chunkId       分块ID（与 kb_document_chunk、向量库 UUID 一致）
 * @param content       分块内容摘要
 * @author mall
 */
public record KbReference(
    String knowledgeId,
    String knowledgeName,
    String documentName,
    String chunkId,
    String content
) {
}
