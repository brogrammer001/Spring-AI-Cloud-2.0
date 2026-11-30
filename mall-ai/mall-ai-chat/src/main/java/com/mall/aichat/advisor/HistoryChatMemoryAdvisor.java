package com.mall.aichat.advisor;

import com.mall.aichat.config.AgentEventSinkManager;
import com.mall.aichat.domain.AiAgentToolCallLog;
import com.mall.aichat.domain.SysChatHistory;
import com.mall.aichat.service.IAiAgentToolCallLogService;
import com.mall.aichat.service.ISysChatHistoryService;
import com.mall.aichat.service.impl.ChatHistoryRecorder;
import com.mall.common.core.constant.Constants;
import com.mall.common.core.utils.DateUtils;
import com.mall.common.core.utils.uuid.IdUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientMessageAggregator;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.*;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.util.*;
import java.util.stream.Stream;

public class HistoryChatMemoryAdvisor implements BaseChatMemoryAdvisor {

    private static final Logger log = LoggerFactory.getLogger(HistoryChatMemoryAdvisor.class);

    private int order;

    private StringRedisTemplate stringRedisTemplate;

    private ISysChatHistoryService sysChatHistoryService;

    private AgentEventSinkManager agentEventSinkManager;

    private IAiAgentToolCallLogService logService;

    /** mcp.client.enabled 配置：false 时不推送工具调用事件 */
    private boolean mcpEnabled;

    /** 用户ID上下文 key：Spring AI 2.1 移除了 SessionMemoryAdvisor.USER_ID_CONTEXT_KEY，改为本地约定 */
    public static final String USER_ID_CONTEXT_KEY = "chat.user.id";

    /** 一轮对话ID上下文 key：与入口 ChatRequest.messageId 对齐，用于消息落库幂等与失败态回放 */
    public static final String MESSAGE_ID_CONTEXT_KEY = "chat.message.id";

    private JsonMapper jsonMapper = JsonMapper.builder().build();

    public HistoryChatMemoryAdvisor(int order, StringRedisTemplate stringRedisTemplate, ISysChatHistoryService sysChatHistoryService,
                                    AgentEventSinkManager agentEventSinkManager, IAiAgentToolCallLogService logService,
                                    boolean mcpEnabled) {
        this.order = order;
        this.stringRedisTemplate = stringRedisTemplate;
        this.sysChatHistoryService = sysChatHistoryService;
        this.logService = logService;
        this.agentEventSinkManager = agentEventSinkManager;
        this.mcpEnabled = mcpEnabled;
    }

    @Override
    public String getName() {
        return "全量消息存储";
    }

    @Override
    public int getOrder() {
        return order;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        // 1. 获取会话ID
        String conversationId = getConversationId(request.context());
        return Mono.just(request)
            .publishOn(BaseAdvisor.DEFAULT_SCHEDULER)
            .map(chatClientRequest -> this.before(chatClientRequest, chain))
            .flatMapMany(chain::nextStream)
            .flatMap(chatClientResponse -> {
                if (chatClientResponse.chatResponse() == null || chatClientResponse.chatResponse().getResults().isEmpty()) {
                    return Flux.just(chatClientResponse);
                }

                Generation generation = chatClientResponse.chatResponse().getResults().getFirst();

                // 1. 拦截大模型发起的工具调用指令
                AssistantMessage am = generation.getOutput();
                // mcp.client.enabled=false 时不推送工具调用事件
                if (mcpEnabled && am.hasToolCalls()) {
                    // 遍历推送所有工具调用的 calling 状态，避免并行工具只推送第一个
                    am.getToolCalls().forEach(toolCall ->
                        agentEventSinkManager.emitThought(conversationId, toolCall.name()));
                }
                return Flux.just(chatClientResponse);
            })
            .transform(flux -> new ChatClientMessageAggregator().aggregateChatClientResponse(flux,
                chatClientResponse -> this.after(chatClientResponse, chain)));
    }

    @Override
    public ChatClientRequest before(ChatClientRequest chatClientRequest, AdvisorChain advisorChain) {
        // 用户消息已在请求入口（ChatHistoryRecorder）先落库（PENDING），此处不再重复写入，避免双写。
        // Advisor 之前的环节（RAG / 向量记忆 / 工具检索 / Prompt 拉取）抛异常时，提问也不会丢失。
        return chatClientRequest;
    }

