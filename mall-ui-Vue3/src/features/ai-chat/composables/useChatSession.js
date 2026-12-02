/**
 * 会话管理：列表加载 / 切换 / 新建 / 删除 / 标题 / 历史消息映射
 */
import { ElMessage, ElMessageBox } from 'element-plus'
import { computed } from 'vue'
import {
  create as createConversationApi,
  deleteByConversationId,
  getConversationListByUserId as fetchConversationListApi
} from '@/api/ai/aichat/conversation'
import { getChatMemoryListByConversationId } from '@/api/ai/aichat/history'
import { DRAFT_STORAGE_PREFIX } from '../constants'
import { parseNestedJson, summarizeToolParams } from '../utils/renderers'
import { applyQueryRows } from './useStructuredResult'
import { MAX_PAGE_SIZE } from '../constants'

/* ------------------------- 历史消息映射（纯函数） ------------------------- */

/** 历史记录中的 toolCallLogs（后端工具调用审计日志）还原为前端 toolCalls 结构，按工具名去重 */
export function mapToolCallLogs(logs) {
  if (!Array.isArray(logs) || !logs.length) return []
  const seen = new Set()
  const result = []
  logs.forEach((log) => {
    if (!log || !log.toolName || seen.has(log.toolName)) return
    seen.add(log.toolName)
    result.push({
      toolName: log.toolName,
      description: summarizeToolParams(log.toolParams),
      status: 'done',
      startTime: log.createTime ? new Date(String(log.createTime).replace(' ', 'T')).getTime() : undefined
    })
  })
  return result
}

/** 判断是否为工具重放的 question（JSON 字符串且含 toolName）：前端发送但不渲染为用户气泡，历史需过滤 */
export function isToolReplayJson(content) {
  const raw = typeof content === 'string' ? content.trim() : content
  if (!raw) return false
  try {
    const obj = typeof raw === 'string' ? JSON.parse(raw) : raw
    return !!obj && typeof obj === 'object' && typeof obj.toolName === 'string'
  } catch (_) { return false }
}

/**
 * 历史消息还原：toolCalls / ragRetrieve / 结构化结果 / 交互卡片
 * 历史回放的交互卡片统一标记 resolved，防止用户点击旧按钮
 */
export function mapHistoryMessage(item) {
  const role = item.type === 'USER' ? 'user' : 'assistant'
  let displayContent = item.content
  let dataTable = null
  let dataRowCount = null
  let dataStart = 1
  let rangeStart = null
  let rangeEnd = null
  let toolCalls = []
  let ragRetrieve = null
  let interaction = null
  let result = null

  if (role === 'assistant') {
    // 优先 toolCallLogs 审计日志，其次独立字段，再次 metadata 内
    if (Array.isArray(item.toolCallLogs) && item.toolCallLogs.length) {
      toolCalls = mapToolCallLogs(item.toolCallLogs)
    } else if (Array.isArray(item.toolCalls) && item.toolCalls.length) {
      toolCalls = item.toolCalls.map((tc) => ({
        toolName: tc.toolName || tc.tool_name || tc.name || '未知工具',
        description: tc.description || tc.desc || '',
        status: tc.status || 'done',
        index: tc.index,
        startTime: tc.startTime || tc.start_time
      }))
    } else if (item.metadata && typeof item.metadata === 'object') {
      const metaTc = item.metadata.toolCalls || item.metadata.tool_calls
      if (Array.isArray(metaTc) && metaTc.length) {
        toolCalls = metaTc.map((tc) => ({
          toolName: tc.toolName || tc.tool_name || tc.name || '未知工具',
          description: tc.description || tc.desc || '',
          status: tc.status || 'done',
          index: tc.index,
          startTime: tc.startTime || tc.start_time
        }))
      }
    }
    const rag = item.ragRetrieve || (item.metadata && item.metadata.ragRetrieve)
    if (rag && typeof rag === 'object') {
      ragRetrieve = {
        status: rag.status || 'done',
        result: rag.result || 'success',
        startTime: rag.startTime,
        endTime: rag.endTime
      }
    }
  }

  // 正文为结构化响应 JSON：还原结果条 / 交互卡片 / 数据表格
  if (role === 'assistant' && typeof displayContent === 'string') {
    const nested = parseNestedJson(displayContent)
    const candidates = nested ? [nested] : []
    if (!nested) {
      try {
        const parsed = JSON.parse(displayContent)
        if (parsed) candidates.push(parsed)
      } catch (_) { /* 非 JSON 内容 */ }
    }
    for (const parsed of candidates) {
      if (parsed.msg) displayContent = parsed.msg
      else if (parsed.content) displayContent = parsed.content

      if (parsed.code === 8001 && typeof parsed.data === 'string' && parsed.data.trim()) {
        // 导航结果条：历史回放不再自动弹窗，保留"打开页面"按钮供用户手动进入
        result = { kind: 'nav', code: parsed.code, msg: parsed.msg || '已为您打开对应菜单。', routeUrl: parsed.data.trim() }
        displayContent = ''
      }
      if (parsed.code === 9999 && parsed.data && typeof parsed.data === 'object') {
        dataTable = Array.isArray(parsed.data.result) ? parsed.data.result : []
        dataRowCount = parsed.data.rowCount
        // 历史回放无法得知原始偏移，按首页处理
        const paging = { dataTable, dataRowCount: parsed.data.rowCount, dataStart: 1 }
        applyQueryRows(paging, parsed.data, 1)
        rangeStart = paging.rangeStart
        rangeEnd = paging.rangeEnd
        if (parsed.data.summary) {
          displayContent = (displayContent || '') + '\n\n' + parsed.data.summary
        }
      }
      if (parsed.code === 200) {
        result = { kind: 'success', code: parsed.code, msg: parsed.msg || '操作成功' }
        displayContent = ''
      }
      if (parsed.code === 500) {
        result = { kind: 'error', code: parsed.code, msg: parsed.msg || '操作失败' }
        displayContent = ''
      }
      if (parsed.code === 8003 && parsed.data && typeof parsed.data === 'object') {
        const d = parsed.data
        interaction = {
          type: 'confirm',
          title: d.title || '请确认',
          message: d.message || parsed.msg || '',
          confirmText: d.confirmText || '同意',
          cancelText: d.cancelText || '取消',
          tool: d.tool,
          arguments: d.arguments || {},
          values: d.values || {},
          fields: Array.isArray(d.fields) ? d.fields : [],
          operationType: d.operationType || (d.arguments && d.arguments.operationType) || '',
          issuedAt: d.issuedAt || null,
          resolved: true,
          cancelled: false
        }
        displayContent = ''
      }
      if (parsed.code === 8002 && parsed.data && typeof parsed.data === 'object') {
        const d = parsed.data
        interaction = {
          type: 'form',
          title: d.title || '请补充信息',
          message: d.message || parsed.msg || '',
          fields: Array.isArray(d.fields) ? d.fields : [],
          values: d.values || {},
          tool: d.tool,
          arguments: d.arguments || {},
          operationType: d.operationType || (d.values && d.values.operationType) || '',
          submitText: d.submitText || '提交',
          resolved: true,
          cancelled: false
        }
        displayContent = ''
      }
      break
    }
  }

  return {
    role,
    content: displayContent || '',
    dataTable,
    dataRowCount,
    dataStart,
    rangeStart,
    rangeEnd,
    toolCalls,
    ragRetrieve,
    interaction,
    result,
    messageId: item.messageId || null,
    turnId: item.messageId || null,
    status: item.status || 'SUCCESS',
    errorMsg: item.errorMsg || item.error_msg || null,
    isLoading: false,
    isStreaming: false,
    toolDetailVisible: false
  }
}

