/**
 * 交互卡片（8003 确认 / 8002 表单补全 / 消歧）状态与处理
 */
import { ElMessage } from 'element-plus'
import { sendChatMessage, invokeToolDirectly } from '@/api/ai/aichat/chat'
import { operationLabel } from '../constants'

/**
 * @param {object} options
 * @param {Ref<Array>} options.messages 消息列表
 * @param {Ref<boolean>} options.isLoading 加载中标记
 * @param {Ref<string>} options.conversationId 当前会话 ID
 * @param {object} options.interactionFormData 交互卡片表单数据（reactive，key = 消息索引）
 * @param {boolean} options.mockMode 离线演示模式
 * @param {Function} options.applyStructuredResult 结构化分流
 * @param {Function} options.scrollToBottom 滚动到底部
 * @param {Function} options.cacheActiveConversation 会话缓存回写
 * @param {Function} options.consumeStream SSE 消费（取消回传复用）
 * @param {object} options.controllerBox 中止控制器容器 { current }
 */
export function useInteractionCards(options) {
  const { messages, isLoading, conversationId, interactionFormData, mockMode, applyStructuredResult, scrollToBottom, cacheActiveConversation, consumeStream, controllerBox } = options

  /**
   * 安全获取/初始化指定消息索引下的表单数据。模板里 v-model 应通过此方法间接访问，
   * 避免历史回放时 interactionFormData[index] 缺失导致 "Cannot read properties of undefined"；
   * 初始化时用 interaction.values 回填"上次已填参数"
   */
  function ensureFormData(idx) {
    if (!interactionFormData[idx]) {
      const msg = messages.value[idx]
      const values = (msg && msg.interaction && msg.interaction.values) || {}
      interactionFormData[idx] = { ...values }
    }
    return interactionFormData[idx]
  }

  /** 合并 arguments 与用户表单值，保留原始结构但用用户输入覆盖/补充同名字段 */
  function mergeInteractionArguments(interaction, formValues) {
    const base = interaction.arguments && typeof interaction.arguments === 'object'
      ? { ...interaction.arguments }
      : {}
    if (formValues && typeof formValues === 'object') {
      Object.keys(formValues).forEach((k) => {
        const v = formValues[k]
        if (v !== '' && v !== null && v !== undefined) base[k] = v
      })
    }
    return base
  }

  /** 消歧候选勾选状态 */
  function isCandidateSelected(idx, id) {
    const selected = ensureFormData(idx).__selected || []
    return selected.some((v) => String(v) === String(id))
  }

  function isAllSelected(idx) {
    const msg = messages.value[idx]
    const candidates = (msg && msg.interaction && msg.interaction.candidates) || []
    const selected = ensureFormData(idx).__selected || []
    return candidates.length > 0 && selected.length >= candidates.length
  }

  function toggleCandidate(idx, id) {
    const msg = messages.value[idx]
    if (!msg || !msg.interaction || msg.interaction.resolved) return
    const formData = ensureFormData(idx)
    const selected = formData.__selected || []
    if (msg.interaction.multiSelect) {
      formData.__selected = selected.some((v) => String(v) === String(id))
        ? selected.filter((v) => String(v) !== String(id))
        : [...selected, id]
    } else {
      formData.__selected = [id]
    }
  }

  function toggleSelectAll(idx) {
    const msg = messages.value[idx]
    if (!msg || !msg.interaction || msg.interaction.resolved) return
    const formData = ensureFormData(idx)
    const candidates = msg.interaction.candidates || []
    formData.__selected = isAllSelected(idx) ? [] : candidates.map((c) => c.id)
  }

  /**
   * 取消回传：用户点击「取消」后，把"已拒绝执行"作为一轮对话回传给 AI
   * （不重放工具、不修改业务数据）。无会话上下文或离线演示模式下仅保留本地取消标记。
   */
  async function notifyAiOfCancellation(interaction) {
    if (mockMode || !conversationId.value) return

    const actionText = operationLabel(interaction.operationType) || interaction.title || '该操作'
    const toolText = interaction.tool || '未知工具'
    const question = `我取消了「${actionText}」操作（工具：${toolText}），本次没有做任何修改，请确认取消并给出后续建议。`

    // 新起一条 assistant 消息承接 AI 的确认回复（不占用用户气泡，取消动作已在卡片上标注）
    messages.value.push({
      role: 'assistant',
      content: '',
      isLoading: true,
      isStreaming: true,
      toolCalls: [],
      ragRetrieve: null
    })
    const index = messages.value.length - 1
    isLoading.value = true
    scrollToBottom(true)

    const controller = new AbortController()
    controllerBox.current = controller
    try {
      const response = await sendChatMessage(question, conversationId.value, controller.signal)
      if (!response.ok) throw new Error(`请求失败 (状态码: ${response.status})`)
      await consumeStream(response, index, controller)
    } catch (error) {
      const msg = messages.value[index]
      if (msg) {
        msg.isLoading = false
        msg.isStreaming = false
        msg.errorMsg = error.message || '取消回传失败'
      }
      isLoading.value = false
    }
    cacheActiveConversation()
  }

  /**
   * 确认按钮回调：把 data.arguments（含 confirmed=true）原样重放 data.tool
   * 取消时标记为 cancelled，并把"用户拒绝"回传给 AI
   */
  async function handleConfirmAction(messageIndex, approved) {
    const msg = messages.value[messageIndex]
    if (!msg || !msg.interaction || msg.interaction.resolved) return

    if (!approved) {
      msg.interaction.resolved = true
      msg.interaction.cancelled = true
      msg.interaction.message = (msg.interaction.message || '') + '\n\n（用户已取消）'
      scrollToBottom()
      notifyAiOfCancellation(msg.interaction)
      return
    }

    const interaction = msg.interaction
    const toolName = interaction.tool
    // arguments 已在后端返回时自动注入 confirmed=true，直接用；再合并用户在卡片中修改的参数
    const editedArgs = {}
    const formData = ensureFormData(messageIndex)
    for (const field of interaction.fields || []) {
      const value = formData[field.name]
      if (value !== undefined && value !== null && String(value).trim() !== '') {
        editedArgs[field.name] = value
      }
    }
    const args = { ...(interaction.arguments || {}), ...editedArgs }

    if (!toolName) {
      ElMessage.error('工具名称缺失，无法重放')
      return
    }

    await replayInteractionTool(messageIndex, toolName, args, `确认执行「${interaction.title || toolName}」`)
  }

  /**
   * 消歧表单提交：补充筛选重新查询 / 单条处理 / 多选转批量删除
   */
  async function submitDisambiguation(messageIndex, interaction, formValues) {
    const selected = formValues.__selected || []
    const refineValues = {}
    for (const field of interaction.refineFields || []) {
      const value = formValues[field.name]
      if (value !== undefined && value !== null && String(value).trim() !== '') {
        refineValues[field.name] = String(value).trim()
      }
    }
    const baseArgs = interaction.arguments && typeof interaction.arguments === 'object'
      ? { ...interaction.arguments }
      : {}

    if (Object.keys(refineValues).length && selected.length === 0) {
      await replayInteractionTool(messageIndex, interaction.tool, { ...baseArgs, ...refineValues },
        `按条件重新查询「${interaction.title || interaction.tool}」`)
      return
    }
    if (selected.length === 0) {
      ElMessage.warning('请勾选记录，或补充筛选条件重新查询')
      return
    }
    if (selected.length === 1) {
      const fieldName = (interaction.fields && interaction.fields[0] && interaction.fields[0].name) || 'name'
      await replayInteractionTool(messageIndex, interaction.tool,
        { ...baseArgs, [fieldName]: selected[0] },
        `确认处理「${interaction.title || interaction.tool}」`)
      return
    }
    await replayInteractionTool(messageIndex, interaction.tool,
      { ...baseArgs, action: 'selectAll', selectedNames: selected },
      `确认批量处理选中的 ${selected.length} 条记录`)
  }

  /** 表单提交回调：把用户填写的表单值合并进 interaction.arguments，然后重放 */
  async function handleFormSubmit(messageIndex) {
    const msg = messages.value[messageIndex]
    if (!msg || !msg.interaction || msg.interaction.resolved) return

    const interaction = msg.interaction
    const formValues = ensureFormData(messageIndex)

    if (interaction.mode === 'disambiguate') {
      await submitDisambiguation(messageIndex, interaction, formValues)
      return
    }

    // 必填校验
    for (const field of interaction.fields || []) {
      if (field.required) {
        const v = formValues[field.name]
        if (v === undefined || v === null || String(v).trim() === '') {
          ElMessage.warning(`请填写：${field.label || field.name}`)
          return
        }
      }
    }

    const mergedArgs = mergeInteractionArguments(interaction, formValues)
    await replayInteractionTool(messageIndex, interaction.tool, mergedArgs,
      `提交「${interaction.title || interaction.tool}」表单`)
  }

  /** 表单取消回调：标记 cancelled，并把"用户拒绝"回传给 AI */
  function handleFormCancel(messageIndex) {
    const msg = messages.value[messageIndex]
    if (!msg || !msg.interaction || msg.interaction.resolved) return
    msg.interaction.resolved = true
    msg.interaction.cancelled = true
    msg.interaction.message = (msg.interaction.message || '') + '\n\n（用户已取消）'
    scrollToBottom()
    notifyAiOfCancellation(msg.interaction)
  }

  /**
   * 通用执行方法：调用 invokeToolDirectly → 直接执行已知工具 → 新增 assistant 消息承接结果
   * 工具名与参数已确定，跳过 RAG 检索与 ToolSearch 选型，不再走 chat 流式链路
   */
  async function replayInteractionTool(messageIndex, toolName, argsObj, userMessage) {
    const sourceMsg = messages.value[messageIndex]
    if (!sourceMsg) return

    // 离线演示模式：后端不可达，不发起真实重放，仅提示（演示卡片保持可点击、状态不变）
    if (mockMode) {
      ElMessage.warning('离线演示模式：未连接后端，已跳过工具执行')
      return
    }
    if (isLoading.value) {
      ElMessage.warning('正在处理中，请稍候')
      return
    }
    if (!conversationId.value) {
      ElMessage.error('会话 ID 丢失，请刷新页面重试')
      return
    }
    // 中断时效：把卡片签发时间带回后端，过期后后端拒绝执行
    if (sourceMsg.interaction && sourceMsg.interaction.issuedAt) {
      argsObj = { ...argsObj, __issuedAt: sourceMsg.interaction.issuedAt }
    }
    // 校验通过后才标记卡片已处理，避免校验失败时卡片被锁死
    sourceMsg.interaction.resolved = true

    // 先在当前 assistant 消息正文里追加一行提示，再新起一个 assistant 消息承接执行结果
    sourceMsg.content += `\n\n✅ 已确认，正在执行「${toolName}」...`
    sourceMsg.isLoading = false

    const assistantMessage = {
      role: 'assistant',
      content: '',
      isLoading: true,
      isStreaming: true,
      toolCalls: [{ toolName, description: '直接执行已确认的工具', status: 'done', startTime: Date.now() }],
      ragRetrieve: null
    }
    messages.value.push(assistantMessage)
    scrollToBottom(true)

    isLoading.value = true
    const newMsgIndex = messages.value.length - 1

    try {
      // 直连接口：跳过 RAG 检索与 ToolSearch 选型，直接执行已知工具
      const json = await invokeToolDirectly(toolName, argsObj, conversationId.value, userMessage)
      const m = messages.value[newMsgIndex]
      const handled = applyStructuredResult(json, newMsgIndex)
      let text = ''
      if (handled.appendMsg) text += json.msg || ''
      if (handled.extraText) text += handled.extraText
      if (text) m.content = text
    } catch (error) {
      console.error('工具直连执行出错:', error)
      const m = messages.value[newMsgIndex]
      if (m) m.errorMsg = error.message || '工具执行失败'
    } finally {
      const m = messages.value[newMsgIndex]
      if (m) {
        // 仅当既无正文、也无结果条/交互卡片/数据表格/错误时才提示"无返回内容"
        if (!m.content && !m.errorMsg && !m.result && !m.interaction && !(m.dataTable && m.dataTable.length)) {
          m.content = '(无返回内容)'
        }
        m.isLoading = false
        m.isStreaming = false
      }
      isLoading.value = false
      cacheActiveConversation()
      scrollToBottom()
    }
  }

  return {
    ensureFormData,
    handleConfirmAction,
    handleFormSubmit,
    handleFormCancel,
    isCandidateSelected,
    isAllSelected,
    toggleCandidate,
    toggleSelectAll
  }
}