    @Override
    public ChatClientResponse after(ChatClientResponse chatClientResponse, AdvisorChain advisorChain) {
        String conversationId = getConversationId(chatClientResponse.context());

        String userId = Objects.requireNonNull(chatClientResponse.context().get(USER_ID_CONTEXT_KEY)).toString();

        Object rawMessageId = chatClientResponse.context().get(MESSAGE_ID_CONTEXT_KEY);
        String messageId = rawMessageId == null ? null : rawMessageId.toString();

        List<Message> assistantMessages = new ArrayList<>();
        if (chatClientResponse.chatResponse() != null) {
            // 本 Advisor 位于工具调用内循环（order 150 > ToolCallingAdvisor 的 HIGHEST_PRECEDENCE+300），
            // 只处理各轮迭代的模型响应；returnDirect 结果由外层的 ReturnDirectChatMemoryAdvisor 单独落库
            assistantMessages = chatClientResponse.chatResponse().getResults().stream()
                .map(g -> (Message) g.getOutput())
                .toList();
        }
        this.saveHistory(conversationId, messageId, assistantMessages);
        this.saveToolCallLog(conversationId, userId, assistantMessages);
        return chatClientResponse;
    }


    private void saveToolCallLog(String conversationId, String userId, List<Message> messageList) {
        List<AiAgentToolCallLog> list = messageList.stream()
            .filter(message -> (message instanceof AssistantMessage am && am.hasToolCalls()) || message instanceof ToolResponseMessage)
            .filter(message -> !StringUtils.hasText(message.getText()))
            .flatMap(message -> {
                if (message instanceof AssistantMessage) {
                    List<AssistantMessage.ToolCall> toolCalls = ((AssistantMessage) message).getToolCalls();
                    return toolCalls.stream().map(toolCall -> {
                        AiAgentToolCallLog pendingLog = new AiAgentToolCallLog();
                        pendingLog.setCallId(UUID.randomUUID().toString());
                        pendingLog.setConversationId(conversationId);
                        pendingLog.setUserId(Long.valueOf(userId));
                        pendingLog.setToolName(toolCall.name());
                        pendingLog.setToolParams(toolCall.arguments());
                        pendingLog.setResultRef(messageDataToJson(message));
                        pendingLog.setStatus("SUCCESS");
                        pendingLog.setCreateTime(DateUtils.getNowDate());
                        pendingLog.setCreateBy(userId);
                        return pendingLog;
                    });
                }

                if (message instanceof ToolResponseMessage) {
                    List<ToolResponseMessage.ToolResponse> toolCalls = ((ToolResponseMessage) message).getResponses();
                    return toolCalls.stream().map(toolCall -> {
                        AiAgentToolCallLog pendingLog = new AiAgentToolCallLog();
                        pendingLog.setCallId(UUID.randomUUID().toString());
                        pendingLog.setConversationId(conversationId);
                        pendingLog.setUserId(Long.valueOf(userId));
                        pendingLog.setToolName(toolCall.name());
                        pendingLog.setResultDigest(toolCall.responseData());
                        pendingLog.setResultRef(messageDataToJson(message));
                        pendingLog.setStatus("SUCCESS");
                        pendingLog.setCreateTime(DateUtils.getNowDate());
                        pendingLog.setCreateBy(userId);
                        return pendingLog;
                    });
                }

                return Stream.empty();
            }).toList();

        if (list.isEmpty()) return;
        logService.saveBatch(list);
    }

    @Nullable
    private String toJson(@Nullable Object value) {
        if (value == null) {
            return null;
        }
        try {
            return this.jsonMapper.writeValueAsString(value);
        }
        catch (JacksonException ex) {
            throw new IllegalStateException("Failed to serialize value to JSON", ex);
        }
    }

    /**
     * Serializes type-specific {@link Message} payload to JSON:
     * <ul>
     * <li>{@link AssistantMessage} with tool calls → JSON array of tool calls</li>
     * <li>{@link ToolResponseMessage} → JSON array of tool responses</li>
     * <li>All other types → {@code null}</li>
     * </ul>
     */
    @Nullable private String messageDataToJson(Message message) {
        if (message instanceof AssistantMessage am && am.hasToolCalls()) {
            return toJson(am.getToolCalls());
        }
        if (message instanceof ToolResponseMessage trm) {
            return toJson(trm.getResponses());
        }
        return null;
    }

