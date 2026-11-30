package com.mall.aichat.domain;

import com.baomidou.mybatisplus.annotation.TableField;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mall.common.core.annotation.Excel;
import com.mall.common.core.web.domain.BaseEntity;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;

import java.util.Date;
import java.util.List;

/**
 * 【请填写功能名称】对象 sys_chat_history
 *
 * @author mall
 * @date 2026-07-04
 */
public class SysChatHistory extends BaseEntity {
    private static final long serialVersionUID = 1L;

    /**
     * id
     */
    @Excel(name = "id")
    private String id;

    /**
     * 会话ID
     */
    @Excel(name = "会话ID")
    private String conversationId;

    /**
     * 消息内容
     */
    @Excel(name = "消息内容")
    private String content;

    /**
     * 消息类型：USER / ASSISTANT
     */
    @Excel(name = "消息类型：USER / ASSISTANT")
    private String type;

    /**
     * 时间戳
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    @Excel(name = "时间戳", width = 30, dateFormat = "yyyy-MM-dd HH:mm:ss")
    private Date timestamp;

    /**
     * 排序
     */
    @Excel(name = "排序")
    private Long sequenceId;

    /**
     * 一轮对话ID：USER / ASSISTANT 两行共用，用于幂等去重与失败态回放
     */
    @Excel(name = "对话轮次ID")
    private String messageId;

    /**
     * 消息状态：PENDING（已提交未完成）/ SUCCESS / FAILED
     */
    @Excel(name = "消息状态")
    private String status;

    /**
     * 失败原因摘要（status=FAILED 时有值）
     */
    @Excel(name = "失败原因")
    private String errorMsg;

    @TableField(exist = false)
    private String userName;

    /**
     * 本条消息对应的工具调用明细（前端展示详细执行过程用，非表字段）
     */
    @TableField(exist = false)
    private List<AiAgentToolCallLog> toolCallLogs;

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    public List<AiAgentToolCallLog> getToolCallLogs() {
        return toolCallLogs;
    }

    public void setToolCallLogs(List<AiAgentToolCallLog> toolCallLogs) {
        this.toolCallLogs = toolCallLogs;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public String getConversationId() {
        return conversationId;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getContent() {
        return content;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getType() {
        return type;
    }

    public void setTimestamp(Date timestamp) {
        this.timestamp = timestamp;
    }

    public Date getTimestamp() {
        return timestamp;
    }

    public void setSequenceId(Long sequenceId) {
        this.sequenceId = sequenceId;
    }

    public Long getSequenceId() {
        return sequenceId;
    }

    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getErrorMsg() {
        return errorMsg;
    }

    public void setErrorMsg(String errorMsg) {
        this.errorMsg = errorMsg;
    }

    @Override
    public String toString() {
        return new ToStringBuilder(this, ToStringStyle.MULTI_LINE_STYLE)
            .append("id", getId())
            .append("conversationId", getConversationId())
            .append("messageId", getMessageId())
            .append("content", getContent())
            .append("type", getType())
            .append("status", getStatus())
            .append("errorMsg", getErrorMsg())
            .append("timestamp", getTimestamp())
            .append("sequenceId", getSequenceId())
            .append("createBy", getCreateBy())
            .append("createTime", getCreateTime())
            .append("updateBy", getUpdateBy())
            .append("updateTime", getUpdateTime())
            .toString();
    }
}
