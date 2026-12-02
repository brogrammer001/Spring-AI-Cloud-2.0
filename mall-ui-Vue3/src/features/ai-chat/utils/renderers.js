/**
 * AI 聊天共享渲染工具（无状态纯函数）
 * 两个入口（页面端 / 悬浮面板）共用，通过 variant 区分少量视觉差异：
 *   variant = 'page'  → views/index.vue 页面端
 *   variant = 'panel' → AiAssistant 悬浮面板
 */
import { md, mdUser } from '@/utils/markdown'

/* ------------------------------ 基础工具 ------------------------------ */

/** HTML 转义：\x26 为 & 的十六进制写法，避免实体串被编辑器/工具链二次解码 */
export const escapeHtml = (str) => String(str)
  .replace(/&/g, '\x26amp;')
  .replace(/</g, '\x26lt;')
  .replace(/>/g, '\x26gt;')
  .replace(/"/g, '\x26quot;')
  .replace(/'/g, '\x26#039;')

export const stripTags = (str) => String(str).replace(/<[^>]+>/g, '')

export const decodeEntities = (str) => String(str)
  .replace(/&amp;/g, '&')
  .replace(/&lt;/g, '<')
  .replace(/&gt;/g, '>')
  .replace(/&quot;/g, '"')
  .replace(/&#039;/g, "'")

/** 纯文本兜底转义（渲染异常时回退使用） */
const escapeBasic = (str) => String(str)
  .replace(/&/g, '&amp;')
  .replace(/</g, '&lt;')
  .replace(/>/g, '&gt;')

/**
 * 解析嵌套 JSON：正文分片可能是 {"code":..,"msg":..} 或 [{text:"{...}"}] 包装
 * 无法解析或非业务结构时返回 null
 */
export function parseNestedJson(buffer) {
  let parsed = null
  try { parsed = JSON.parse(buffer) } catch (_) { return null }
  if (parsed && typeof parsed === 'object' && parsed.msg !== undefined && parsed.code !== undefined) {
    return parsed
  }
  if (Array.isArray(parsed) && parsed.length > 0 && parsed[0] && parsed[0].text) {
    try {
      const textParsed = JSON.parse(parsed[0].text)
      if (textParsed && typeof textParsed === 'object') return textParsed
    } catch (_) { return null }
  }
  return null
}

/** 工具入参摘要：JSON 字符串转 "k=v, k2=v2" 形式，嵌套对象保持 JSON */
export function summarizeToolParams(paramsStr) {
  if (!paramsStr || typeof paramsStr !== 'string') return ''
  try {
    const obj = JSON.parse(paramsStr)
    if (!obj || typeof obj !== 'object') return ''
    return Object.entries(obj)
      .map(([k, v]) => `${k}=${typeof v === 'object' && v !== null ? JSON.stringify(v) : v}`)
      .join(', ')
  } catch (_) { return '' }
}

/* ------------------------------ Markdown 渲染 ------------------------------ */

/** 给 markdown 渲染出的 table 包裹横向滚动容器，防止宽度撑爆聊天框 */
const wrapTableScrollable = (match) => {
  const styled = match.replace(/<t([hd])([^>]*)>/g,
    '<t$1$2 style="max-width: 260px; word-break: break-word; overflow-wrap: anywhere;">')
  return `<div style="overflow-x: auto; max-width: 100%; -webkit-overflow-scrolling: touch;">${styled}</div>`
}

const isStreamingMessage = (message) => !!(message.isStreaming || message.isLoading)

/** 修复未闭合代码块，避免流式/复制粘贴场景下渲染错乱 */
const fixUnclosedFence = (content) => {
  const count = (content.match(/```/g) || []).length
  return count % 2 !== 0 ? `${content}\n``` : content
}

/**
 * 用户消息渲染：走 mdUser（html:false 自动转义原生 HTML，防 XSS）
 * 两个入口共用，无视觉差异
 */
export function renderUserMessage(message) {
  const content = String(message.content ?? '')
  try {
    let body = fixUnclosedFence(content)
    let html = mdUser.render(body)
    // 用户气泡内的表格也包一层横向滚动容器，防止撑爆气泡
    html = html.replace(/<table[^>]*>[\s\S]*?<\/table>/g, wrapTableScrollable)
    return html
  } catch (error) {
    console.error('用户消息 Markdown 渲染异常:', error)
    return escapeBasic(content)
  }
}

/**
 * AI 消息渲染（含用户角色分发）
 * @param {object} message 消息对象
 * @param {'page'|'panel'} variant 入口变体
 */
export function renderMessage(message, variant = 'page') {
  if (message.role === 'user') return renderUserMessage(message)
  if (!message.content) return ''

  try {
    let content = String(message.content)
    content = content.replace(/^data:/gm, '')
    content = content.replace(/\[DONE\]|done$/gi, '')
    content = fixUnclosedFence(content)
    // 仅在流式输出中移除结尾未闭合的加粗标记，流结束后保留原始内容
    if (isStreamingMessage(message)) {
      content = content.replace(/(\*\*|__)$/, '')
    }

    let html = md.render(content)
    html = html.replace(/<pre><code><\/code><\/pre>/g, '')

    // 表格滚动容器：页面端滚动 div + 单元格限宽；面板端 .ai-table-wrap + :deep 样式
    html = html.replace(/<table[^>]*>[\s\S]*?<\/table>/g, (match) => {
      if (variant === 'panel') return `<div class="ai-table-wrap">${match}</div>`
      return wrapTableScrollable(match)
    })

    // 识别 ECharts option 代码块，替换为图表占位容器
    // （流式输出中不渲染图表，等流结束后再渲染避免频繁重建）
    if (!isStreamingMessage(message)) {
      html = html.replace(/<pre><code(?:\s+class="[^"]*")?>([\s\S]*?)<\/code><\/pre>/g, (m, code) => {
        // highlight.js 会把 JSON 内容包裹 <span> 做语法高亮，需先去标签再反转义 HTML 实体
        const text = decodeEntities(stripTags(code))
        try {
          const option = JSON.parse(text)
          // ECharts option 必备特征字段
          if (option && typeof option === 'object' &&
              (option.series || option.xAxis || option.yAxis || option.baseOption)) {
            // 用 base64 编码 option 存到 data 属性，避免 HTML 转义问题
            const encoded = btoa(unescape(encodeURIComponent(JSON.stringify(option))))
            const cls = variant === 'panel' ? 'echarts-wrap' : 'echarts-wrap my-2'
            const height = variant === 'panel' ? 300 : 320
            return `<div class="${cls}" data-echarts="${encoded}" style="width:100%;height:${height}px;"></div>`
          }
        } catch (_) { /* 非 JSON 或非 ECharts，保留原样 */ }
        return m
      })
    }

    // 9999 数据查询结果表格：页面端沿用正文内嵌渲染（面板端由 DataTableBlock 单独渲染）
    if (variant === 'page' && Array.isArray(message.dataTable) && message.dataTable.length > 0) {
      const tableHtml = renderDataTable(message.dataTable, 'page')
      if (tableHtml) {
        const rowCountLabel = message.dataRowCount != null ? `（共 ${message.dataRowCount} 条）` : ''
        html += `<div class="mt-3 data-table-wrap" style="width: 100%; max-width: 100%;">
                   <div class="text-xs mb-1" style="color: #6b7280;">查询结果${rowCountLabel}</div>
                   <div style="overflow-x: auto; width: 100%; max-width: 100%; -webkit-overflow-scrolling: touch;">${tableHtml}</div>
                 </div>`
      }
    }

    // 8001 菜单导航改由模板中的结果条渲染"打开页面"按钮，正文不再注入链接，避免重复入口
    return html
  } catch (error) {
    console.error('Markdown 渲染异常:', error)
    if (variant === 'panel') return md.render(message.content || '')
    return '<div class="whitespace-pre-wrap" style="color: #4b5563;">' + String(message.content).replace(/data:/g, '') + '</div>'
  }
}

/**
 * 9999 查询结果表格渲染
 * @param {Array<object>} data 行数据
 * @param {'page'|'panel'} variant 入口变体（page 为内联样式表；panel 为 class 表，样式在 :deep 中）
 */
export function renderDataTable(data, variant = 'page') {
  if (!data || !data.length) return ''
  if (variant === 'panel') {
    const headers = Object.keys(data[0])
    let html = '<table class="ai-data-table"><thead><tr>'
    headers.forEach((header) => { html += `<th>${escapeHtml(header)}</th>` })
    html += '</tr></thead><tbody>'
    data.forEach((row) => {
      html += '<tr>'
      headers.forEach((header) => {
        const value = row[header]
        html += `<td>${value !== undefined && value !== null ? escapeHtml(value) : ''}</td>`
      })
      html += '</tr>'
    })
    html += '</tbody></table>'
    return html
  }

  // 页面端：不强制 width:100%，列多时由外层容器 overflow-x 滚动；单元格限宽允许换行
  const headers = Object.keys(data[0])
  let html = '<table border="1" cellpadding="4" cellspacing="0" style="border-collapse: collapse; min-width: 100%; width: auto; font-size: 12px; table-layout: auto; border: 1px solid #e5e7eb; border-radius: 8px; overflow: hidden;">'
  html += '<thead><tr>'
  headers.forEach((header) => {
    html += `<th style="background: #f4f5f7; color: #111827; padding: 6px 8px; text-align: left; max-width: 220px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; border-bottom: 1px solid #e5e7eb;" title="${header}">${header}</th>`
  })
  html += '</tr></thead><tbody>'
  data.forEach((row) => {
    html += '<tr>'
    headers.forEach((header) => {
      const value = row[header]
      const text = value !== undefined && value !== null ? String(value) : ''
      html += `<td style="padding: 6px 8px; color: #4b5563; border-top: 1px solid #e5e7eb; max-width: 220px; word-break: break-all; overflow-wrap: anywhere;">${text}</td>`
    })
    html += '</tr>'
  })
  html += '</tbody></table>'
  return html
}