    private void saveHistory(String conversationId, String messageId, List<Message> messageList) {
        try {
            List<SysChatHistory> list = new ArrayList<>();
            Map<String, Integer> typeCounters = new HashMap<>();
            for (Message message : messageList) {
                if (!StringUtils.hasText(message.getText())) {
                    continue;
                }
                String type = message.getMessageType().getValue();
                SysChatHistory history = new SysChatHistory();
                history.setId(IdUtils.fastUUID());
                history.setConversationId(conversationId);
                history.setMessageId(resolveMessageId(conversationId, messageId, type, typeCounters));
                history.setTimestamp(new Date());
                history.setType(type);
                history.setStatus(ChatHistoryRecorder.STATUS_SUCCESS);
                history.setSequenceId(nextSequenceId(conversationId));
                history.setCreateTime(DateUtils.getNowDate());
                history.setContent(message.getText());
                list.add(history);
            }

            if (list.isEmpty()) return;
            try {
                sysChatHistoryService.saveBatch(list);
            } catch (DuplicateKeyException duplicate) {
                // 并发/重复写入命中唯一键：追加短后缀重试一次，避免整批消息丢失
                list.forEach(item -> item.setMessageId(item.getMessageId() + "#" + IdUtils.fastUUID().substring(0, 8)));
                sysChatHistoryService.saveBatch(list);
            }
        } catch (Exception e) {
            // 落库失败不能影响对话主链路，只记录定位信息
            log.error("[ChatHistory] 助手消息落库失败 conversationId={}, messageId={}", conversationId, messageId, e);
        }
    }

    /**
     * 同一轮次可能包含多条同类型消息（工具多轮迭代），仅首条复用轮次ID，其余追加后缀避免唯一键冲突
     */
    private String resolveMessageId(String conversationId, String messageId, String type, Map<String, Integer> typeCounters) {
        if (!StringUtils.hasText(messageId)) {
            return null;
        }
        int index = typeCounters.merge(type, 1, Integer::sum);
        if (index == 1 && !sysChatHistoryService.existsByMessage(conversationId, messageId, type)) {
            return messageId;
        }
        return messageId + "#" + index + "-" + IdUtils.fastUUID().substring(0, 8);
    }

    /**
     * 轮次序号：Redis 不可用时降级为时间戳，避免整条消息因序号失败而丢失
     */
    private Long nextSequenceId(String conversationId) {
        try {
            return stringRedisTemplate.opsForValue().increment(Constants.SEQ_CHAT_MEMORY_KEY_PREFIX + conversationId);
        } catch (Exception e) {
            log.warn("[ChatHistory] Redis 序列号获取失败，降级为时间戳 conversationId={}", conversationId, e);
            return System.currentTimeMillis();
        }
    }

    public static HistoryChatMemoryAdvisor.Builder builder(ISysChatHistoryService sysChatHistoryService, StringRedisTemplate stringRedisTemplate,
                                                           AgentEventSinkManager agentEventSinkManager, IAiAgentToolCallLogService logService,
                                                           boolean mcpEnabled) {
        return new HistoryChatMemoryAdvisor.Builder(sysChatHistoryService, stringRedisTemplate, agentEventSinkManager, logService, mcpEnabled);
    }

    public static final class Builder {

        private int order = Advisor.DEFAULT_CHAT_MEMORY_PRECEDENCE_ORDER;

        private StringRedisTemplate stringRedisTemplate;

        private ISysChatHistoryService sysChatHistoryService;

        private AgentEventSinkManager agentEventSinkManager;

        private IAiAgentToolCallLogService logService;

        private boolean mcpEnabled;

        private Builder(ISysChatHistoryService sysChatHistoryService, StringRedisTemplate stringRedisTemplate,
                        AgentEventSinkManager agentEventSinkManager, IAiAgentToolCallLogService logService,
                        boolean mcpEnabled) {
            Assert.notNull(sysChatHistoryService, "chatMemory cannot be null");
            this.agentEventSinkManager = agentEventSinkManager;
            this.sysChatHistoryService = sysChatHistoryService;
            this.stringRedisTemplate = stringRedisTemplate;
            this.logService = logService;
            this.mcpEnabled = mcpEnabled;
        }

        /**
         * Set the order.
         *
         * @param order the order
         * @return the builder
         */
        public HistoryChatMemoryAdvisor.Builder order(int order) {
            this.order = order;
            return this;
        }

        /**
         * Build the advisor.
         *
         * @return the advisor
         */
        public HistoryChatMemoryAdvisor build() {
            return new HistoryChatMemoryAdvisor(this.order, this.stringRedisTemplate, this.sysChatHistoryService, this.agentEventSinkManager, this.logService, this.mcpEnabled);
        }

    }
}