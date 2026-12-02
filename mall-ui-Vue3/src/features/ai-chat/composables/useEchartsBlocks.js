/**
 * 消息区内 ECharts 图表块的初始化 / resize / 销毁
 *
 * 图表占位 div 由 renderMessage 在流结束后注入（data-echarts 属性携带 base64 option），
 * 本 composable 扫描容器内未初始化的占位元素并建图。
 */
import * as echarts from 'echarts'

/**
 * @param {object} options
 * @param {Ref<HTMLElement>} options.container 图表所在滚动容器
 * @param {Ref<Array>} options.messages 消息列表（回答进行中暂缓建图，避免频繁重建）
 */
export function useEchartsBlocks({ container, messages }) {
  // ECharts 实例缓存：key 为 DOM 元素
  const echartsInstances = new Map()

  function initEcharts() {
    const el = container.value
    if (!el) return
    // 流式输出中不初始化（renderMessage 流中也不注入占位，此处双保险）
    if (messages.value && messages.value.some((m) => m.isLoading)) return
    const els = el.querySelectorAll('.echarts-wrap[data-echarts]:not([data-echarts-init])')
    if (!els.length) return
    els.forEach((node) => {
      try {
        const encoded = node.getAttribute('data-echarts')
        const option = JSON.parse(decodeURIComponent(escape(atob(encoded))))
        const instance = echarts.init(node)
        instance.setOption(option)
        echartsInstances.set(node, instance)
        node.setAttribute('data-echarts-init', '1')
      } catch (error) {
        console.error('ECharts 初始化失败:', error)
        node.setAttribute('data-echarts-init', 'error')
      }
    })
  }

  function destroyAllEcharts() {
    echartsInstances.forEach((instance) => {
      try { instance.dispose() } catch (_) { /* 已销毁时忽略 */ }
    })
    echartsInstances.clear()
  }

  function handleEchartsResize() {
    echartsInstances.forEach((instance) => {
      try { instance.resize() } catch (_) { /* 忽略 */ }
    })
  }

  return { initEcharts, destroyAllEcharts, handleEchartsResize }
}
