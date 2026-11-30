package com.mall.aichat.service.impl;

import com.mall.aichat.domain.SysChatHistory;
import com.mall.aichat.service.ISysChatHistoryService;
import com.mall.common.core.constant.Constants;
import com.mall.common.core.utils.DateUtils;
import com.mall.common.core.utils.uuid.IdUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Date;

/**
 * 聊天历史落库器
 * <p>把“用户消息落库”从 Advisor 链中剥离出来：在请求入口（订阅 LLM 之前）先写一条
 * PENDING 的用户消息，随后由流程完成/失败事件更新状态。</p>
 * <p>这样即使 Advisor 之前的环节（RAG 检索、向量记忆、工具检索、Prompt 拉取等）抛出异常，
 * 或客户端中途断开，用户提问也不会在历史记录中丢失。</p>
 *
 * @author mall
 */
@Service
public class ChatHistoryRecorder {

    private static final Logger log = LoggerFactory.getLogger(ChatHistoryRecorder.class);

    /** 用户消息类型 */
    public static final String TYPE_USER = "USER";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_FAILED = "FAILED";

    /** 与 sys_chat_history.error_msg 列长度保持一致 */
    private static final int ERROR_MSG_MAX_LEN = 500;

    private final ISysChatHistoryService sysChatHistoryService;

    private final StringRedisTemplate stringRedisTemplate;

    public ChatHistoryRecorder(ISysChatHistoryService sysChatHistoryService,
                               StringRedisTemplate stringRedisTemplate) {
        this.sysChatHistoryService = sysChatHistoryService;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * 入口先落用户消息（PENDING）。写库失败只记录日志，不影响对话主链路。
     */
    public void recordUserMessage(String conversationId, String userId, String messageId, String question) {
        if (!StringUtils.hasText(conversationId) || !StringUtils.hasText(messageId) || !StringUtils.hasText(question)) {
            return;
        }
        try {
            // 幂等：同一轮次已落库则跳过（重试/重复触发场景）
            if (sysChatHistoryService.existsByMessage(conversationId, messageId, TYPE_USER)) {
                return;
            }
            SysChatHistory history = new SysChatHistory();
            history.setId(IdUtils.fastUUID());
            history.setConversationId(conversationId);
            history.setMessageId(messageId);
            history.setContent(question);
            history.setType(TYPE_USER);
            history.setStatus(STATUS_PENDING);
            history.setTimestamp(new Date());
            history.setSequenceId(nextSequenceId(conversationId));
            history.setCreateTime(DateUtils.getNowDate());
            history.setCreateBy(userId);
            sysChatHistoryService.insertSysChatHistory(history);
        } catch (DuplicateKeyException e) {
            log.debug("[ChatHistory] 用户消息已存在（幂等跳过） conversationId={}, messageId={}", conversationId, messageId);
        } catch (Exception e) {
            log.error("[ChatHistory] 用户消息落库失败 conversationId={}, messageId={}", conversationId, messageId, e);
        }
    }

    /**
     * 本轮对话正常结束：用户消息置为 SUCCESS
     */
    public void markUserSuccess(String conversationId, String messageId) {
        updateStatus(conversationId, messageId, STATUS_SUCCESS, null);
    }

    /**
     * 本轮对话失败/中断：用户消息置为 FAILED，并记录原因摘要
     */
    public void markUserFailed(String conversationId, String messageId, Throwable error) {
        updateStatus(conversationId, messageId, STATUS_FAILED, error == null ? null : error.getMessage());
    }

    public void markUserFailed(String conversationId, String messageId, String reason) {
        updateStatus(conversationId, messageId, STATUS_FAILED, reason);
    }

    private void updateStatus(String conversationId, String messageId, String status, String errorMsg) {
        if (!StringUtils.hasText(conversationId) || !StringUtils.hasText(messageId)) {
            return;
        }
        try {
            // 仅 PENDING -> 终态，重复调用天然幂等
            sysChatHistoryService.updateStatusByMessage(conversationId, messageId, TYPE_USER, status, truncate(errorMsg));
        } catch (Exception e) {
            log.error("[ChatHistory] 更新消息状态失败 conversationId={}, messageId={}, status={}", conversationId, messageId, status, e);
        }
    }

    /**
     * 轮次序号：优先 Redis 自增；Redis 不可用时降级为时间戳，避免整条消息因序号失败而丢失
     */
    private Long nextSequenceId(String conversationId) {
        try {
            return stringRedisTemplate.opsForValue().increment(Constants.SEQ_CHAT_MEMORY_KEY_PREFIX + conversationId);
        } catch (Exception e) {
            log.warn("[ChatHistory] Redis 序列号获取失败，降级为时间戳 conversationId={}", conversationId, e);
            return System.currentTimeMillis();
        }
    }

    private String truncate(String errorMsg) {
        if (errorMsg == null) {
            return null;
        }
        return errorMsg.length() > ERROR_MSG_MAX_LEN ? errorMsg.substring(0, ERROR_MSG_MAX_LEN) : errorMsg;
    }
}
