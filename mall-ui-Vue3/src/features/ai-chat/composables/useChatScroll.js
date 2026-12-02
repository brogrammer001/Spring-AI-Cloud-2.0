/**
 * 聊天区滚动控制：底部跟随 + 用户上翻不打断
 */
import { ref, onBeforeUnmount } from 'vue'
import { nextTick } from 'vue'

/**
 * @param {object} options
 * @param {Ref<HTMLElement>} options.container 滚动容器（chat-main / ai-panel__body）
 */
export function useChatScroll({ container }) {
  /** 用户是否停留在滚动底部（距底 < 80px 视为在底部） */
  const userAtBottom = ref(true)

  /** 滚动监听：流式输出时仅当用户在底部才自动跟随，用户上翻阅读时不打断 */
  const handleScroll = () => {
    const el = container.value
    if (!el) return
    userAtBottom.value = el.scrollHeight - el.scrollTop - el.clientHeight < 80
  }

  let scrollTimeout = null

  /** 滚动到底部；force=true 时同步标记在底部，保证后续流式内容持续跟随 */
  const scrollToBottom = (force = false) => {
    if (!force && !userAtBottom.value) return
    if (force) userAtBottom.value = true
    if (scrollTimeout) clearTimeout(scrollTimeout)
    scrollTimeout = setTimeout(() => {
      nextTick(() => {
        const el = container.value
        if (!el) return
        el.scrollTop = el.scrollHeight
      })
    }, 30)
  }

  onBeforeUnmount(() => {
    if (scrollTimeout) clearTimeout(scrollTimeout)
  })

  return { userAtBottom, handleScroll, scrollToBottom }
}
