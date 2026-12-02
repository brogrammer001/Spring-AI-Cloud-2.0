/**
 * 9999 查询结果分页（下一页 / 上一页 / 自定义区间，单次最多 10 条）
 *
 * 翻页不缓存、不追加对话：以静默请求取回 9999 表格后就地替换当前消息的数据，
 * 不产生新的用户气泡与 assistant 消息，让翻页始终停留在同一张表格上。
 */
import { ElMessage } from 'element-plus'
import { sendChatMessage } from '@/api/ai/aichat/chat'
import { createEventStream } from '@/utils/chatStream'
import { MAX_PAGE_SIZE } from '../constants'
import { parseNestedJson } from '../utils/renderers'
import { applyQueryRows } from './useStructuredResult'

/**
 * @param {object} options
 * @param {Ref<Array>} options.messages 消息列表
 * @param {Ref<boolean>} options.isLoading 全局加载中标记
 * @param {Ref<string>} options.conversationId 当前会话 ID
 * @param {boolean} options.mockMode 离线演示模式
 */
export function useDataPager({ messages, isLoading, conversationId, mockMode }) {
  /** 当前消息表格已展示的条数区间，如 11–20 */
  const dataShownRange = (message) => {
    const rows = message && message.dataTable ? message.dataTable.length : 0
    if (!rows) return ''
    const start = message.dataStart || 1
    return `${start}–${start + rows - 1}`
  }

  /** 是否还有后续数据：已知总数时按总数判断，未知总数时仅在满 10 条（可能还有下一页）时允许继续 */
  const hasMoreRows = (message) => {
    const rows = message && message.dataTable ? message.dataTable.length : 0
    if (!rows) return false
    const start = message.dataStart || 1
    if (message.dataRowCount == null) return rows >= MAX_PAGE_SIZE
    return start + rows - 1 < message.dataRowCount
  }

  /** 是否可回到上一页（当前窗口起始条数大于 1） */
  const canPrevPage = (message) => {
    const rows = message && message.dataTable ? message.dataTable.length : 0
    return !!rows && (message.dataStart || 1) > 1
  }

  /** 当前页码（按每页 10 条换算） */
  const dataCurrentPage = (message) => Math.floor(((message.dataStart || 1) - 1) / MAX_PAGE_SIZE) + 1

  /** 静默取回指定区间的数据并就地替换当前消息的表格 */
  async function loadDataPage(messageIndex, start, end) {
    const msg = messages.value[messageIndex]
    if (!msg || isLoading.value || msg.moreLoading) return

    if (mockMode) {
      ElMessage.info('离线演示模式：未连接后端，无法翻页')
      return
    }
    if (!conversationId.value) {
      ElMessage.warning('当前没有进行中的会话，请先发起一次查询')
      return
    }

    msg.moreLoading = true
    isLoading.value = true

    let receivedData = null
    let replyText = ''

    try {
      // 通过对话回传给 AI 由模型调用对应查询工具，避免前端硬编码后端分页参数名
      const response = await sendChatMessage(
        `请继续查询第 ${start} 至 ${end} 条数据（单次最多 ${MAX_PAGE_SIZE} 条，返回字段与上次保持一致）。`,
        conversationId.value,
        new AbortController().signal
      )
      if (!response.ok) throw new Error(`请求失败 (状态码: ${response.status})`)

      const es = createEventStream(response)
      // 只关心 9999 表格数据，忽略本轮 AI 的过程说明，避免翻页刷屏
      es.addEventListener('message', (e) => {
        const json = e.json
        if (!json) return
        let payload = json
        if (typeof json.content === 'string') {
          const text = json.content.trimStart()
          if (text.charAt(0) === '{' || text.charAt(0) === '[') {
            payload = parseNestedJson(json.content) || json
          }
        }
        if (payload && payload.code === 9999 && payload.data) {
          receivedData = payload.data
        } else if (typeof json.content === 'string' && !(payload && payload.code !== undefined)) {
          replyText += json.content
        }
      })
      await es.start()
    } catch (error) {
      console.error('翻页查询失败:', error)
    } finally {
      if (receivedData) {
        applyQueryRows(msg, receivedData, start)
      } else if (replyText.trim()) {
        ElMessage.info(replyText.trim().slice(0, 200))
      } else {
        ElMessage.warning('未获取到数据，请稍后重试')
      }
      msg.moreLoading = false
      isLoading.value = false
    }
  }

  /**
   * 发起"继续查询"：custom=false 取后续 10 条；custom=true 取用户输入的 xx–xx 区间
   */
  function requestMoreRows(messageIndex, custom) {
    const msg = messages.value[messageIndex]
    if (!msg || !msg.dataTable || !msg.dataTable.length || isLoading.value) return

    const loaded = msg.dataTable.length
    const total = msg.dataRowCount
    const start = custom ? Math.floor(Number(msg.rangeStart)) : (msg.dataStart || 1) + loaded
    let end = custom ? Math.floor(Number(msg.rangeEnd)) : start + MAX_PAGE_SIZE - 1

    if (!Number.isFinite(start) || !Number.isFinite(end) || start < 1) {
      ElMessage.warning('请输入正确的起止条数')
      return
    }
    if (end < start) {
      ElMessage.warning('结束条数不能小于起始条数')
      return
    }
    if (end - start + 1 > MAX_PAGE_SIZE) {
      ElMessage.warning(`单次最多查询 ${MAX_PAGE_SIZE} 条，请缩小查询范围`)
      return
    }
    if (total != null && start > total) {
      ElMessage.warning(`起始条数已超出总数（共 ${total} 条）`)
      return
    }
    if (total != null && end > total) end = total

    loadDataPage(messageIndex, start, end)
  }

  /** 上一页：回看当前窗口之前的 10 条（首段不足 10 条时从第 1 条开始） */
  function requestPrevPage(messageIndex) {
    const msg = messages.value[messageIndex]
    if (!msg || !msg.dataTable || !msg.dataTable.length || isLoading.value) return
    const currentStart = msg.dataStart || 1
    if (currentStart <= 1) return
    const end = currentStart - 1
    const start = Math.max(1, end - MAX_PAGE_SIZE + 1)
    loadDataPage(messageIndex, start, end)
  }

  return {
    dataShownRange,
    hasMoreRows,
    canPrevPage,
    dataCurrentPage,
    loadDataPage,
    requestMoreRows,
    requestPrevPage
  }
}
