/**
 * 结构化业务码统一分流（200 / 500 / 8001 / 8002 / 8003 / 9999）
 *
 * SSE message 事件（新旧协议）、工具重放直连结果、离线演示三处复用，避免逻辑分叉。
 *
 * applyStructuredResult 返回值 { appendMsg, extraText }：
 * - appendMsg 为 false 时不把 msg 写进正文，避免与卡片/结果条上的提示文案重复
 * - extraText 为需要额外追加到正文的内容（如数据查询的 summary）
 */
import { MAX_PAGE_SIZE } from '../constants'

/** 取本条消息最后一次工具调用的名称，用于 8002/8003 未下发 tool 字段时兜底定位重放目标 */
export function lastToolNameOf(msgRef) {
  const calls = (msgRef && msgRef.toolCalls) || []
  const last = calls[calls.length - 1]
  return (last && last.toolName) || ''
}

/**
 * 把 9999 查询结果写入消息：start 为该批数据的起始条数，同时推算下一段自定义区间
 * （模块级纯函数：结构化分流、历史映射、数据分页三处共用）
 */
export function applyQueryRows(msgRef, data, start) {
  msgRef.dataTable = Array.isArray(data.result) ? data.result : []
  msgRef.dataRowCount = data.rowCount
  msgRef.dataStart = start
  const rows = msgRef.dataTable.length
  const total = data.rowCount
  const nextStart = start + rows
  const exhausted = total != null && nextStart > total
  msgRef.rangeStart = exhausted ? null : nextStart
  msgRef.rangeEnd = exhausted
    ? null
    : Math.min(nextStart + MAX_PAGE_SIZE - 1, total != null ? Math.max(total, nextStart) : nextStart + MAX_PAGE_SIZE - 1)
}

/**
 * 结构化分流 composable
 * @param {object} options
 * @param {Ref<Array>} options.messages 消息列表
 * @param {object} options.interactionFormData 交互卡片表单数据（reactive，8002 时回填 values）
 * @param {Function} options.openRouteDialog (url) => void，8001 自动跳转回调（入口各自的弹窗实现）
 */
export function useStructuredResult({ messages, interactionFormData, openRouteDialog }) {
  /**
   * @param {object} json 后端原始结构 { code, msg, data }
   * @param {number} messageIndex 目标消息在 messages 中的索引
   * @param {boolean} autoOpenRoute 8001 是否自动打开路由弹窗（历史回放 / 演示场景传 false）
   */
  function applyStructuredResult(json, messageIndex, autoOpenRoute = true) {
    const msgRef = messages.value[messageIndex]
    if (!msgRef || !json || json.code === undefined) {
      return { appendMsg: true, extraText: '' }
    }

    const code = json.code
    const data = json.data

    // 8002：表单补全（text/number/textarea/select/radio），values 用于回填已有参数
    if (code === 8002 && data && typeof data === 'object') {
      msgRef.interaction = {
        type: 'form',
        title: data.title || '请补充信息',
        message: data.message || json.msg || '',
        fields: Array.isArray(data.fields) ? data.fields : [],
        values: data.values || {},
        // 后端 8002 可能不带 tool 字段，回退到本条消息最后一次工具调用，保证提交时能"重新调用同名工具"
        tool: data.tool || lastToolNameOf(msgRef),
        arguments: data.arguments || {},
        operationType: data.operationType || (data.values && data.values.operationType) || '',
        submitText: data.submitText || '提交',
        mode: data.mode || '',
        candidates: Array.isArray(data.candidates) ? data.candidates : [],
        multiSelect: !!data.multiSelect,
        allowSelectAll: !!data.allowSelectAll,
        refineFields: Array.isArray(data.refineFields) ? data.refineFields : [],
        total: data.total || 0,
        issuedAt: data.issuedAt || null,
        resolved: false,
        cancelled: false
      }
      // 用 values 回填表单，保证"上次已填参数"闭环
      interactionFormData[messageIndex] = { ...(data.values || {}), __selected: [] }
      return { appendMsg: false, extraText: '' }
    }

    // 8003：用户确认（同意后原样重放 data.arguments，其中已注入 confirmed=true）
    if (code === 8003 && data && typeof data === 'object') {
      msgRef.interaction = {
        type: 'confirm',
        title: data.title || '请确认',
        message: data.message || json.msg || '',
        confirmText: data.confirmText || '同意',
        cancelText: data.cancelText || '取消',
        tool: data.tool || lastToolNameOf(msgRef),
        arguments: data.arguments || {},
        values: data.values || {},
        fields: Array.isArray(data.fields) ? data.fields : [],
        operationType: data.operationType || (data.arguments && data.arguments.operationType) || '',
        issuedAt: data.issuedAt || null,
        resolved: false,
        cancelled: false
      }
      return { appendMsg: false, extraText: '' }
    }

    // 8001：菜单导航，data 为组件路径，直接打开对应页面
    if (code === 8001 && typeof data === 'string' && data.trim()) {
      msgRef.result = {
        kind: 'nav',
        code,
        msg: json.msg || '已为您打开对应菜单。',
        routeUrl: data.trim()
      }
      if (autoOpenRoute) {
        setTimeout(() => { openRouteDialog && openRouteDialog(data.trim()) }, 500)
      }
      return { appendMsg: false, extraText: '' }
    }

    // 9999：数据查询结果表格（后端单次最多返回 10 条，分页信息用于"继续查询"）
    if (code === 9999 && data && typeof data === 'object') {
      applyQueryRows(msgRef, data, 1)
      return { appendMsg: false, extraText: data.summary ? '\n\n' + data.summary : '' }
    }

    // 200：常规成功
    if (code === 200) {
      msgRef.result = { kind: 'success', code, msg: json.msg || '操作成功' }
      return { appendMsg: false, extraText: '' }
    }

    // 500：业务失败（非法操作类型 / 记录不存在 / 远程失败 / 系统异常等）
    if (code === 500) {
      msgRef.result = { kind: 'error', code, msg: json.msg || '操作失败' }
      return { appendMsg: false, extraText: '' }
    }

    return { appendMsg: true, extraText: '' }
  }

  return { applyStructuredResult }
}
