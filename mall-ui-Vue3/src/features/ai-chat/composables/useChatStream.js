/**
 * SSE 事件流统一消费：正文、思考、工具调用、RAG 检索、结构化结果
 *
 * 基于 createEventStream 的事件分发，按事件类型 addEventListener，
 * 正文分片走 requestAnimationFrame 合批提交（后端按极短分片推送，
 * 若每片都写响应式数据会触发整篇 Markdown 反复重渲染造成卡顿）。
 */
import { createEventStream } from '@/utils/chatStream'
import { parseNestedJson } from '../utils/renderers'

/**
 * @param {object} options
 * @param {Ref<Array>} options.messages 消息列表
 * @param {Ref<boolean>} options.isLoading 加载中标记
 * @param {Ref<string>} options.conversationId 会话 ID（SSE 事件回填）
 * @param {object} options.controllerBox 中止控制器容器 { current }（收尾时清理）
 * @param {Function} options.applyStructuredResult 结构化分流
 * @param {Function} options.scrollToBottom 滚动到底部
 */
export function useChatStream({ messages, isLoading, conversationId, controllerBox, applyStructuredResult, scrollToBottom }) {
  /**
   * 消费一轮 SSE 事件流，写入 messages[index]
   * @param {Response} response fetch 响应
   * @param {number} index 承接本轮回复的 assistant 消息索引
   * @param {AbortController} controller 本轮请求的中止控制器
   */
  async function consumeStream(response, index, controller) {
    const es = createEventStream(response)
    let pendingText = ''
    let flushScheduled = false
    let contentStarted = false
    let finalized = false

    /** 立即把缓冲中的分片合并进消息正文（供收尾/错误等需要同步读取正文的场景调用） */
    const flushText = () => {
      flushScheduled = false
      if (!pendingText) return
      const msg = messages.value[index]
      if (!msg) { pendingText = ''; return }
      msg.content += pendingText
      pendingText = ''
    }

    const scheduleFlush = () => {
      if (flushScheduled) return
      flushScheduled = true
      if (typeof requestAnimationFrame === 'function') requestAnimationFrame(flushText)
      else setTimeout(flushText, 16)
    }

    /** 追加正文（写入缓冲，按帧合并提交）并滚动到底部 */
    const appendText = (text) => {
      if (!text) return
      pendingText += text
      scheduleFlush()
      scrollToBottom()
    }

    /** 把上一轮仍处于"调用中"的工具/RAG 检索标记为"完成" */
    const finishPendingTools = () => {
      const msg = messages.value[index]
      if (msg && msg.toolCalls) {
        msg.toolCalls.forEach((t) => {
          if (t.status === 'running') {
            t.status = 'done'
            t.endTime = Date.now()
          }
        })
      }
      if (msg && msg.ragRetrieve && msg.ragRetrieve.status === 'running') {
        msg.ragRetrieve.status = 'done'
        msg.ragRetrieve.endTime = Date.now()
      }
    }

    /** 流结束统一收尾（message_end / complete / start 返回后均可能触发，逻辑幂等） */
    const finalize = () => {
      if (finalized) return
      finalized = true
      flushText()
      const msg = messages.value[index]
      if (!msg) return
      // 仅当既无正文、也无结果条/交互卡片/数据表格/错误时才提示"无返回内容"
      if (!msg.content && !msg.errorMsg && !msg.result && !msg.interaction && !(msg.dataTable && msg.dataTable.length)) {
        msg.content = '(无返回内容)'
      }
      finishPendingTools()
      msg.isLoading = false
      msg.isStreaming = false
      isLoading.value = false
      if (controllerBox.current === controller) controllerBox.current = null
      scrollToBottom()
    }

    // 消息开始事件：回填后端分配的轮次ID（前端预生成，以后端为准），用于失败重试幂等
    es.addEventListener('message_start', (e) => {
      const json = e.json
      if (!json) return
      if (json.messageId) {
        const msg = messages.value[index]
        if (msg) msg.turnId = json.messageId
        const userMsg = messages.value[index - 1]
        if (userMsg && userMsg.role === 'user') userMsg.turnId = json.messageId
      }
      if (json.conversationId) conversationId.value = json.conversationId
    })

    // 正文内容（新协议 event: message + data: {"content":"分片文本"}；
    // 旧协议兼容 data: {"text":"..."} / {"code":...,"msg":...} / 纯文本）
    es.addEventListener('message', (e) => {
      const json = e.json
      const msg = messages.value[index]
      // 正文开始输出：仅首次分片时把上一轮仍"调用中"的工具/RAG 检索标记完成
      if (!contentStarted) {
        contentStarted = true
        finishPendingTools()
      }
      if (json && typeof json.content === 'string') {
        // 结构化数据（code 8001/9999）才会以 { 或 [ 开头；
        // 纯文本分片先做首字符判断，避免高频碎片每次都 JSON.parse 抛异常
        const head = json.content.trimStart().charAt(0)
        const nested = (head === '{' || head === '[') ? parseNestedJson(json.content) : null
        if (nested && nested.code !== undefined) {
          // 结构化协议：统一交给 applyStructuredResult 分流（卡片/结果条/表格）
          const handled = applyStructuredResult(nested, index)
          if (handled.appendMsg) appendText(nested.msg || '')
          if (handled.extraText) appendText(handled.extraText)
          if (msg) msg.isLoading = false
        } else {
          appendText(json.content)
        }
        if (json.conversationId && msg) msg.conversationId = json.conversationId
        return
      }
      if (json && typeof json.text === 'string') {
        appendText(json.text)
        return
      }
      if (json && json.code !== undefined) {
        // 旧协议 JSON 分片（code 200/500/8001/8002/8003/9999）：同样走统一分流
        const handled = applyStructuredResult(json, index)
        if (handled.appendMsg) appendText(json.msg || '')
        if (handled.extraText) appendText(handled.extraText)
        if (msg) msg.isLoading = false
        return
      }
      // 纯文本载荷（data 非 JSON）
      if (e.data && !json) appendText(e.data)
    })

    // 思考过程事件（event: thought）：累积到 thoughts 数组，不混入消息正文
    es.addEventListener('thought', (e) => {
      if (!e.json) return
      const msg = messages.value[index]
      if (!msg) return
      if (!msg.thoughts) msg.thoughts = []
      msg.thoughts.push(e.json)
      scrollToBottom()
    })

    // RAG 知识库检索事件（event: rag_retrieve）：单独存到 ragRetrieve 对象
    es.addEventListener('rag_retrieve', (e) => {
      const json = e.json
      const phase = (json && typeof json.content === 'string') ? json.content : (e.data || '')
      // success 事件会携带引用信息：knowledgeId / knowledgeName / documentName / chunkId / content
      const references = (json && json.metadata && Array.isArray(json.metadata.references))
        ? json.metadata.references
        : []
      const msg = messages.value[index]
      if (!msg) return
      if (json && json.conversationId && !msg.conversationId) msg.conversationId = json.conversationId
      if (phase === 'start' || phase === 'rag_retrieval') {
        msg.ragRetrieve = { status: 'running', result: 'pending', startTime: Date.now(), references: [] }
      } else if (phase === 'success' || phase === 'rag_retrieved') {
        if (msg.ragRetrieve) {
          msg.ragRetrieve.status = 'done'
          msg.ragRetrieve.result = 'success'
          msg.ragRetrieve.endTime = Date.now()
          msg.ragRetrieve.references = references
        } else {
          msg.ragRetrieve = { status: 'done', result: 'success', startTime: Date.now(), endTime: Date.now(), references }
        }
      } else if (phase === 'empty') {
        if (msg.ragRetrieve) {
          msg.ragRetrieve.status = 'done'
          msg.ragRetrieve.result = 'empty'
          msg.ragRetrieve.endTime = Date.now()
        } else {
          msg.ragRetrieve = { status: 'done', result: 'empty', startTime: Date.now(), endTime: Date.now() }
        }
      }
      scrollToBottom()
    })

    // 工具调用事件（event: tool_call）：兼容两种格式（直接工具名 / 包装文案），去重追加
    es.addEventListener('tool_call', (e) => {
      const json = e.json
      const rawText = (json && typeof json.content === 'string') ? json.content : (e.data || '')
      const toolMatch = rawText.match(/\[([^\]]+)\]/)
      let toolName = ''
      let description = ''
      if (toolMatch) {
        toolName = toolMatch[1]
        description = rawText.replace(/^\s*正在为您调用工具[:：]\s*/, '').replace(/[，,]\s*请稍候\s*$/, '').trim()
      } else {
        toolName = rawText.trim()
      }
      if (!toolName) toolName = '未知工具'
      const msg = messages.value[index]
      if (!msg) return
      if (!msg.toolCalls) msg.toolCalls = []
      // 避免同一工具重复添加（如流式重复输出）
      if (!msg.toolCalls.some((t) => t.toolName === toolName)) {
        // 收到新的工具调用时，把上一轮仍处于"调用中"的工具标记为"完成"
        msg.toolCalls.forEach((t) => {
          if (t.status === 'running') {
            t.status = 'done'
            t.endTime = Date.now()
          }
        })
        msg.toolCalls.push({
          toolName,
          description,
          status: 'running',
          index: json ? json.index : undefined,
          startTime: Date.now()
        })
      }
      scrollToBottom()
    })

    // 流结束（携带 messageId/conversationId 时回填）：message_end 即代表本轮正文已输出完毕，
    // 可能不再发送 complete：立即收尾并结束 SSE 读取，避免连接保活导致界面停在"生成中"
    es.addEventListener('message_end', (e) => {
      const json = e.json || {}
      const msg = messages.value[index]
      if (json.messageId && msg) msg.messageId = json.messageId
      if (json.conversationId) conversationId.value = json.conversationId
      // 兼容旧后端把状态载荷（如 {"state":"rag_start"}）也塞进 message_end 的情况：
      // 仅当是真正的结束载荷（带 messageId / metadata，或不带 state）时才收尾
      const isTerminal = !!json.messageId || json.metadata !== undefined || !json.state
      if (isTerminal) {
        finalize()
        es.close()
      }
    })

    // 服务端业务错误（event: error，如 data: {"state":"500"}）
    es.addEventListener('error', (e) => {
      const state = (e.json && e.json.state) || ''
      const errMsg = (e.json && (e.json.msg || e.json.message)) || '服务异常，请稍后重试'
      const msg = messages.value[index]
      if (msg) {
        msg.errorMsg = (msg.errorMsg ? msg.errorMsg + '\n' : '') + (state ? `[错误 ${state}] ` : '') + errMsg
      }
      scrollToBottom()
    })

    // 传输层错误（网络中断 / 用户中止）
    es.addEventListener('stream_error', (e) => {
      // 先合批落地已收到的分片，保证下面的"是否有正文"判断准确
      flushText()
      const msg = messages.value[index]
      if (!msg) return
      if (e.error && e.error.name === 'AbortError') {
        if (!msg.content) msg.content = '已停止'
      } else {
        msg.errorMsg = (e.error && e.error.message) || '连接中断'
      }
    })

    // 流关闭：统一收尾
    es.addEventListener('complete', finalize)

    await es.start()
    finalize()
  }

  return { consumeStream }
}
