<template>
  <div class="app-container no-card" :style="{ height: `calc(100vh - ${64 + (settingsStore.tagsView ? 40 : 0)}px)` }">
    <div class="flex h-full overflow-hidden" style="position: relative;">
      <aside
        class="chat-aside flex flex-col transition-colors duration-300 w-64 m-0 py-2 px-0"
        :class="{ 'is-dark': settingsStore.isDark }">
        <div class="px-4 pb-2 flex-shrink-0">
          <button @click="startNewConversation"
            class="chat-btn chat-btn-primary w-full h-12 flex items-center justify-center px-4 rounded-lg font-medium text-sm">
            <i class="fas fa-plus mr-2"></i>
            <span>新对话</span>
          </button>
        </div>
        <div class="flex-1 overflow-y-auto px-2 custom-scrollbar">
          <div class="text-xs font-semibold px-3 mb-2"
            :class="settingsStore.isDark ? 'text-[#6b7280]' : 'text-[#6b7280]'">
            最近对话
          </div>
          <div v-if="conversations.length === 0" class="text-center py-4 text-sm"
            :class="settingsStore.isDark ? 'text-[#6b6880]' : 'text-[#9ca3af]'">
            暂无对话记录
          </div>
          <div v-for="conv in conversations" :key="conv.id" @click="switchConversation(conv.id)"
            :class="['conv-item group flex items-center px-3 py-2.5 rounded-lg cursor-pointer mb-1', { 'is-active': conv.id === activeId, 'is-dark': settingsStore.isDark }]">
            <i class="fas fa-message mr-3 text-sm opacity-60 conv-item-icon"></i>
            <div class="flex-1 truncate text-sm font-medium conv-item-title">
              {{ conv.title }}
            </div>
            <button @click.stop="deleteConversation(conv.id)"
                    :disabled="isLoading"
                    :title="isLoading ? '正在回答中，暂不能删除会话' : '删除会话'"
                    class="conv-item-delete p-1 rounded"
                    :class="{ 'conv-item-delete-disabled': isLoading }">
              <i class="fas fa-trash-alt text-xs"></i>
            </button>
          </div>
        </div>
        <div class="chat-aside-footer p-4 flex-shrink-0" :class="{ 'is-dark': settingsStore.isDark }">
          <div class="chat-aside-footer-text text-xs text-center">
            假维斯智能终端 v1.0
          </div>
        </div>
      </aside>
      <div class="flex-1 flex flex-col h-full overflow-hidden">
        <header class="chat-header flex-shrink-0" :class="{ 'is-dark': settingsStore.isDark }">
          <div class="chat-header-title" :class="{ 'is-dark': settingsStore.isDark }">
            {{ currentConversationTitle }}
          </div>
        </header>
        <main ref="chatContainer" class="chat-main flex-1 overflow-y-auto"
              :class="{ 'is-dark': settingsStore.isDark }" @click="handleRouteClick" @scroll="handleChatScroll">
          <div class="chat-content">
            <ChatMessageItem
              v-for="(message, index) in messages"
              :key="index"
              :message="message"
              :index="index"
              :is-dark="settingsStore.isDark"
              :loading="isLoading"
              :render-message="renderMessage"
              :user-name="userStore.nickName || userStore.name || '用户'"
              :user-avatar="userStore.avatar && userStore.avatar.trim() ? userStore.avatar : defAva"
              :form-data="message.interaction ? ensureFormData(index) : null"
              :page="dataCurrentPage(message)"
              :range="dataShownRange(message)"
              :can-prev="canPrevPage(message)"
              :can-more="hasMoreRows(message)"
              @retry="retryMessage(index)"
              @toggle-tool="toggleToolDetail(message)"
              @open-route="openRouteDialog"
              @pager-prev="requestPrevPage(index)"
              @pager-next="requestMoreRows(index, false)"
              @pager-more="requestMoreRows(index, true)"
              @confirm="(approved) => handleConfirmAction(index, approved)"
              @submit="handleFormSubmit(index)"
              @cancel="handleFormCancel(index)"
              @toggle-candidate="(id) => toggleCandidate(index, id)"
              @toggle-all="toggleSelectAll(index)"
            />
          </div>
        </main>
        <footer class="chat-footer flex-shrink-0" :class="{ 'is-dark': settingsStore.isDark }">
          <div class="chat-input-wrap" :class="{ 'is-dark': settingsStore.isDark }">
            <textarea v-model="userInput" @keydown.enter.exact.prevent="sendMessage"
              @keydown.ctrl.enter.exact.prevent="sendMessage" @keydown.esc.exact="stopResponse"
              placeholder="给假维斯发送消息…（Enter 发送 / Shift+Enter 换行）"
              class="chat-input"
              :class="{ 'is-dark': settingsStore.isDark }"
              rows="1" ref="textarea" @input="adjustTextareaHeight"></textarea>
            <button @click="isLoading ? stopResponse() : sendMessage()" :disabled="!userInput.trim() && !isLoading"
              :class="['chat-send-btn', isLoading ? 'chat-btn-warning' : 'chat-btn-primary']">
              <i :class="isLoading ? 'fas fa-stop' : 'fas fa-paper-plane'"></i>
            </button>
          </div>
        </footer>
      </div>
    </div>

    <!-- 路由弹窗：直接渲染目标页面组件，不离开当前聊天窗口 -->
    <el-dialog
      v-model="routeDialogVisible"
      :title="routeDialogTitle"
      width="90%"
      top="5vh"
      destroy-on-close
      class="route-dialog">
      <div style="height: 75vh; overflow: auto;">
        <component :is="routeDialogComponent" v-if="routeDialogComponent" />
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { defineAsyncComponent, nextTick, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import { ElMessage } from 'element-plus'
import '@/assets/styles/all.scss'
import '@/assets/styles/tailwind.scss'
import useSettingsStore from '@/store/modules/settings'
import useUserStore from '@/store/modules/user'
import router from '@/router'
import { WELCOME_MESSAGE_PAGE } from '@/features/ai-chat/constants'
import { useChatSender } from '@/features/ai-chat/composables/useChatSender'
import ChatMessageItem from '@/features/ai-chat/components/page/ChatMessageItem.vue'

const userStore = useUserStore()
const settingsStore = useSettingsStore()

const defAva = '/assets/images/profile.jpg'

// 输入框与滚动容器（交给共享内核统一接管发送/滚动）
const userInput = ref('')
const textarea = ref(null)
const chatContainer = ref(null)

// 路由弹窗：直接渲染目标页面组件，不离开当前聊天窗口
const routeDialogVisible = ref(false)
const routeDialogComponent = shallowRef(null)
const routeDialogTitle = ref('')
const viewModules = import.meta.glob('./**/*.vue')

/**
 * 打开路由弹窗：根据组件路径动态加载对应 Vue 组件，直接在弹窗内渲染
 */
const openRouteDialog = (componentPath) => {
  if (!componentPath || typeof componentPath !== 'string') return
  // 去掉前缀斜杠，统一为相对路径格式（如 system/user/index）
  const normalizedPath = componentPath.replace(/^\//, '')

  // 尝试多种路径格式匹配视图文件
  const candidates = [
    `./${normalizedPath}.vue`,
    `./${normalizedPath}/index.vue`,
    `./${normalizedPath.replace(/\/index$/, '')}.vue`
  ]

  let loader = null
  for (const key of candidates) {
    if (viewModules[key]) {
      loader = viewModules[key]
      break
    }
  }

  if (!loader) {
    // 回退：从路由表中查找标题，再报错
    const allRoutes = router.getRoutes()
    const possiblePath = '/' + normalizedPath.replace(/\/index$/, '')
    const targetRoute = allRoutes.find(r => r.path === possiblePath)
    if (targetRoute) {
      ElMessage.error('页面组件加载失败: ' + normalizedPath)
    } else {
      ElMessage.error('AI 找到了路径，但当前账号可能没有该页面的访问权限')
    }
    return
  }

  // 从路由表获取页面标题
  const allRoutes = router.getRoutes()
  const possiblePath = '/' + normalizedPath.replace(/\/index$/, '')
  const targetRoute = allRoutes.find(r => r.path === possiblePath)
  routeDialogTitle.value = targetRoute?.meta?.title || 'AI 推荐页面'

  // 动态加载组件并渲染
  routeDialogComponent.value = defineAsyncComponent(loader)
  routeDialogVisible.value = true
}

/* ==================== 共享内核装配 ==================== */
const chat = useChatSender({
  variant: 'page',
  container: chatContainer,
  input: userInput,
  welcome: WELCOME_MESSAGE_PAGE,
  fallbackTitle: '新对话',
  mockSendStyle: 'demo-result',
  persistDraft: true,
  openRouteDialog
})

const {
  messages,
  isLoading,
  conversations,
  activeId,
  mockMode,
  send,
  stop,
  retryMessage,
  currentConversationTitle,
  initConversations,
  switchConversation,
  startNewConversation,
  deleteConversation,
  ensureFormData,
  handleConfirmAction,
  handleFormSubmit,
  handleFormCancel,
  toggleCandidate,
  toggleSelectAll,
  dataShownRange,
  hasMoreRows,
  canPrevPage,
  dataCurrentPage,
  requestMoreRows,
  requestPrevPage,
  handleScroll,
  renderMessage,
  toggleToolDetail,
  destroyAllEcharts,
  handleEchartsResize,
  loadDemoScene
} = chat

// 模板事件别名：保持与输入区/滚动区原绑定一致
const sendMessage = () => send()
const stopResponse = () => stop()
const handleChatScroll = handleScroll

/** 路由链接点击委托：正文中的 .route-link 点击后打开弹窗 */
const handleRouteClick = (event) => {
  const target = event.target.closest('.route-link')
  if (target) {
    const url = target.getAttribute('data-url')
    if (url && typeof url === 'string' && url.trim()) {
      event.preventDefault()
      openRouteDialog(url.trim())
    }
  }
}

/** 输入框随内容自适应高度 */
const adjustTextareaHeight = () => {
  const el = textarea.value
  if (el) {
    el.style.height = 'auto'
    el.style.height = `${Math.min(el.scrollHeight, 200)}px`
  }
}

// 发送/清空后输入框高度回缩
watch(userInput, (value) => {
  if (!value) nextTick(adjustTextareaHeight)
})

onMounted(() => {
  initConversations()
  // 离线演示模式：直接载入覆盖全部响应格式的演示会话，便于查看渲染效果
  if (mockMode) {
    loadDemoScene()
  } else {
    startNewConversation()
  }
  window.addEventListener('resize', handleEchartsResize)
  nextTick(() => { if (textarea.value) textarea.value.focus() })
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleEchartsResize)
  destroyAllEcharts()
})
</script>

<style lang="scss" scoped src="@/features/ai-chat/styles/page/index.scss"></style>
<style src="@/features/ai-chat/styles/route-dialog.scss"></style>
