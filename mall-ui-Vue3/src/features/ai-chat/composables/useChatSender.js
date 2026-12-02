/**
 * useChatSender：AI 聊天共享内核的组合根
 *
 * 两个入口（views/index.vue 页面端 / components/AiAssistant 悬浮面板）共用：
 *   - 页面端：useChatSender({ variant: 'page', mockSendStyle: 'demo-result', welcome: WELCOME_MESSAGE_PAGE, persistDraft: true })
 *   - 面板端：useChatSender({ variant: 'panel', mockSendStyle: 'typing', welcome: '' })
 *
 * 差异通过 options 显式声明（P6 收敛差异）：
 *   variant        入口变体，影响渲染细节（表格 / ECharts 占位等）
 *   container      滚动容器 ref（chat-main / ai-panel__body）
 *   input          输入框内容 ref（userInput / draft）
 *   welcome        欢迎语（空 = 无欢迎消息，面板端靠空态引导）
 *   fallbackTitle  无会话时的标题（新对话 / AI 智能客服）
 *   mockSendStyle  离线演示发送样式：'demo-result'（页面端 code=200 结果条）| 'typing'（面板端逐字回复）
 *   persistDraft   草稿本地持久化（仅页面端）
 *   openRouteDialog 8001 自动跳转回调（入口各自的弹窗实现）
 */
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { sendChatMessage } from '@/api/ai/aichat/chat'
import { isMockEnabled } from '@/utils/mock'
import { useChatScroll } from './useChatScroll'
import { useEchartsBlocks } from './useEchartsBlocks'
import { useStructuredResult } from './useStructuredResult'
import { useDataPager } from './useDataPager'
import { useChatSession } from './useChatSession'
import { useChatStream } from './useChatStream'
import { useInteractionCards } from './useInteractionCards'
import { useOfflineDemo, createDemoMessage } from './useOfflineDemo'
import { renderMessage as renderMessageBase, renderUserMessage as renderUserMessageBase, renderDataTable as renderDataTableBase } from '../utils/renderers'

/** 生成一轮对话ID：前端预生成，SSE message_start 回填后端值，用于失败重试幂等 */
function createTurnId() {
  try {
    if (typeof crypto !== 'undefined' && crypto.randomUUID) return crypto.randomUUID()
  } catch (_) { /* 非安全上下文时降级 */ }
  return `t-${Date.now()}-${Math.random().toString(16).slice(2, 10)}`
}

