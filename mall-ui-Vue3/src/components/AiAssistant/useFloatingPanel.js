/**
 * 悬浮面板定位与拖拽（仅悬浮机器人使用）
 *
 * 规则：
 * - 悬浮球可自由拖动，位置持久化到 localStorage，并在视口内夹取；
 * - 面板以悬浮球为锚点定位（优先上方右对齐），与球重叠时朝位移最小方向避让；
 * - 拖拽面板标题栏可移动面板，偏移量基于默认锚点计算，保证球移动时面板跟随。
 */
import { computed, nextTick, ref } from 'vue'

const BUBBLE_SIZE = 62
const PANEL_GAP = 14

function readPos(key) {
  try {
    const raw = localStorage.getItem(key)
    if (!raw) return null
    const pos = JSON.parse(raw)
    if (typeof pos.x !== 'number' || typeof pos.y !== 'number') return null
    return pos
  } catch (_) {
    return null
  }
}

function savePos(key, pos) {
  try { localStorage.setItem(key, JSON.stringify(pos)) } catch (_) { /* 忽略存储异常 */ }
}

function clamp(value, min, max) {
  return Math.min(Math.max(value, min), Math.max(min, max))
}

/**
 * @param {object} options
 * @param {Ref<HTMLElement>} options.bubbleRef 悬浮球元素
 * @param {Ref<HTMLElement>} options.panelRef 面板元素
 * @param {Ref<boolean>} options.panelVisible 面板是否展开
 * @param {string} options.storageKey 悬浮球位置持久化 key
 */
