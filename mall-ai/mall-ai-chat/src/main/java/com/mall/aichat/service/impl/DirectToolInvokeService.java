package com.mall.aichat.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mall.aichat.advisor.WrappedMcpToolCallbackProvider;
import com.mall.aichat.domain.AiAgentToolCallLog;
import com.mall.aichat.domain.AiConversation;
import com.mall.aichat.domain.SysChatHistory;
import com.mall.aichat.domain.ToolInvokeRequest;
import com.mall.aichat.service.IAiAgentToolCallLogService;
import com.mall.aichat.service.IAiConversationService;
import com.mall.aichat.service.ISysChatHistoryService;
import com.mall.common.core.constant.Constants;
import com.mall.common.core.constant.HttpStatus;
import com.mall.common.core.utils.DateUtils;
import com.mall.common.core.utils.StringUtils;
import com.mall.common.core.utils.uuid.IdUtils;
import com.mall.common.core.web.domain.AjaxResult;
import com.mall.common.security.utils.SecurityUtils;
import com.mall.system.api.model.LoginUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.mcp.AsyncMcpToolCallbackProvider;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 工具直连执行服务
 * <p>确认/表单补齐场景下，工具名与参数已由上一轮工具调用确定，前端直接携带
 * {@code toolName + arguments} 调用本服务，跳过 RAG 检索、ToolSearch 选型与 LLM 推理，
 * 直接命中目标 MCP 工具。</p>
 * <p>由于不经过 Advisor 链，历史记录、工具调用审计与 Session 上下文在此处手动补偿，
 * 保证与正常聊天链路的数据一致（下一轮对话模型仍能看到刚才执行了什么）。</p>
 *
 * @author mall
 */
@Service
public class DirectToolInvokeService {

    private static final Logger log = LoggerFactory.getLogger(DirectToolInvokeService.class);

    /** 幂等窗口：同一会话内相同工具 + 相同参数在窗口内只执行一次，防止确认按钮重复提交造成重复写库 */
    private static final String IDEMPOTENT_KEY_PREFIX = "ai:tool:invoke:";
    private static final Duration IDEMPOTENT_TTL = Duration.ofSeconds(60);

    /** 中断有效期：确认卡片/表单超过该时长后不再执行，避免用陈旧参数覆盖数据 */
    private static final Duration INTERRUPT_TTL = Duration.ofMinutes(30);
    /** 前端回传的中断签发时间字段，仅用于时效校验，不会传给工具 */
    private static final String ISSUED_AT_KEY = "__issuedAt";

    private static final String MSG_TYPE_USER = "USER";
    private static final String MSG_TYPE_ASSISTANT = "ASSISTANT";

    /** 结果摘要入库最大长度 */
    private static final int DIGEST_MAX_LEN = 500;
    /** 完整结果入库最大长度 */
    private static final int RESULT_REF_MAX_LEN = 60000;
    /** 工具不存在时最多列出的候选工具数 */
    private static final int AVAILABLE_NAMES_LIMIT = 30;

    private final AsyncMcpToolCallbackProvider mcpToolProvider;
    private final ISysChatHistoryService sysChatHistoryService;
    private final IAiAgentToolCallLogService toolCallLogService;
    private final StringRedisTemplate redisTemplate;
    private final SessionService sessionService;
    private final IAiConversationService conversationService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 工具执行线程池：避免慢工具长期占用网关请求线程 */
    private static final ExecutorService TOOL_EXECUTOR = Executors.newCachedThreadPool();

    /** 直连工具所需的权限标识，为空时不启用（生产环境建议配置并授权给 AI 管理员角色） */
    @Value("${ai.tool.invoke.permission:}")
    private String requiredPermission;

    /** 单次工具调用超时时间（秒） */
    @Value("${ai.tool.invoke.timeout-seconds:120}")
    private long timeoutSeconds;

    public DirectToolInvokeService(
        @Qualifier("mcpAsyncToolCallbacks") @Autowired(required = false) AsyncMcpToolCallbackProvider mcpToolProvider,
        ISysChatHistoryService sysChatHistoryService,
        IAiAgentToolCallLogService toolCallLogService,
        @Qualifier("mallRedisTemplate") StringRedisTemplate redisTemplate,
        SessionService sessionService,
        IAiConversationService conversationService) {
        this.mcpToolProvider = mcpToolProvider;
        this.sysChatHistoryService = sysChatHistoryService;
        this.toolCallLogService = toolCallLogService;
        this.redisTemplate = redisTemplate;
        this.sessionService = sessionService;
        this.conversationService = conversationService;
    }

