import { getToken } from '@/utils/auth'

/**
 * 发送聊天消息（流式响应）
 * @param {string} question - 用户问题
 * @param {string} conversationId - 会话记忆ID
 * @param {AbortSignal} signal - 用于中止请求的信号
 * @param {string} messageId - 一轮对话ID（可选，前端重试时复用同一ID，后端据此保证落库幂等）
 * @returns {Response} fetch Response 对象，可用于读取流式数据
 */
export async function sendChatMessage(question, conversationId, signal, messageId) {
  let body = `question=${encodeURIComponent(question)}&conversationId=${conversationId}`
  if (messageId) {
    body += `&messageId=${encodeURIComponent(messageId)}`
  }
  const response = await fetch('/dev-api/ai-chat/ai/chat', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/x-www-form-urlencoded',
      'Authorization': 'Bearer ' + getToken()
    },
    body,
    signal
  })
  if (!response.ok) {
    throw new Error(`HTTP error! status: ${response.status}`)
  }
  return response
}

/**
 * 直接执行工具（非流式）
 * 确认卡片点击"同意"、或表单补充字段提交时调用：此时工具名与参数已确定，
 * 后端直接执行目标工具，跳过 RAG 检索、ToolSearch 选型与 LLM 推理。
 *
 * @param {string} toolName   - 工具名称（如 "deptCrud"）
 * @param {object} argsObj    - 合并后的完整参数（确认场景含 confirmed=true）
 * @param {string} conversationId - 会话记忆ID
 * @param {string} userMessage - 写入历史记录的用户消息文案（可选）
 * @returns {Promise<object>} 工具原始返回结构 { code, msg, data }
 */
export async function invokeToolDirectly(toolName, argsObj, conversationId, userMessage) {
  const response = await fetch('/dev-api/ai-chat/ai/tool/invoke', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'Authorization': 'Bearer ' + getToken()
    },
    body: JSON.stringify({
      conversationId,
      toolName,
      arguments: argsObj || {},
      userMessage
    })
  })
  if (!response.ok) {
    let errorMsg = `HTTP error! status: ${response.status}`
    try {
      const errorData = await response.json()
      if (errorData && errorData.msg) errorMsg = errorData.msg
    } catch (_) { /* 忽略非 JSON 错误体 */ }
    throw new Error(errorMsg)
  }
  return response.json()
}