/* ------------------------- 草稿本地存储（页面端） ------------------------- */

const getDraftFromStorage = (conversationId) => {
  try {
    const data = localStorage.getItem(DRAFT_STORAGE_PREFIX + conversationId)
    return data ? JSON.parse(data) : null
  } catch (e) {
    console.error('从本地存储读取草稿失败:', e)
    return null
  }
}

const removeDraftFromStorage = (conversationId) => {
  try {
    localStorage.removeItem(DRAFT_STORAGE_PREFIX + conversationId)
  } catch (e) {
    console.error('从本地存储删除草稿失败:', e)
  }
}

/* ------------------------------ composable ------------------------------ */

/**
 * @param {object} options
 * @param {Ref<Array>} options.messages 消息列表
 * @param {Ref<Array>} options.conversations 会话列表
 * @param {Ref} options.activeId 当前会话 ID
 * @param {Ref<string>} options.conversationId 当前会话 ID（SSE 过程中可被后端回填）
 * @param {Ref<boolean>} options.isLoading 加载中标记
 * @param {boolean} options.mockMode 离线演示模式
 * @param {string} options.welcome 欢迎语（空字符串表示无欢迎消息）
 * @param {string} options.fallbackTitle 无会话时的标题
 * @param {boolean} options.persistDraft 是否启用草稿本地持久化（页面端）
 * @param {Function} options.clearInteractionData 清空交互卡片表单缓存
 * @param {Function} options.destroyEcharts 销毁全部图表实例
 * @param {Function} options.scrollToBottom 滚动到底部
 * @param {Ref<string>} options.input 输入框内容 ref（新建会话时清空）
 */