    /**
     * 直接执行指定工具
     *
     * @param request 工具名与入参
     * @param userId  当前登录用户
     * @return 工具原始返回结构（code/msg/data），前端可继续渲染确认卡片或表单
     */
    public AjaxResult invoke(ToolInvokeRequest request, Long userId) {
        if (request == null || StringUtils.isBlank(request.getConversationId())) {
            return AjaxResult.error("conversationId 不能为空");
        }
        if (StringUtils.isBlank(request.getToolName())) {
            return AjaxResult.error("toolName 不能为空");
        }

        String conversationId = request.getConversationId();
        String traceId = StringUtils.isNotBlank(request.getTraceId())
            ? request.getTraceId() : UUID.randomUUID().toString();

        Map<String, Object> arguments = request.getArguments() != null
            ? new LinkedHashMap<>(request.getArguments()) : new LinkedHashMap<>();

        // 直连入口权限：配置权限标识后生效，防止改 toolName 绕过菜单权限执行管理操作
        if (!hasInvokePermission()) {
            return AjaxResult.error(403, "没有工具执行权限");
        }
        // 会话归属校验：防止传入他人 conversationId 执行工具并污染其历史与上下文
        AiConversation conversation = conversationService.selectAiConversationById(conversationId);
        if (conversation != null && conversation.getUserId() != null
            && !conversation.getUserId().equals(userId)) {
            log.warn("工具直连越权拦截：conversation={}, owner={}, current={}",
                conversationId, conversation.getUserId(), userId);
            return AjaxResult.error(403, "无权操作该会话");
        }
        // 中断时效校验：确认卡片/表单超过有效期后拒绝执行，避免用陈旧参数覆盖数据
        Object issuedAtValue = arguments.remove(ISSUED_AT_KEY);
        if (issuedAtValue != null) {
            long issuedAt = parseLong(issuedAtValue);
            if (issuedAt > 0 && System.currentTimeMillis() - issuedAt > INTERRUPT_TTL.toMillis()) {
                return AjaxResult.error("该操作已超过 " + INTERRUPT_TTL.toMinutes()
                    + " 分钟有效期，请重新发起");
            }
        }

        String argsJson;
        try {
            argsJson = objectMapper.writeValueAsString(arguments);
        } catch (Exception e) {
            return AjaxResult.error("参数序列化失败：" + e.getMessage());
        }

        ToolCallback[] callbacks = resolveCallbacks();
        if (callbacks.length == 0) {
            return AjaxResult.error("MCP 工具当前不可用，请检查 mcp.client.enabled 配置");
        }

        List<ToolCallback> matched = matchCallbacks(callbacks, request.getToolName());
        if (matched.isEmpty()) {
            return AjaxResult.error("工具不存在：" + request.getToolName()
                + "，可用工具：" + availableNames(callbacks));
        }
        if (matched.size() > 1) {
            return AjaxResult.error("工具名存在歧义：" + request.getToolName()
                + "，候选：" + matched.stream().map(c -> c.getToolDefinition().name()).toList());
        }
        ToolCallback callback = matched.getFirst();
        String realToolName = callback.getToolDefinition().name();

        // 幂等保护：确认按钮重复点击时，窗口内相同调用只执行一次
        String idemKey = IDEMPOTENT_KEY_PREFIX + conversationId + ":" + realToolName + ":"
            + DigestUtils.md5DigestAsHex(argsJson.getBytes(StandardCharsets.UTF_8));
        if (Boolean.FALSE.equals(redisTemplate.opsForValue().setIfAbsent(idemKey, "1", IDEMPOTENT_TTL))) {
            return AjaxResult.error("该操作正在处理中，请勿重复提交");
        }

        long start = System.currentTimeMillis();
        String result;
        try {
            result = CompletableFuture.supplyAsync(() -> callback.call(argsJson), TOOL_EXECUTOR)
                .get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            long costMs = System.currentTimeMillis() - start;
            log.error("工具直连执行超时，conversation={}, tool={}, timeout={}s",
                conversationId, realToolName, timeoutSeconds);
            record(conversationId, userId, traceId, request, realToolName, argsJson, null,
                "FAILED", "执行超时（" + timeoutSeconds + " 秒）", costMs);
            redisTemplate.delete(idemKey);
            return AjaxResult.error("工具执行超时（" + timeoutSeconds + " 秒），请稍后重试");
        } catch (ExecutionException e) {
            long costMs = System.currentTimeMillis() - start;
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            log.error("工具直连执行失败，conversation={}, tool={}", conversationId, realToolName, cause);
            record(conversationId, userId, traceId, request, realToolName, argsJson, null,
                "FAILED", cause.getMessage(), costMs);
            redisTemplate.delete(idemKey);
            return AjaxResult.error("工具执行失败：" + cause.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            redisTemplate.delete(idemKey);
            return AjaxResult.error("工具执行被中断，请重试");
        } catch (Exception e) {
            long costMs = System.currentTimeMillis() - start;
            log.error("工具直连执行失败，conversation={}, tool={}", conversationId, realToolName, e);
            record(conversationId, userId, traceId, request, realToolName, argsJson, null,
                "FAILED", e.getMessage(), costMs);
            redisTemplate.delete(idemKey);
            return AjaxResult.error("工具执行失败：" + e.getMessage());
        }
        long costMs = System.currentTimeMillis() - start;

        AjaxResult toolResult = parseToolResult(result);
        // 8002（补字段）/8003（待确认）属于工具正常返回，仅记录失败状态用于排查真实业务错误
        boolean success = isCallSuccessOrPending(toolResult);
        record(conversationId, userId, traceId, request, realToolName, argsJson, result,
            success ? "SUCCESS" : "FAILED",
            success ? null : String.valueOf(toolResult.get(AjaxResult.MSG_TAG)), costMs);
        return toolResult;
    }

    /** 获取包装后的 MCP 工具（保留 returnDirect 语义，表单响应会自动补充 tool/arguments 供下次重放） */
    private ToolCallback[] resolveCallbacks() {
        if (mcpToolProvider == null) {
            return new ToolCallback[0];
        }
        return new WrappedMcpToolCallbackProvider(mcpToolProvider).getToolCallbacks();
    }

    /** 直连权限校验：未配置权限标识时放行，配置后要求当前用户具备该权限（管理员 *:*:* 直通） */
    private boolean hasInvokePermission() {
        if (StringUtils.isBlank(requiredPermission)) {
            return true;
        }
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null || loginUser.getPermissions() == null) {
            return false;
        }
        return loginUser.getPermissions().contains(requiredPermission)
            || loginUser.getPermissions().contains("*:*:*");
    }

