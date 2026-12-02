package com.mall.aichat.advisor;

import com.mall.aichat.config.AgentEventSinkManager;
import com.mall.aichat.constant.ChatConstants;
import com.mall.aichat.domain.RagRetrieveResult;
import com.mall.aichat.service.impl.RagRetrieveContextService;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientMessageAggregator;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.*;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import static com.mall.aichat.constant.ChatConstants.*;

/**
 * 知识库上下文查询 Advisor
 * <p>
 * 参考 {@link VectorStoreChatMemoryAdvisor} 的 Advisor 模式，将知识库查询逻辑收敛到
 * 请求链路中：在进入模型之前检索知识库相关片段，注入系统提示词，并通过
 * {@link AgentEventSinkManager} 推送 RAG 检索状态事件（start / success / empty）。
 * <p>
 * 检索实现统一委托给 {@link RagRetrieveContextService}，与外部检索 API 保持同一套逻辑；
 * success 事件会额外携带引用信息（知识库名称 / 文档 / 分块摘要），供前端展示“引用了哪个知识库的哪个分块”。
 */
public class RagContextQueryAdvisor implements BaseChatMemoryAdvisor {

    private final Logger log = LoggerFactory.getLogger(RagContextQueryAdvisor.class);

    /** 默认知识库类型：10-通用知识 */
    private static final String DEFAULT_KB_TYPE = "10";

    private final int order;

    private final Scheduler scheduler;

    private final RagRetrieveContextService ragRetrieveContextService;

    private final AgentEventSinkManager agentEventSinkManager;

    /** vectorstore.enabled 配置：false 时不推送 RAG 检索开始事件、不执行知识库检索 */
    private final boolean vectorStoreEnabled;

    private RagContextQueryAdvisor(int order,
                                   Scheduler scheduler,
                                   RagRetrieveContextService ragRetrieveContextService,
                                   AgentEventSinkManager agentEventSinkManager,
                                   boolean vectorStoreEnabled) {
        Assert.notNull(scheduler, "scheduler cannot be null");
        Assert.notNull(ragRetrieveContextService, "ragRetrieveContextService cannot be null");
        Assert.notNull(agentEventSinkManager, "agentEventSinkManager cannot be null");
        this.order = order;
        this.scheduler = scheduler;
        this.ragRetrieveContextService = ragRetrieveContextService;
        this.agentEventSinkManager = agentEventSinkManager;
        this.vectorStoreEnabled = vectorStoreEnabled;
    }

    public static Builder builder(RagRetrieveContextService ragRetrieveContextService,
                                  AgentEventSinkManager agentEventSinkManager,
                                  boolean vectorStoreEnabled) {
        return new Builder(ragRetrieveContextService, agentEventSinkManager, vectorStoreEnabled);
    }

    @Override
    public int getOrder() {
        return this.order;
    }

    @Override
    public Scheduler getScheduler() {
        return this.scheduler;
    }