export function useFloatingPanel({ bubbleRef, panelRef, panelVisible, storageKey }) {
  const bubblePos = ref(readPos(storageKey))
  const panelPos = ref(null) // 面板实际位置：由悬浮球位置 + 用户拖动偏移推导
  const panelOffset = ref({ x: 0, y: 0 }) // 手动拖动面板后相对默认锚点的偏移

  const bubbleStyle = computed(() => {
    if (!bubblePos.value) return {}
    return { left: `${bubblePos.value.x}px`, top: `${bubblePos.value.y}px`, right: 'auto', bottom: 'auto' }
  })

  const panelStyle = computed(() => {
    if (!panelPos.value) return {}
    return { left: `${panelPos.value.x}px`, top: `${panelPos.value.y}px`, right: 'auto', bottom: 'auto' }
  })

  function clampBubble(pos) {
    return {
      x: clamp(pos.x, 8, window.innerWidth - BUBBLE_SIZE - 8),
      y: clamp(pos.y, 8, window.innerHeight - BUBBLE_SIZE - 8)
    }
  }

  /** 取悬浮球当前坐标：优先使用已拖动的持久化位置，否则读取实际渲染位置 */
  function getBubblePos() {
    if (bubblePos.value) return { x: bubblePos.value.x, y: bubblePos.value.y }
    const rect = bubbleRef.value?.getBoundingClientRect()
    if (!rect) return null
    return { x: rect.left, y: rect.top }
  }

  /** 以悬浮球为锚点计算面板默认位置：优先放在球的上方并右对齐，空间不足时放到下方，最后统一夹在视口内 */
  function calcPanelPos(bubbleX, bubbleY, panelWidth, panelHeight) {
    let x = bubbleX + BUBBLE_SIZE - panelWidth
    let y = bubbleY - panelHeight - PANEL_GAP
    if (y < 8) y = bubbleY + BUBBLE_SIZE + PANEL_GAP
    return {
      x: clamp(x, 8, window.innerWidth - panelWidth - 8),
      y: clamp(y, 8, window.innerHeight - panelHeight - 8)
    }
  }

  /** 计算两个矩形的重叠面积（无重叠返回 0） */
  function overlapArea(ax, ay, aw, ah, bx, by, bw, bh) {
    const w = Math.min(ax + aw, bx + bw) - Math.max(ax, bx)
    const h = Math.min(ay + ah, by + bh) - Math.max(ay, by)
    return w > 0 && h > 0 ? w * h : 0
  }

  /** 若面板与悬浮球重叠，则朝位移最小的方向把面板挪开，保证不遮挡机器人图标 */
  function avoidBubble(x, y, panelWidth, panelHeight, bubbleX, bubbleY) {
    const left = clamp(x, 8, window.innerWidth - panelWidth - 8)
    const top = clamp(y, 8, window.innerHeight - panelHeight - 8)

    const pad = 8
    const bLeft = bubbleX - pad
    const bRight = bubbleX + BUBBLE_SIZE + pad
    const bTop = bubbleY - pad
    const bBottom = bubbleY + BUBBLE_SIZE + pad

    const overlapX = left < bRight && left + panelWidth > bLeft
    const overlapY = top < bBottom && top + panelHeight > bTop
    if (!overlapX || !overlapY) return { x: left, y: top }

    const candidates = [
      { x: left, y: bTop - panelHeight }, // 球的上方
      { x: left, y: bBottom }, // 球的下方
      { x: bLeft - panelWidth, y: top }, // 球的左侧
      { x: bRight, y: top } // 球的右侧
    ]
    let best = null
    let fallback = null
    candidates.forEach((item) => {
      const nx = clamp(item.x, 8, window.innerWidth - panelWidth - 8)
      const ny = clamp(item.y, 8, window.innerHeight - panelHeight - 8)
      const area = overlapArea(nx, ny, panelWidth, panelHeight, bLeft, bTop, bRight - bLeft, bBottom - bTop)
      const distance = Math.abs(nx - left) + Math.abs(ny - top)
      if (area === 0) {
        if (!best || distance < best.distance) best = { x: nx, y: ny, distance }
        return
      }
      // 视口过小时无法完全避开，退化为重叠面积最小的位置
      if (!fallback || area < fallback.area) fallback = { x: nx, y: ny, area }
    })
    if (best) return { x: best.x, y: best.y }
    return fallback ? { x: fallback.x, y: fallback.y } : { x: left, y: top }
  }

  /** 面板最终位置 = 悬浮球锚点位置 + 用户拖动偏移，再避让悬浮球 */
  function computePanelPos(bubbleX, bubbleY, panelWidth, panelHeight) {
    const base = calcPanelPos(bubbleX, bubbleY, panelWidth, panelHeight)
    return avoidBubble(
      base.x + panelOffset.value.x,
      base.y + panelOffset.value.y,
      panelWidth,
      panelHeight,
      bubbleX,
      bubbleY
    )
  }

  /** 面板跟随悬浮球重新定位（保留拖动偏移，并避免遮挡球体） */
  function placePanelNearBubble() {
    const panel = panelRef.value
    const bubble = getBubblePos()
    if (!panel || !bubble) return
    const width = panel.offsetWidth || 460
    const height = panel.offsetHeight || Math.min(700, window.innerHeight - 120)
    panelPos.value = computePanelPos(bubble.x, bubble.y, width, height)
  }

  let dragState = null
  let suppressClickUntil = 0

  function onBubbleDown(event) {
    if (event.button !== 0) return
    const rect = bubbleRef.value.getBoundingClientRect()
    startDrag('bubble', { x: rect.left, y: rect.top }, event)
  }

  /** 按住面板标题栏拖动面板；按钮区域不触发拖动 */
  function onPanelDragDown(event) {
    if (event.button !== 0) return
    if (event.target.closest('button, input, textarea, select')) return
    const panel = panelRef.value
    if (!panel) return
    startDrag('panel', panelPos.value || { x: panel.offsetLeft, y: panel.offsetTop }, event)
  }

  function onBubbleClick() {
    if (Date.now() < suppressClickUntil) return
    togglePanel()
  }

  function startDrag(kind, origin, event) {
    dragState = {
      kind,
      originX: origin.x,
      originY: origin.y,
      startX: event.clientX,
      startY: event.clientY,
      moved: false,
      target: event.currentTarget
    }
    dragState.target.classList.add('is-dragging')
    window.addEventListener('pointermove', onPointerMove)
    window.addEventListener('pointerup', onPointerUp)
  }

  function onPointerMove(event) {
    if (!dragState) return
    const dx = event.clientX - dragState.startX
    const dy = event.clientY - dragState.startY
    if (!dragState.moved && Math.hypot(dx, dy) < 4) return
    dragState.moved = true

    if (dragState.kind === 'bubble') {
      bubblePos.value = clampBubble({ x: dragState.originX + dx, y: dragState.originY + dy })
      if (panelVisible.value) placePanelNearBubble()
      return
    }

    // 拖动面板：实时更新偏移，并保证不遮挡悬浮球
    const panel = panelRef.value
    const bubble = getBubblePos()
    if (!panel || !bubble) return
    const width = panel.offsetWidth
    const height = panel.offsetHeight
    const base = calcPanelPos(bubble.x, bubble.y, width, height)
    const next = avoidBubble(dragState.originX + dx, dragState.originY + dy, width, height, bubble.x, bubble.y)
    panelPos.value = next
    panelOffset.value = { x: next.x - base.x, y: next.y - base.y }
  }

  function onPointerUp() {
    if (!dragState) return
    const { moved, target } = dragState
    target.classList.remove('is-dragging')

    if (moved) {
      suppressClickUntil = Date.now() + 300
      if (bubblePos.value) savePos(storageKey, bubblePos.value)
    }

    dragState = null
    window.removeEventListener('pointermove', onPointerMove)
    window.removeEventListener('pointerup', onPointerUp)
  }

  /** 展开面板：先按悬浮球位置预估坐标，避免先出现在默认位置再跳动的闪动 */
  async function openPanel(onOpened) {
    const rect = bubbleRef.value?.getBoundingClientRect()
    if (rect) {
      const width = window.innerWidth <= 560 ? window.innerWidth - 24 : 460
      const height = window.innerWidth <= 560
        ? Math.min(Math.round(window.innerHeight * 0.78), window.innerHeight - 100)
        : Math.min(700, window.innerHeight - 120)
      panelPos.value = computePanelPos(rect.left, rect.top, width, height)
    }
    panelVisible.value = true
    await nextTick()
    // 面板渲染后按真实尺寸再次对齐悬浮球
    placePanelNearBubble()
    if (onOpened) onOpened()
  }

  function closePanel() {
    panelVisible.value = false
  }

  async function togglePanel(onOpened, onClosed) {
    if (panelVisible.value) {
      closePanel()
      if (onClosed) onClosed()
    } else {
      await openPanel(onOpened)
    }
  }

  /** 视口尺寸变化：重新夹取悬浮球位置并让面板跟随 */
  function handleResize() {
    if (bubblePos.value) bubblePos.value = clampBubble(bubblePos.value)
    if (panelVisible.value) placePanelNearBubble()
  }

  /** 组件卸载：移除可能残留的拖拽监听 */
  function cleanup() {
    window.removeEventListener('pointermove', onPointerMove)
    window.removeEventListener('pointerup', onPointerUp)
  }

  return {
    bubblePos,
    panelPos,
    bubbleStyle,
    panelStyle,
    onBubbleDown,
    onBubbleClick,
    onPanelDragDown,
    openPanel,
    closePanel,
    togglePanel,
    handleResize,
    clampBubble,
    cleanup
  }
}