export function useChatSender(options) {
  const variant = options.variant || 'page'

  /* ------------------------------ 共享状态 ------------------------------ */

  const messages = ref([])
  const isLoading = ref(false)
  const conversations = ref([])
  const activeId = ref(null)
  const conversationId = ref('')
  const mockMode = isMockEnabled()

  // 交互卡片表单数据：key = 消息在 messages 数组中的索引，value = { fieldName: inputValue }
  const interactionFormData = reactive({})

  // 当前请求的中止控制器（普通对象容器，便于 stream / interaction / sender 三处共享与清理）
  const controllerBox = { current: null }

  const clearInteractionData = () => {
    Object.keys(interactionFormData).forEach((k) => delete interactionFormData[k])
  }

  /* ------------------------------ 子 composable 装配 ------------------------------ */

  const { handleScroll, scrollToBottom } = useChatScroll({ container: options.container })

  const { initEcharts, destroyAllEcharts, handleEchartsResize } = useEchartsBlocks({
    container: options.container,
    messages
  })

  const { applyStructuredResult } = useStructuredResult({
    messages,
    interactionFormData,
    openRouteDialog: options.openRouteDialog
  })

  const pager = useDataPager({ messages, isLoading, conversationId, mockMode })

  const { consumeStream } = useChatStream({
    messages,
    isLoading,
    conversationId,
    controllerBox,
    applyStructuredResult,
    scrollToBottom
  })

  const session = useChatSession({
    messages,
    conversations,
    activeId,
    conversationId,
    isLoading,
    mockMode,
    welcome: options.welcome || '',
    fallbackTitle: options.fallbackTitle || '新对话',
    persistDraft: options.persistDraft,
    input: options.input,
    clearInteractionData,
    destroyEcharts: destroyAllEcharts,
    scrollToBottom,
    onBeforeSwitch: () => stop()
  })

  const interaction = useInteractionCards({
    messages,
    isLoading,
    conversationId,
    interactionFormData,
    mockMode,
    applyStructuredResult,
    scrollToBottom,
    cacheActiveConversation: session.cacheActiveConversation,
    consumeStream,
    controllerBox
  })

  const demo = useOfflineDemo({
    messages,
    activeId,
    isLoading,
    applyStructuredResult,
    clearInteractionData,
    scrollToBottom,
    onBeforeDemo: () => stop()
  })

  /* ------------------------------ 发送链路 ------------------------------ */

  /**
   * 发送消息（对外统一入口）
   * @param {string|null} explicitText 显式文本（重试 / 快捷提问 / 继续查询），缺省读输入框
   * @param {string|null} retryTurnId 失败重试时复用的轮次ID（后端按唯一键幂等）
   */
  async function send(explicitText = null, retryTurnId = null) {
    const hasOverride = typeof explicitText === 'string'
    const content = (hasOverride ? explicitText : (options.input ? options.input.value : '')).trim()
    if (!content || isLoading.value) return
    const turnId = retryTurnId || createTurnId()

    // 离线演示模式：不请求后端，本地渲染模拟响应
    if (mockMode) {
      if (!hasOverride && options.input) options.input.value = ''
      if (options.mockSendStyle === 'typing') {
        // 面板端：本地逐字流式回复
        messages.value.push({ role: 'user', content, turnId, status: 'PENDING' })
        const index = messages.value.length
        messages.value.push({
          role: 'assistant', content: '', turnId,
          isLoading: true, isStreaming: true,
          toolCalls: [], ragRetrieve: null
        })
        isLoading.value = true
        scrollToBottom(true)
        await session.ensureConversation(content)
        await demo.mockReply(content, index)
        session.cacheActiveConversation()
      } else {
        // 页面端：本地按 code=200 成功格式渲染一条模拟响应
        messages.value.push({ role: 'user', content, status: 'PENDING' })
        const reply = '当前为**离线演示模式**（`src/settings.js` 中 `useBackend: false`），消息未发送到后端。下面是用本地 `code=200` 响应渲染的结果条效果。'
        messages.value.push(createDemoMessage({ role: 'assistant', content: reply }))
        applyStructuredResult({ code: 200, msg: '操作成功（离线演示）', data: content }, messages.value.length - 1, false)
        scrollToBottom(true)
      }
      return
    }

    // 会话：已有则按需补标题；无则按问题创建
    try {
      isLoading.value = true
      if (!conversationId.value) {
        await session.ensureConversation(content)
      } else {
        const conv = conversations.value.find((c) => c.id === conversationId.value)
        if (conv) {
          // 已有有效标题时不再覆盖，仅对空标题或占位符"未命名对话"生成新标题
          const hasValidTitle = conv.title && conv.title.trim() && conv.title !== '未命名对话'
          if (!hasValidTitle) {
            conv.title = content.substring(0, 15) + (content.length > 15 ? '...' : '')
          }
        }
      }
    } catch (error) {
      console.error('自动创建会话出错:', error)
      isLoading.value = false
      return
    }

    // 用户消息 + 承载回复的 assistant 消息
    messages.value.push({ role: 'user', content, turnId, status: 'PENDING' })
    messages.value.push({
      role: 'assistant', content: '', turnId,
      isLoading: true, isStreaming: true,
      toolCalls: [], ragRetrieve: null
    })
    const index = messages.value.length - 1
    if (!hasOverride && options.input) options.input.value = ''
    scrollToBottom(true)

    isLoading.value = true
    const controller = new AbortController()
    controllerBox.current = controller

    try {
      // 一轮对话ID：前端预生成，SSE message_start 回填后端值，失败重试时复用保证落库幂等
      const response = await sendChatMessage(content, conversationId.value, controller.signal, turnId)
      if (!response.ok) {
        let errorMsg = `请求失败 (状态码: ${response.status})`
        try {
          const errorData = await response.json()
          if (errorData && errorData.msg) errorMsg = errorData.msg
        } catch (_) { /* 非 JSON 错误体 */ }
        throw new Error(errorMsg)
      }
      await consumeStream(response, index, controller)
    } catch (error) {
      if (error.name === 'AbortError') {
        console.log('请求被用户中止')
        const m = messages.value[index]
        if (m && !m.content) m.content = '已停止'
      } else {
        console.error('请求出错:', error)
        const m = messages.value[index]
        if (m) {
          m.errorMsg = error.message || '发送失败，请稍后重试'
          m.isLoading = false
        }
        // 用户消息标为失败态，刷新后仍可见并支持重试
        const userMsg = messages.value[index - 1]
        if (userMsg && userMsg.role === 'user') {
          userMsg.status = 'FAILED'
          userMsg.errorMsg = error.message || '发送失败，请稍后重试'
        }
      }
    } finally {
      const m = messages.value[index]
      if (m) {
        m.isLoading = false
        m.isStreaming = false
      }
      isLoading.value = false
      controllerBox.current = null
      session.cacheActiveConversation()
      scrollToBottom()
    }
  }

  /** 停止生成：中止请求 / 停止逐字模拟 / 收尾最后一条消息 */
  function stop() {
    demo.stopMockReply()
    if (controllerBox.current) {
      controllerBox.current.abort()
      controllerBox.current = null
    }
    const last = messages.value[messages.value.length - 1]
    if (last && last.role === 'assistant' && last.isLoading) {
      if (!last.content) last.content = '(已停止生成)'
      last.isLoading = false
      last.isStreaming = false
    }
    isLoading.value = false
  }

  /** 失败消息重试：复用原轮次ID，后端按唯一键幂等，不会产生重复历史 */
  function retryMessage(index) {
    const msg = messages.value[index]
    if (!msg || msg.role !== 'user' || isLoading.value) return
    send(msg.content, msg.turnId || null)
  }

  // 消息变化时滚动跟随 + 扫描初始化 ECharts 占位元素
  watch(messages, () => {
    scrollToBottom()
    nextTick(() => initEcharts())
  }, { deep: true })

  /* ------------------------------ 变体绑定渲染 ------------------------------ */

  const renderMessage = (message) => renderMessageBase(message, variant)
  const renderUserMessage = (message) => renderUserMessageBase(message)
  const renderDataTable = (data) => renderDataTableBase(data, variant)

  return {
    // 状态
    messages,
    isLoading,
    conversations,
    activeId,
    mockMode,
    // 发送链路
    send,
    stop,
    retryMessage,
    // 会话
    ...session,
    // 交互卡片
    ...interaction,
    // 数据分页
    ...pager,
    // 滚动
    handleScroll,
    scrollToBottom,
    // 渲染
    renderMessage,
    renderUserMessage,
    renderDataTable,
    toggleToolDetail: (message) => { message.toolDetailVisible = !message.toolDetailVisible },
    // ECharts
    initEcharts,
    destroyAllEcharts,
    handleEchartsResize,
    // 离线演示
    loadDemoScene: demo.loadDemoScene,
    loadStructuredDemo: demo.loadStructuredDemo
  }
}