    /**
     * 进入模型之前：检索知识库相关片段注入系统提示词，并推送 RAG 检索状态事件。
     * <p>检索是增强项而非必需项：向量库不可用或检索失败时降级为无知识继续对话，不中断整个请求</p>
     */
    @Override
    public ChatClientRequest before(ChatClientRequest request, AdvisorChain advisorChain) {
        String conversationId = getConversationId(request.context());
        String query = Objects.requireNonNullElse(request.prompt().getUserMessage().getText(), "");
        String kbType = getKbType(request.context());

        // vectorstore.enabled=false 时跳过整个 RAG 检索（不推送 RAG 检索开始事件、不检索知识库）
        if (!vectorStoreEnabled) {
            log.info("[RAG检索] vectorstore.enabled=false，跳过 RAG 检索，不推送 RAG 检索开始事件");
            return request;
        }

        // 检查 context 中是否已有本次请求的 RAG 检索结果缓存。
        // tool-calling 循环中 Advisor 链会重复执行（LLM 返回工具调用 → 执行工具 → 重新走 Advisor 链），
        // 若不做缓存，同一请求会对知识库重复检索并重复推送 rag_retrieve 事件。
        @SuppressWarnings("unchecked")
        Map<String, String> cache = (Map<String, String>) request.context().get(CTX_RAG_RESULT_CACHE);
        if (cache != null && cache.containsKey(kbType)) {
            String cachedContext = cache.get(kbType);
            // 已有缓存，直接复用，不再推送 RAG 事件、不再重复检索
            SystemMessage systemMessage = request.prompt().getSystemMessage();
            String augmentedSystemText = systemMessage.getText() + ChatConstants.KNOWLEDGE_PREFIX + cachedContext;
            return request.mutate()
                .prompt(request.prompt().augmentSystemMessage(augmentedSystemText))
                .build();
        }

        // 推送 RAG 检索开始事件
        agentEventSinkManager.emitRagRetrieve(conversationId, ChatConstants.RAG_START);

        // 检索知识库上下文（失败降级为空，不影响主对话链路）
        RagRetrieveResult retrieveResult = ragRetrieveContextService.retrieve(query, kbType);
        String relevantContext = retrieveResult.context();

        if (StringUtils.hasText(relevantContext)) {
            // 检索命中：携带引用信息（知识库名称 / 文档 / 分块），前端据此展示引用来源
            agentEventSinkManager.emitRagRetrieve(conversationId, ChatConstants.RAG_SUCCESS,
                Map.<String, Object>of("references", retrieveResult.references()));
        } else {
            agentEventSinkManager.emitRagRetrieve(conversationId, ChatConstants.RAG_EMPTY);
        }

        // 缓存检索结果到 context（含空结果），避免 tool-calling 循环中重复检索
        if (cache == null) {
            cache = new HashMap<>();
            request.context().put(CTX_RAG_RESULT_CACHE, cache);
        }
        cache.put(kbType, relevantContext);

        // 将检索到的知识拼接到系统提示词
        SystemMessage systemMessage = request.prompt().getSystemMessage();
        String augmentedSystemText = systemMessage.getText() + ChatConstants.KNOWLEDGE_PREFIX + relevantContext;

        return request.mutate()
            .prompt(request.prompt().augmentSystemMessage(augmentedSystemText))
            .build();
    }

    @Override
    public ChatClientResponse after(ChatClientResponse chatClientResponse, AdvisorChain advisorChain) {
        return chatClientResponse;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest chatClientRequest, StreamAdvisorChain streamAdvisorChain) {
        Scheduler scheduler = this.getScheduler();
        return Mono.just(chatClientRequest)
            .publishOn(scheduler)
            .map(request -> this.before(request, streamAdvisorChain))
            .flatMapMany(streamAdvisorChain::nextStream)
            .transform(flux -> new ChatClientMessageAggregator()
                .aggregateChatClientResponse(flux, response -> this.after(response, streamAdvisorChain)));
    }

    /**
     * 从 context 中获取知识库类型，默认 10（通用知识）
     */
    private String getKbType(Map<String, @Nullable Object> context) {
        Object fromCtx = context.get(CTX_KB_TYPE);
        if (fromCtx != null) {
            return fromCtx.toString();
        }
        return DEFAULT_KB_TYPE;
    }

    /**
     * Builder for RagContextQueryAdvisor.
     */
    public static final class Builder {
        private Scheduler scheduler = BaseAdvisor.DEFAULT_SCHEDULER;
        private int order = Advisor.DEFAULT_CHAT_MEMORY_PRECEDENCE_ORDER;
        private final RagRetrieveContextService ragRetrieveContextService;
        private final AgentEventSinkManager agentEventSinkManager;
        private final boolean vectorStoreEnabled;

        Builder(RagRetrieveContextService ragRetrieveContextService,
                AgentEventSinkManager agentEventSinkManager,
                boolean vectorStoreEnabled) {
            this.ragRetrieveContextService = ragRetrieveContextService;
            this.agentEventSinkManager = agentEventSinkManager;
            this.vectorStoreEnabled = vectorStoreEnabled;
        }

        public Builder scheduler(Scheduler scheduler) {
            this.scheduler = scheduler;
            return this;
        }

        public Builder order(int order) {
            this.order = order;
            return this;
        }

        public RagContextQueryAdvisor build() {
            return new RagContextQueryAdvisor(this.order, this.scheduler,
                this.ragRetrieveContextService, this.agentEventSinkManager, this.vectorStoreEnabled);
        }
    }
}
