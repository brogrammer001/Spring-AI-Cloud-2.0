package com.mall.aichat.agent;

import com.mall.aichat.config.AgentEventSinkManager;
import com.mall.aichat.constant.ChatConstants;
import com.mall.aichat.domain.ChatRequest;
import com.mall.aichat.domain.ChatStreamEvent;
import com.mall.aichat.domain.ToolInvokeRequest;
import com.mall.aichat.service.impl.ChatAgentService;
import com.mall.aichat.service.impl.ChatHistoryRecorder;
import com.mall.aichat.service.impl.DirectToolInvokeService;
import com.mall.common.core.utils.StringUtils;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.common.security.utils.SecurityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.SignalType;
import reactor.core.publisher.Sinks;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeoutException;

@RestController
@RequestMapping("/ai")
public class ChatAgent {

    private static final Logger log = LoggerFactory.getLogger(ChatAgent.class);

    private final ChatAgentService chatAgentService;
    private final AgentEventSinkManager agentEventSinkManager;
    private final DirectToolInvokeService directToolInvokeService;
    private final ChatHistoryRecorder chatHistoryRecorder;

    /** 流式超时时间（秒），防止大模型卡死导致连接挂死 */
    @Value("${ai.chat.stream-timeout-seconds:600}")
    private long streamTimeoutSeconds;

    public ChatAgent(ChatAgentService chatAgentService,
                     AgentEventSinkManager agentEventSinkManager,
                     DirectToolInvokeService directToolInvokeService,
                     ChatHistoryRecorder chatHistoryRecorder) {
        this.chatAgentService = chatAgentService;
        this.agentEventSinkManager = agentEventSinkManager;
        this.directToolInvokeService = directToolInvokeService;
        this.chatHistoryRecorder = chatHistoryRecorder;
    }

    /**
     * 工具直连执行：确认卡片点击"同意"、或表单补充字段提交时调用。
     * <p>工具名与参数已确定，直接执行目标 MCP 工具，跳过 RAG 检索与 ToolSearch 选型；
     * 返回工具原始结构（code/msg/data），若仍为 8002/8003 前端可继续渲染表单或确认卡片。</p>
     */
    @PostMapping("/tool/invoke")
    public AjaxResult invokeTool(@RequestBody ToolInvokeRequest request) {
        return directToolInvokeService.invoke(request, SecurityUtils.getLoginUser().getUserid());
    }

    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ChatStreamEvent> chatStream(@RequestParam String question,
                                            @RequestParam(required = false) String conversationId,
                                            @RequestParam(required = false) String messageId) {
        if (StringUtils.isBlank(question)) {
            return Flux.just(buildErrorEvent(ChatConstants.ERROR_INVALID_PARAM, "问题内容不能为空"));
        }

        // conversationId 是 Sink 通道与 ChatMemory 的必要参数，缺失时自动生成，避免 null key 引发 NPE
        String convId = StringUtils.isNotEmpty(conversationId) ? conversationId : UUID.randomUUID().toString();

        ChatRequest request = ChatRequest.builder()
            .question(question)
            .conversationId(convId)
            .userId(String.valueOf(SecurityUtils.getLoginUser().getUserid()))
            .messageId(messageId)
            .build();

        // 单播通道：订阅前推送的事件（如 RAG start 状态）会进入缓冲区，不会丢失；
        // 注册到管理器供 FullHistoryChatMemoryAdvisor 推送 tool_call 旁路事件
        Sinks.Many<ChatStreamEvent> sink =
            agentEventSinkManager.register(convId, Sinks.many().unicast().onBackpressureBuffer());

        // 业务全在 Service 里异步执行，事件统一推送到 sink
        Disposable task = chatAgentService.process(sink, request);
        return decorate(sink.asFlux(), request, task);
    }

    /**
     * 流统一装饰：出口内容过滤、超时控制、结束标记、断连清理、异常脱敏
     */
    private Flux<ChatStreamEvent> decorate(Flux<ChatStreamEvent> flux,
                                           ChatRequest request, Disposable task) {
        String convId = request.getConversationId();
        return flux
            // 1. 出口内容过滤：终止事件必达、状态事件放行、增量分片必须有正文，避免无效 SSE 推给前端
            .filter(this::isValidEvent)
            // 2. 超时控制，防止大模型卡死导致连接挂死
            .timeout(Duration.ofSeconds(streamTimeoutSeconds))
            // 3. 结束标记：defer 保证在流结束时才读取 usage
            .concatWith(Flux.defer(() -> Flux.just(buildEndEvent(request))))
            // 4. 统一清理：complete / error / cancel / timeout 任一信号都会触发
            .doFinally(signal -> {
                if (signal == SignalType.CANCEL) {
                    log.warn("Client disconnected prematurely, conversation: {}", convId);
                    // 客户端断连：用户消息仍留在历史里，标记为失败态
                    chatHistoryRecorder.markUserFailed(convId, request.getMessageId(), "客户端断开连接");
                } else {
                    log.info("Stream finished with signal: {} for conversation: {}", signal, convId);
                }
                task.dispose();                          // 终止后台流水线（已完成时为 no-op）
                agentEventSinkManager.complete(convId);  // 清理注册表（幂等）
            })
            // 5. 异常处理：显式指定事件名为 error，并将底层异常脱敏
            .onErrorResume(e -> {
                log.error("Chat stream failed, conversation: {}", convId, e);   // ★ 记录堆栈
                if (e instanceof TimeoutException) {
                    chatHistoryRecorder.markUserFailed(convId, request.getMessageId(), "回答超时");
                    return Flux.just(buildErrorEvent(ChatConstants.ERROR_INTERNAL, "回答超时，请稍后重试"));
                }
                chatHistoryRecorder.markUserFailed(convId, request.getMessageId(), e);
                return Flux.just(buildErrorEvent(ChatConstants.ERROR_INTERNAL, "服务开小差了"));
            });
    }

    /**
     * 出口内容过滤（三态判定）：
     * <p>1. message_end / error 为终止事件，必须送达前端；
     * 2. tool_call / rag_retrieve 等状态事件直接放行；
     * 3. message 增量分片必须有正文，拦截 result 非空但 text 为空的无效帧</p>
     */
    private boolean isValidEvent(ChatStreamEvent data) {
        if (data == null) {
            return false;
        }
        String event = data.event();
        if (ChatConstants.EVENT_MESSAGE_START.equals(event) || ChatConstants.EVENT_MESSAGE_END.equals(event) || ChatConstants.EVENT_ERROR.equals(event)) {
            return true;
        }
        if (ChatConstants.EVENT_MESSAGE.equals(event)) {
            return StringUtils.isNotBlank(data.content());
        }
        // 思考/工具等状态事件放行
        return true;
    }

    /**
     * 构建结束事件，携带 usage 统计（无则返回空 map）
     */
    private ChatStreamEvent buildEndEvent(ChatRequest request) {
        Usage usage = request.getUsageRef().get();
        Map<String, Object> usageMeta = usage != null
            ? Map.of(
                "promptTokens", usage.getPromptTokens(),
                "completionTokens", usage.getCompletionTokens(),
                "totalTokens", usage.getTotalTokens())
            : Map.of();
        return ChatStreamEvent.end(request.getConversationId(), request.getMessageId(), Map.of("usage", usageMeta));
    }

    /**
     * 构建脱敏后的错误事件
     */
    private ChatStreamEvent buildErrorEvent(String code, String message) {
        return ChatStreamEvent.error(code, message);
    }

}
