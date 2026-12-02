package com.mall.aichat.domain;

import java.util.List;

/**
 * 知识库检索结果
 *
 * @param context    拼接后用于注入提示词的上下文文本
 * @param references 命中的知识库引用信息
 * @author mall
 */
public record RagRetrieveResult(String context, List<KbReference> references) {

    /** 空结果（未检索到内容） */
    public static RagRetrieveResult empty() {
        return new RagRetrieveResult("", List.of());
    }
}