export function useChatSession(options) {
  const { messages, conversations, activeId, conversationId, isLoading, mockMode } = options
  const welcome = options.welcome || ''
  const persistDraft = !!options.persistDraft

  const currentConversationTitle = computed(() => {
    if (!activeId.value) return options.fallbackTitle || '新对话'
    const conv = conversations.value.find((c) => c.id === activeId.value)
    return (conv && conv.title) || options.fallbackTitle || '新对话'
  })

  const createWelcomeMessage = () => ({
    role: 'assistant',
    content: welcome,
    isLoading: false,
    isStreaming: false,
    toolCalls: [],
    ragRetrieve: null,
    interaction: null,
    result: null,
    dataTable: null
  })

  /** 加载最近会话列表（刷新列表时保留本地已加载的消息缓存，避免当前会话内容丢失） */
  async function initConversations() {
    if (mockMode) return
    try {
      const response = await fetchConversationListApi()
      if (response.data && Array.isArray(response.data)) {
        const cachedMessages = new Map(conversations.value.map((c) => [c.id, c.messages || []]))
        conversations.value = response.data.map((item) => ({
          id: item.conversationId,
          title: item.title || '未命名对话',
          messages: cachedMessages.get(item.conversationId) || []
        }))
      }
    } catch (error) {
      console.error('获取对话列表失败:', error)
    }
  }

  /** 切换会话：缓存优先，其次草稿，最后拉取历史记录 */
  async function switchConversation(id) {
    if (id === activeId.value) return
    // 切换前停止进行中的回答并销毁旧 ECharts 实例（DOM 已替换但实例残留会导致内存泄漏）
    options.onBeforeSwitch && options.onBeforeSwitch()
    options.destroyEcharts && options.destroyEcharts()
    options.clearInteractionData && options.clearInteractionData()
    activeId.value = id
    conversationId.value = id

    const conv = conversations.value.find((c) => c.id === id)
    if (conv && conv.messages && conv.messages.length) {
      messages.value = conv.messages
      if (persistDraft) removeDraftFromStorage(id)
      options.scrollToBottom(true)
      return
    }

    if (mockMode) {
      messages.value = []
      options.scrollToBottom(true)
      return
    }

    const draftMessages = persistDraft ? getDraftFromStorage(id) : null
    messages.value = [{ role: 'assistant', content: '正在加载历史记录…', isLoading: true, isStreaming: false, toolCalls: [], ragRetrieve: null }]
    try {
      const response = await getChatMemoryListByConversationId(id)
      if (response.data && Array.isArray(response.data)) {
        // 过滤工具重放的 USER 消息（content 为含 toolName 的 JSON 字符串）：仅作为请求入参持久化，不属于用户可读消息
        const historyMessages = response.data
          .filter((item) => !(item.type === 'USER' && isToolReplayJson(item.content)))
          .map(mapHistoryMessage)
        messages.value = historyMessages
        if (conv) conv.messages = historyMessages
        if (persistDraft) removeDraftFromStorage(id)
      } else {
        messages.value = draftMessages && draftMessages.length
          ? draftMessages
          : (welcome ? [createWelcomeMessage()] : [])
      }
    } catch (error) {
      console.error('获取历史记录失败:', error)
      messages.value = draftMessages && draftMessages.length
        ? draftMessages
        : (welcome ? [createWelcomeMessage()] : [])
    }
    options.scrollToBottom(true)
  }

  /** 新建会话：清空消息与表单缓存，回到欢迎态 */
  function startNewConversation() {
    if (activeId.value && persistDraft) removeDraftFromStorage(activeId.value)
    options.clearInteractionData && options.clearInteractionData()
    options.destroyEcharts && options.destroyEcharts()
    activeId.value = null
    conversationId.value = ''
    if (options.input) options.input.value = ''
    messages.value = welcome ? [createWelcomeMessage()] : []
    options.scrollToBottom(true)
  }

  /** 删除会话：乐观删除（先清前端再异步删除后端记录） */
  async function deleteConversation(id) {
    if (isLoading.value) {
      ElMessage.warning('正在回答中，请等待回答完成后再删除会话')
      return
    }
    try {
      await ElMessageBox.confirm('确定要删除该会话吗？此操作不可恢复。', '提示', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      })
      if (persistDraft) removeDraftFromStorage(id)
      const index = conversations.value.findIndex((c) => c.id === id)
      if (index !== -1) {
        conversations.value.splice(index, 1)
        if (activeId.value === id) startNewConversation()
      }
      if (!mockMode) {
        deleteByConversationId(id).catch((error) => console.error('删除对话失败:', error))
      }
    } catch (error) {
      if (error !== 'cancel') console.error('删除对话失败:', error)
    }
  }

  /** 确保存在会话：首次发送时按问题创建，返回会话 ID */
  async function ensureConversation(question) {
    if (conversationId.value) return conversationId.value
    const title = question.substring(0, 20) + (question.length > 20 ? '...' : '')

    if (mockMode) {
      const local = `local-${Date.now()}`
      conversationId.value = local
      conversations.value.unshift({ id: local, title, messages: [] })
      activeId.value = local
      return local
    }

    const res = await createConversationApi(question)
    const data = res?.data
    const id = (data && typeof data === 'object') ? data.conversationId : data
    if (!id) throw new Error('创建会话失败：未返回会话ID')
    conversationId.value = id
    activeId.value = id
    conversations.value.unshift({ id, title, messages: [] })
    return id
  }

  /** 把当前消息快照写回会话缓存，切换回来时无需重新拉取历史 */
  function cacheActiveConversation() {
    const conv = conversations.value.find((c) => c.id === conversationId.value)
    if (conv) conv.messages = JSON.parse(JSON.stringify(messages.value))
  }

  return {
    currentConversationTitle,
    initConversations,
    switchConversation,
    startNewConversation,
    deleteConversation,
    ensureConversation,
    cacheActiveConversation
  }
}
