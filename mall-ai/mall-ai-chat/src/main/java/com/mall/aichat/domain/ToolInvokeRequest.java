package com.mall.aichat.domain;

import java.util.Map;

/**
 * 工具直连执行请求
 * <p>前端在确认卡片点击"同意"、或表单补充字段提交时使用：
 * 此时工具名与参数已确定，无需再走 RAG 检索与 ToolSearch 选型，
 * 直接按 toolName + arguments 调用目标工具。</p>
 *
 * @author mall
 */
public class ToolInvokeRequest {

    /** 会话ID（必填，用于历史与会话上下文补偿） */
    private String conversationId;

    /** 工具名（必填，可传真实名或去掉连接名前缀的短名） */
    private String toolName;

    /** 工具入参（确认场景已含 confirmed=true；表单场景为合并后的完整入参） */
    private Map<String, Object> arguments;

    /** 写入历史记录的用户消息文案（可选，缺省自动生成） */
    private String userMessage;

    /** 本轮请求追踪ID（可选，缺省自动生成，用于串联工具调用审计日志） */
    private String traceId;

    public String getConversationId() {
        return conversationId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public String getToolName() {
        return toolName;
    }

    public void setToolName(String toolName) {
        this.toolName = toolName;
    }

    public Map<String, Object> getArguments() {
        return arguments;
    }

    public void setArguments(Map<String, Object> arguments) {
        this.arguments = arguments;
    }

    public String getUserMessage() {
        return userMessage;
    }

    public void setUserMessage(String userMessage) {
        this.userMessage = userMessage;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }
}