    private long parseLong(Object value) {
        try {
            return value instanceof Number number ? number.longValue() : Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /**
     * 工具名匹配：精确 → 忽略大小写 → 后缀匹配（MCP 会按连接名给工具名加前缀，
     * 而 confirmResult 里记录的是工具短名，如 menuCrud 对应 gateway_menuCrud）
     */
    private List<ToolCallback> matchCallbacks(ToolCallback[] callbacks, String requested) {
        String target = requested.trim();
        List<ToolCallback> exact = Arrays.stream(callbacks)
            .filter(c -> c.getToolDefinition().name().equals(target))
            .toList();
        if (!exact.isEmpty()) {
            return exact;
        }
        List<ToolCallback> ignoreCase = Arrays.stream(callbacks)
            .filter(c -> c.getToolDefinition().name().equalsIgnoreCase(target))
            .toList();
        if (!ignoreCase.isEmpty()) {
            return ignoreCase;
        }
        return Arrays.stream(callbacks)
            .filter(c -> {
                String name = c.getToolDefinition().name();
                return name.endsWith("_" + target) || name.endsWith(target);
            })
            .toList();
    }

    private String availableNames(ToolCallback[] callbacks) {
        String joined = Arrays.stream(callbacks)
            .map(c -> c.getToolDefinition().name())
            .limit(AVAILABLE_NAMES_LIMIT)
            .reduce((a, b) -> a + ", " + b)
            .orElse("");
        return joined + (callbacks.length > AVAILABLE_NAMES_LIMIT ? " ...共 " + callbacks.length + " 个" : "");
    }

    /** 工具返回标准 AjaxResult JSON 时按原结构返回，非 JSON 文本则包装为 text 类型 */
    private AjaxResult parseToolResult(String result) {
        if (StringUtils.isEmpty(result)) {
            return AjaxResult.success();
        }
        try {
            Map<String, Object> map = objectMapper.readValue(result, new TypeReference<Map<String, Object>>() {});
            Object code = map.get(AjaxResult.CODE_TAG);
            if (code instanceof Number number) {
                return new AjaxResult(number.intValue(), (String) map.get(AjaxResult.MSG_TAG),
                    map.get(AjaxResult.DATA_TAG));
            }
            return AjaxResult.success(map);
        } catch (Exception e) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("type", "text");
            data.put("content", result);
            return AjaxResult.success(data);
        }
    }

    /** 200 成功、8002/8003 需要继续交互，均视为工具调用本身执行成功 */
    private boolean isCallSuccessOrPending(AjaxResult result) {
        Object code = result.get(AjaxResult.CODE_TAG);
        if (!(code instanceof Number number)) {
            return true;
        }
        int value = number.intValue();
        return value == HttpStatus.SUCCESS || value == 8002 || value == 8003;
    }

    /**
     * 数据补偿：MySQL 历史（用户消息 + 工具结果）、工具调用审计日志、Session 上下文。
     * 均与正常聊天链路的落库结构保持一致，保证前端刷新后执行过程完整可见。
     */
    private void record(String conversationId, Long userId, String traceId, ToolInvokeRequest request,
                        String toolName, String argsJson, String result,
                        String status, String errorMsg, long costMs) {
        String userText = StringUtils.isNotBlank(request.getUserMessage())
            ? request.getUserMessage() : "确认执行：" + request.getToolName();

        try {
            List<SysChatHistory> histories = new ArrayList<>(2);
            histories.add(buildHistory(conversationId, userId, userText, MSG_TYPE_USER));
            histories.add(buildHistory(conversationId, userId, result != null ? result : errorMsg,
                MSG_TYPE_ASSISTANT));
            sysChatHistoryService.saveBatch(histories);
        } catch (Exception e) {
            log.error("工具直连结果写入聊天历史失败，conversation={}", conversationId, e);
        }

        try {
            AiAgentToolCallLog callLog = new AiAgentToolCallLog();
            callLog.setCallId(UUID.randomUUID().toString());
            callLog.setTraceId(traceId);
            callLog.setConversationId(conversationId);
            callLog.setUserId(userId);
            callLog.setToolName(toolName);
            callLog.setToolParams(argsJson);
            callLog.setResultDigest(truncate(result, DIGEST_MAX_LEN));
            callLog.setResultRef(truncate(result, RESULT_REF_MAX_LEN));
            callLog.setStatus(status);
            callLog.setErrorMsg(truncate(errorMsg, DIGEST_MAX_LEN));
            callLog.setCostMs(costMs);
            callLog.setCreateTime(DateUtils.getNowDate());
            callLog.setCreateBy(String.valueOf(userId));
            toolCallLogService.save(callLog);
        } catch (Exception e) {
            log.error("工具直连结果写入审计日志失败，conversation={}", conversationId, e);
        }

        // 会话上下文补偿：不 append 的话，下一轮 LLM 不知道本次确认执行了什么
        try {
            sessionService.findOrCreate(CreateSessionRequest.builder()
                .id(conversationId)
                .metadata("userId", String.valueOf(userId))
                .build());
            sessionService.appendMessage(conversationId, new UserMessage(userText));
            // 8002/8003 属于"等待用户继续交互"的中间态，不写入助手消息，避免模型把表单/确认 JSON 当成已完成结果
            if (result != null && !isPendingResult(result)) {
                sessionService.appendMessage(conversationId, new AssistantMessage(result));
            }
        } catch (Exception e) {
            log.warn("工具直连结果写入会话上下文失败，conversation={}", conversationId, e);
        }
    }

    /** 判断工具结果是否为待交互中间态（8002 表单 / 8003 确认） */
    private boolean isPendingResult(String result) {
        if (StringUtils.isEmpty(result)) {
            return false;
        }
        try {
            Map<String, Object> map = objectMapper.readValue(result, new TypeReference<Map<String, Object>>() {});
            Object code = map.get(AjaxResult.CODE_TAG);
            return code instanceof Number number && (number.intValue() == 8002 || number.intValue() == 8003);
        } catch (Exception e) {
            return false;
        }
    }

    private SysChatHistory buildHistory(String conversationId, Long userId, String content, String type) {
        SysChatHistory history = new SysChatHistory();
        history.setId(IdUtils.fastUUID());
        history.setConversationId(conversationId);
        history.setContent(content);
        history.setType(type);
        history.setTimestamp(new Date());
        history.setSequenceId(redisTemplate.opsForValue()
            .increment(Constants.SEQ_CHAT_MEMORY_KEY_PREFIX + conversationId));
        history.setCreateTime(DateUtils.getNowDate());
        history.setCreateBy(String.valueOf(userId));
        return history;
    }

    private String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) {
            return value;
        }
        return value.substring(0, maxLen) + "...[已截断]";
    }
}
