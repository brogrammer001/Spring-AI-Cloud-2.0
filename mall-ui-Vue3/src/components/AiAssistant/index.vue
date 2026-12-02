<template>
  <div class="ai-assistant">
    <!-- 悬浮机器人：可自由拖动，点击展开/收起聊天面板 -->
    <button
      ref="bubbleRef"
      class="ai-bubble"
      :class="{ 'is-open': panelVisible }"
      :style="bubbleStyle"
      type="button"
      title="AI 智能客服"
      @pointerdown="onBubbleDown"
      @click="onBubbleClick"
    >
      <span class="ai-bubble__glow" />
      <svg class="ai-bubble__robot" viewBox="0 0 32 32" aria-hidden="true">
        <line x1="16" y1="7" x2="16" y2="10" stroke="#7c8794" stroke-width="1.4" />
        <circle cx="16" cy="5.4" r="2" fill="#34d399" />
        <rect x="5.5" y="10" width="21" height="15.5" rx="6" fill="#3a4048" stroke="#78838f" stroke-width="1.1" />
        <circle cx="11.6" cy="17.4" r="2.3" fill="#3ddc84" />
        <circle cx="20.4" cy="17.4" r="2.3" fill="#3ddc84" />
        <rect x="12.4" y="21.6" width="7.2" height="1.5" rx="0.75" fill="#9aa5b1" />
      </svg>
    </button>

    <!-- 聊天面板 -->
    <transition name="ai-panel">
      <section v-if="panelVisible" ref="panelRef" class="ai-panel" :style="panelStyle">
        <header class="ai-panel__header" @pointerdown="onPanelDragDown">
          <button class="ai-icon-btn" type="button" title="收起" @pointerdown.stop @click="closePanel">
            <el-icon><Close /></el-icon>
          </button>
          <div class="ai-panel__title">
            <svg class="ai-panel__logo" viewBox="0 0 32 32" aria-hidden="true">
              <rect x="5.5" y="10" width="21" height="15.5" rx="6" fill="#3a4048" stroke="#78838f" stroke-width="1.1" />
              <circle cx="11.6" cy="17.4" r="2.3" fill="#3ddc84" />
              <circle cx="20.4" cy="17.4" r="2.3" fill="#3ddc84" />
            </svg>
            <span :title="currentConversationTitle">{{ currentConversationTitle }}</span>
          </div>
          <button class="ai-icon-btn" type="button" title="最近对话" @pointerdown.stop @click="toggleHistory">
            <el-icon><ChatDotSquare /></el-icon>
          </button>
          <button class="ai-icon-btn" type="button" title="新增会话" @pointerdown.stop @click="newChat">
            <el-icon><Plus /></el-icon>
          </button>
        </header>

        <!-- 最近对话抽屉 -->
        <transition name="ai-drawer">
          <div v-if="historyOpen" class="ai-conv-drawer">
            <div class="ai-conv-head">
              <span>最近对话</span>
              <span class="ai-conv-count">{{ conversations.length }}</span>
            </div>
            <div class="ai-conv-list">
              <div
                v-for="conv in conversations"
                :key="conv.id"
                class="ai-conv-item"
                :class="{ 'is-active': conv.id === activeId }"
                @click="switchConversation(conv.id)"
              >
                <el-icon class="ai-conv-icon"><ChatLineRound /></el-icon>
                <span class="ai-conv-title">{{ conv.title }}</span>
                <button class="ai-conv-del" type="button" title="删除会话" @click.stop="deleteConversation(conv.id)">
                  <el-icon><Delete /></el-icon>
                </button>
              </div>
              <div v-if="!conversations.length" class="ai-conv-empty">暂无对话记录</div>
            </div>
          </div>
        </transition>

        <div ref="listRef" class="ai-panel__body" @scroll="handleScroll">
          <div v-if="!messages.length" class="ai-welcome">
            <svg class="ai-welcome__robot" viewBox="0 0 32 32" aria-hidden="true">
              <line x1="16" y1="7" x2="16" y2="10" stroke="#7c8794" stroke-width="1.4" />
              <circle cx="16" cy="5.4" r="2" fill="#34d399" />
              <rect x="5.5" y="10" width="21" height="15.5" rx="6" fill="#3a4048" stroke="#78838f" stroke-width="1.1" />
              <circle cx="11.6" cy="17.4" r="2.3" fill="#3ddc84" />
              <circle cx="20.4" cy="17.4" r="2.3" fill="#3ddc84" />
              <rect x="12.4" y="21.6" width="7.2" height="1.5" rx="0.75" fill="#9aa5b1" />
            </svg>
            <h3 class="ai-welcome__title">你好，我是 AI 智能客服</h3>
            <p class="ai-welcome__sub">订单、物流、退换货、优惠活动，随时问我就好</p>
            <div class="ai-welcome__chips">
              <button v-for="item in quickQuestions" :key="item" type="button" @click="send(item)">
                {{ item }}
              </button>
              <button v-if="mockMode" type="button" class="is-demo" @click="loadStructuredDemo">能力演示</button>
            </div>
          </div>

          <div v-for="(msg, index) in messages" :key="index" class="ai-msg" :class="`is-${msg.role}`">
            <div v-if="msg.role === 'assistant'" class="ai-msg__avatar">
              <svg viewBox="0 0 32 32" aria-hidden="true">
                <rect x="5.5" y="10" width="21" height="15.5" rx="6" fill="#3a4048" stroke="#78838f" stroke-width="1.1" />
                <circle cx="11.6" cy="17.4" r="2.3" fill="#3ddc84" />
                <circle cx="20.4" cy="17.4" r="2.3" fill="#3ddc84" />
              </svg>
            </div>
            <div class="ai-msg__main">
              <div v-if="msg.role === 'user'" class="ai-msg__user markdown-body" v-html="renderUserMessage(msg)"></div>
              <!-- 发送失败：保留用户提问并提供重试（后端按轮次ID幂等，不会产生重复历史） -->
              <div v-if="msg.role === 'user' && msg.status === 'FAILED'" class="ai-msg__failed">
                <span>{{ msg.errorMsg || '发送失败' }}</span>
                <button type="button" :disabled="isSending" @click="retryMessage(index)">重试</button>
              </div>

              <template v-else>
                <!-- 知识库检索 -->
                <div v-if="msg.ragRetrieve" class="ai-block">
                  <div class="ai-block__title">
                    <el-icon><Document /></el-icon>
                    <span>知识库检索</span>
                    <span
                      class="ai-chip"
                      :class="msg.ragRetrieve.status === 'running' ? 'is-running' : msg.ragRetrieve.result === 'empty' ? 'is-empty' : 'is-success'"
                    >
                      <el-icon v-if="msg.ragRetrieve.status === 'running'" class="is-spin"><Loading /></el-icon>
                      <el-icon v-else-if="msg.ragRetrieve.result === 'empty'"><InfoFilled /></el-icon>
                      <el-icon v-else><Check /></el-icon>
                      {{ msg.ragRetrieve.status === 'running' ? '检索中' : msg.ragRetrieve.result === 'empty' ? '未检索到内容' : '已检索到内容' }}
                    </span>
                  </div>
                  <!-- 引用来源：默认收起，点击汇总条展开（与工具调用一致） -->
                  <div v-if="msg.ragRetrieve.references && msg.ragRetrieve.references.length" class="ai-rag-refs">
                    <div
                      class="ai-rag-refs__summary"
                      title="点击查看/收起引用来源"
                      @click="msg.ragRefsExpanded = !msg.ragRefsExpanded"
                    >
                      <el-icon><Document /></el-icon>
                      <span>引用来源</span>
                      <span class="ai-rag-refs__count">{{ msg.ragRetrieve.references.length }}</span>
                      <el-icon class="ai-rag-refs__chevron" :class="{ 'is-expanded': msg.ragRefsExpanded }"><CaretDown /></el-icon>
                    </div>
                    <div v-show="msg.ragRefsExpanded" class="ai-rag-refs__list">
                      <div
                        v-for="(ref, refIdx) in msg.ragRetrieve.references"
                        :key="ref.chunkId || refIdx"
                        class="ai-rag-ref"
                        :title="ref.chunkId ? `分块ID：${ref.chunkId}` : ''"
                      >
                        <span class="ai-rag-ref__index">{{ refIdx + 1 }}</span>
                        <div class="ai-rag-ref__body">
                          <span class="ai-rag-ref__name">
                            {{ ref.knowledgeName || '未知知识库' }}<template v-if="ref.documentName"> · {{ ref.documentName }}</template>
                          </span>
                          <span v-if="ref.content" class="ai-rag-ref__snippet">{{ ref.content }}</span>
                        </div>
                      </div>
                    </div>
                  </div>
                </div>

                <!-- 工具调用 -->
                <div v-if="msg.toolCalls && msg.toolCalls.length" class="ai-block">
                  <div class="ai-block__title">
                    <el-icon><MagicStick /></el-icon>
                    <span>工具调用</span>
                  </div>
                  <div class="ai-tool-summary" @click="toggleToolDetail(msg)">
                    <span>已调用工具</span>
                    <span class="ai-tool-count">{{ msg.toolCalls.length }}</span>
                    <span v-if="msg.toolCalls.some(t => t.status === 'running')" class="ai-chip is-running">
                      <el-icon class="is-spin"><Loading /></el-icon>调用中
                    </span>
                    <span v-else class="ai-chip is-success">
                      <el-icon><Check /></el-icon>完成
                    </span>
                    <el-icon class="ai-tool-chevron" :class="{ 'is-expanded': msg.toolDetailVisible }"><CaretDown /></el-icon>
                  </div>
                  <div v-show="msg.toolDetailVisible" class="ai-tool-list">
                    <div v-for="(tc, tcIdx) in msg.toolCalls" :key="tcIdx" class="ai-tool-item">
                      <el-icon class="ai-tool-item__icon"><Connection /></el-icon>
                      <div class="ai-tool-item__main">
                        <div class="ai-tool-item__head">
                          <span class="ai-tool-name">{{ tc.toolName }}</span>
                          <span v-if="tc.status === 'running'" class="ai-chip is-running">
                            <el-icon class="is-spin"><Loading /></el-icon>调用中
                          </span>
                          <span v-else class="ai-chip is-success">
                            <el-icon><Check /></el-icon>完成
                          </span>
                        </div>
                        <div v-if="tc.description" class="ai-tool-desc">{{ tc.description }}</div>
                      </div>
                    </div>
                  </div>
                </div>

                <!-- 交互卡片：8003 确认 / 8002 表单补全 -->
                <div
                  v-if="msg.interaction"
                  class="ai-interaction"
                  :class="{ 'is-resolved': msg.interaction.resolved, 'is-cancelled': msg.interaction.cancelled }"
                >
                  <div class="ai-interaction__head">
                    <el-icon><Lock /></el-icon>
                    <span>{{ msg.interaction.title }}</span>
                    <span v-if="operationLabel(msg.interaction.operationType)" class="ai-interaction__op">
                      {{ operationLabel(msg.interaction.operationType) }}
                    </span>
                    <span v-if="msg.interaction.tool" class="ai-interaction__tool">{{ msg.interaction.tool }}</span>
                  </div>
                  <div v-if="msg.interaction.message" class="ai-interaction__message">{{ msg.interaction.message }}</div>

                  <template v-if="msg.interaction.type === 'confirm'">
                    <div v-if="msg.interaction.fields && msg.interaction.fields.length && !msg.interaction.resolved"
                         class="ai-interaction__form">
                      <div class="ai-field__label">修改参数后执行（可选）</div>
                      <div v-for="field in msg.interaction.fields" :key="field.name" class="ai-field">
                        <label class="ai-field__label">{{ field.label || field.name }}</label>
                        <input
                          class="ai-field__input"
                          :type="field.inputType === 'number' ? 'number' : 'text'"
                          :disabled="msg.interaction.resolved"
                          v-model="ensureFormData(index)[field.name]"
                        />
                      </div>
                    </div>
                    <div class="ai-interaction__actions">
                      <button
                        class="ai-action-btn is-primary"
                        :disabled="msg.interaction.resolved || isSending"
                        @click="handleConfirmAction(index, true)"
                      >{{ msg.interaction.confirmText || '同意' }}</button>
                      <button
                        class="ai-action-btn is-ghost"
                        :disabled="msg.interaction.resolved || isSending"
                        @click="handleConfirmAction(index, false)"
                      >{{ msg.interaction.cancelText || '取消' }}</button>
                    </div>
                  </template>

                  <template v-else-if="msg.interaction.type === 'form'">
                    <div class="ai-interaction__form">
                      <template v-if="msg.interaction.mode === 'disambiguate'">
                        <label
                          v-if="msg.interaction.allowSelectAll && msg.interaction.candidates.length > 1 && !msg.interaction.resolved"
                          class="ai-disambig__all"
                        >
                          <input type="checkbox" :checked="isAllSelected(index)" @change="toggleSelectAll(index)" />
                          <span>全选（共 {{ msg.interaction.total }} 条）</span>
                        </label>
                        <div class="ai-disambig__list">
                          <label v-for="c in msg.interaction.candidates" :key="c.id" class="ai-disambig__item">
                            <input
                              :type="msg.interaction.multiSelect ? 'checkbox' : 'radio'"
                              :name="'ai-disambig-' + index"
                              :value="c.id"
                              :disabled="msg.interaction.resolved"
                              :checked="isCandidateSelected(index, c.id)"
                              @change="toggleCandidate(index, c.id)"
                            />
                            <span class="ai-disambig__label">{{ c.label }}</span>
                            <span v-if="c.summary" class="ai-disambig__summary">{{ c.summary }}</span>
                          </label>
                        </div>
                        <div v-if="msg.interaction.refineFields.length" class="ai-disambig__refine">
                          <div class="ai-field__label">补充筛选条件（只填条件可重新查询）</div>
                          <input
                            v-for="f in msg.interaction.refineFields"
                            :key="f.name"
                            class="ai-field__input"
                            :placeholder="f.label"
                            :disabled="msg.interaction.resolved"
                            v-model="ensureFormData(index)[f.name]"
                          />
                        </div>
                      </template>
                      <template v-else>
                      <div v-for="field in msg.interaction.fields" :key="field.name" class="ai-field">
                        <label class="ai-field__label">
                          {{ field.label || field.name }}
                          <span v-if="field.required" class="ai-field__required">*</span>
                        </label>
                        <input
                          v-if="field.inputType === 'text' || (!field.inputType && !(field.options && field.options.length))"
                          type="text"
                          class="ai-field__input"
                          :placeholder="field.placeholder || ''"
                          :disabled="msg.interaction.resolved"
                          v-model="ensureFormData(index)[field.name]"
                        />
                        <input
                          v-else-if="field.inputType === 'number'"
                          type="number"
                          class="ai-field__input"
                          :placeholder="field.placeholder || ''"
                          :disabled="msg.interaction.resolved"
                          v-model.number="ensureFormData(index)[field.name]"
                        />
                        <textarea
                          v-else-if="field.inputType === 'textarea'"
                          class="ai-field__input ai-field__textarea"
                          :placeholder="field.placeholder || ''"
                          :disabled="msg.interaction.resolved"
                          v-model="ensureFormData(index)[field.name]"
                        />
                        <select
                          v-else-if="field.inputType === 'select' || (!field.inputType && field.options && field.options.length)"
                          class="ai-field__input"
                          :disabled="msg.interaction.resolved"
                          v-model="ensureFormData(index)[field.name]"
                        >
                          <option value="" disabled>{{ field.placeholder || ('请选择' + (field.label || field.name)) }}</option>
                          <option v-for="option in field.options || []" :key="option.value" :value="option.value">
                            {{ option.label }}
                          </option>
                        </select>
                        <div v-else-if="field.inputType === 'radio'" class="ai-field__radios">
                          <label v-for="option in field.options || []" :key="option.value" class="ai-field__radio">
                            <input
                              type="radio"
                              :name="'ai-interaction-radio-' + index + '-' + field.name"
                              :value="option.value"
                              :disabled="msg.interaction.resolved"
                              v-model="ensureFormData(index)[field.name]"
                            />
                            <span>{{ option.label }}</span>
                          </label>
                        </div>
                        <span v-if="field.message" class="ai-field__hint">{{ field.message }}</span>
                      </div>
                      </template>
                      <div class="ai-interaction__actions">
                        <button
                          class="ai-action-btn is-primary"
                          :disabled="msg.interaction.resolved || isSending"
                          @click="handleFormSubmit(index)"
                        >{{ msg.interaction.submitText || '提交' }}</button>
                        <button
                          class="ai-action-btn is-ghost"
                          :disabled="msg.interaction.resolved || isSending"
                          @click="handleFormCancel(index)"
                        >取消</button>
                      </div>
                    </div>
                  </template>

                  <div v-if="msg.interaction.resolved" class="ai-interaction__resolved">
                    <el-icon>
                      <CircleClose v-if="msg.interaction.cancelled" />
                      <CircleCheck v-else />
                    </el-icon>
                    {{ msg.interaction.cancelled ? '已取消' : '已处理' }}
                  </div>
                </div>

                <!-- 业务结果条 -->
                <div v-if="msg.result" class="ai-result" :class="`is-${msg.result.kind}`">
                  <el-icon>
                    <CircleCheck v-if="msg.result.kind === 'success'" />
                    <CircleClose v-else-if="msg.result.kind === 'error'" />
                    <Link v-else />
                  </el-icon>
                  <span class="ai-result__text">{{ msg.result.msg }}</span>
                  <button
                    v-if="msg.result.kind === 'nav'"
                    class="ai-action-btn is-primary ai-result__btn"
                    @click="openRouteDialog(msg.result.routeUrl)"
                  >打开页面</button>
                </div>

                <div class="ai-msg__text markdown-body" v-html="renderMessage(msg)" />

                <!-- 9999 查询结果表格 -->
                <div
                  v-if="msg.dataTable && msg.dataTable.length"
                  class="ai-msg__text markdown-body"
                  v-html="renderDataTable(msg.dataTable)"
                />

                <!-- 9999 查询结果分页 -->
                <div v-if="msg.dataTable && msg.dataTable.length" class="ai-pager">
                  <span class="ai-pager__info">
                    第 {{ dataCurrentPage(msg) }} 页 · 已显示第 {{ dataShownRange(msg) }} 条<template v-if="msg.dataRowCount != null"> / 共 {{ msg.dataRowCount }} 条</template>
                  </span>
                  <span v-if="msg.moreLoading" class="ai-pager__loading">
                    <el-icon class="is-spin"><Loading /></el-icon>正在加载…
                  </span>
                  <button class="ai-pager__btn" :disabled="isSending || msg.moreLoading || !canPrevPage(msg)" @click="requestPrevPage(index)">
                    上一页
                  </button>
                  <button class="ai-pager__btn is-primary" :disabled="isSending || msg.moreLoading || !hasMoreRows(msg)" @click="requestMoreRows(index, false)">
                    下一页
                  </button>
                  <div class="ai-pager__custom">
                    <span>第</span>
                    <input type="number" min="1" class="ai-pager__input" v-model.number="msg.rangeStart" />
                    <span>–</span>
                    <input type="number" min="1" class="ai-pager__input" v-model.number="msg.rangeEnd" />
                    <span>条</span>
                    <button class="ai-pager__btn" :disabled="isSending || msg.moreLoading" @click="requestMoreRows(index, true)">查询</button>
                  </div>
                  <span class="ai-pager__hint">单次最多 10 条</span>
                </div>

                <div v-if="msg.isLoading" class="ai-msg__typing">
                  <span /><span /><span />
                  <em v-if="msg.content">正在输入…</em>
                </div>
                <div v-if="msg.errorMsg" class="ai-msg__error">{{ msg.errorMsg }}</div>
              </template>
            </div>
          </div>
        </div>

        <footer class="ai-panel__footer">
          <div v-if="attachment" class="ai-attachment">
            <span class="ai-attachment__name">{{ attachment.name }}</span>
            <button type="button" class="ai-attachment__remove" title="移除附件" @click="attachment = null">
              <el-icon><Close /></el-icon>
            </button>
          </div>
          <div class="ai-composer" :class="{ 'is-recording': recording }">
            <button class="ai-composer__plus" type="button" title="添加附件" @click="pickFile">
              <el-icon><Plus /></el-icon>
            </button>
            <input ref="fileRef" type="file" class="ai-file-input" @change="onFileChange" />
            <textarea
              ref="inputRef"
              v-model="draft"
              class="ai-composer__input"
              rows="1"
              placeholder="做什么事，直接跟我说"
              @keydown.enter.exact.prevent="send()"
              @input="autoGrow"
            />
            <button
              class="ai-composer__mic"
              :class="{ 'is-active': recording }"
              type="button"
              title="语音输入"
              @click="toggleVoice"
            >
              <el-icon><Microphone /></el-icon>
            </button>
            <button v-if="isSending" class="ai-composer__send is-stop" type="button" title="停止生成" @click="stopSending">
              <span class="ai-stop-square" />
            </button>
            <button
              v-else
              class="ai-composer__send"
              type="button"
              :disabled="!draft.trim()"
              title="发送"
              @click="send()"
            >
              <el-icon><Top /></el-icon>
            </button>
          </div>
          <p class="ai-panel__tip">Enter 发送 · Shift + Enter 换行 · 可拖动标题栏移动面板</p>
        </footer>
      </section>
    </transition>

    <!-- 菜单导航弹窗：直接懒加载目标页面组件 -->
    <el-dialog
      v-model="routeDialogVisible"
      :title="routeDialogTitle"
      width="90%"
      top="5vh"
      append-to-body
      destroy-on-close
    >
      <div class="ai-route-body">
        <component :is="routeDialogComponent" v-if="routeDialogComponent" />
      </div>
    </el-dialog>
  </div>
</template>

<script setup name="AiAssistant">
import { defineAsyncComponent, nextTick, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import { ElMessage } from 'element-plus'
import router from '@/router'
import { QUICK_QUESTIONS, STORAGE_BUBBLE, operationLabel } from '@/features/ai-chat/constants'
import { useChatSender } from '@/features/ai-chat/composables/useChatSender'
import { useFloatingPanel } from './useFloatingPanel'

const quickQuestions = QUICK_QUESTIONS

// 面板与输入区状态
const panelVisible = ref(false)
const draft = ref('')
const attachment = ref(null)
const recording = ref(false)
const historyOpen = ref(false)

const bubbleRef = ref(null)
const panelRef = ref(null)
const listRef = ref(null)
const inputRef = ref(null)
const fileRef = ref(null)

// 悬浮球定位/拖拽
const {
  bubblePos,
  bubbleStyle,
  panelStyle,
  onBubbleDown,
  onBubbleClick,
  onPanelDragDown,
  closePanel,
  handleResize: resizePanel,
  clampBubble,
  cleanup
} = useFloatingPanel({ bubbleRef, panelRef, panelVisible, storageKey: STORAGE_BUBBLE })

// 菜单导航弹窗
const routeDialogVisible = ref(false)
const routeDialogComponent = shallowRef(null)
const routeDialogTitle = ref('')

// 在面板内按路径懒加载 views 下的页面组件
const viewModules = import.meta.glob('../../views/**/*.vue')
const viewLookup = {}
Object.keys(viewModules).forEach((key) => {
  const normalized = key.replace('../../views/', '').replace(/\.vue$/, '')
  viewLookup[normalized] = viewModules[key]
})

/** 打开路由弹窗：懒加载目标页面组件 */
function openRouteDialog(componentPath) {
  if (!componentPath || typeof componentPath !== 'string') return
  const normalizedPath = componentPath.replace(/^\//, '')
  const loader = viewLookup[normalizedPath] || viewLookup[`${normalizedPath}/index`]

  if (!loader) {
    const allRoutes = router.getRoutes()
    const possiblePath = '/' + normalizedPath.replace(/\/index$/, '')
    const targetRoute = allRoutes.find((r) => r.path === possiblePath)
    if (targetRoute) ElMessage.error('页面组件加载失败: ' + normalizedPath)
    else ElMessage.error('该页面可能不在当前账号的访问权限内')
    return
  }

  const allRoutes = router.getRoutes()
  const possiblePath = '/' + normalizedPath.replace(/\/index$/, '')
  const targetRoute = allRoutes.find((r) => r.path === possiblePath)
  routeDialogTitle.value = targetRoute?.meta?.title || 'AI 推荐页面'

  routeDialogComponent.value = null
  routeDialogComponent.value = defineAsyncComponent(loader)
  routeDialogVisible.value = true
}

/* ==================== 共享内核装配 ==================== */
const chat = useChatSender({
  variant: 'panel',
  container: listRef,
  input: draft,
  welcome: '',
  fallbackTitle: 'AI 智能客服',
  mockSendStyle: 'typing',
  persistDraft: false,
  openRouteDialog
})

const {
  messages,
  isLoading,
  conversations,
  activeId,
  mockMode,
  send: rawSend,
  stop,
  retryMessage,
  currentConversationTitle,
  initConversations,
  switchConversation: rawSwitchConversation,
  startNewConversation,
  deleteConversation,
  ensureFormData,
  handleConfirmAction,
  handleFormSubmit,
  handleFormCancel,
  isCandidateSelected,
  isAllSelected,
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
  renderUserMessage,
  renderDataTable,
  toggleToolDetail,
  destroyAllEcharts,
  handleEchartsResize,
  loadStructuredDemo
} = chat

// 生成中别名（模板统一叫 isSending）
const isSending = isLoading

/** 发送：把已选附件并入正文后交由共享内核发送 */
function send(override) {
  const text = (typeof override === 'string' ? override : draft.value).trim()
  if (!text && !attachment.value) return
  const content = attachment.value
    ? `${text}${text ? '\n\n' : ''}[附件] ${attachment.value.name}`
    : text
  draft.value = ''
  attachment.value = null
  if (inputRef.value) inputRef.value.style.height = 'auto'
  rawSend(content, null)
}

/** 停止生成 */
function stopSending() {
  stop()
}

// ---------------- 会话列表 ----------------
function toggleHistory() {
  historyOpen.value = !historyOpen.value
  if (historyOpen.value && !isSending.value) initConversations()
}

function switchConversation(id) {
  historyOpen.value = false
  rawSwitchConversation(id)
}

function newChat() {
  stop()
  attachment.value = null
  draft.value = ''
  historyOpen.value = false
  if (inputRef.value) inputRef.value.style.height = 'auto'
  startNewConversation()
  nextTick(() => inputRef.value?.focus())
}

// 面板展开/收起副作用
watch(panelVisible, (visible) => {
  if (visible) {
    if (!isSending.value) initConversations()
    chat.scrollToBottom()
  } else {
    historyOpen.value = false
    stopVoice()
  }
})

// ---------------- 附件与语音 ----------------
function pickFile() {
  fileRef.value?.click()
}

function onFileChange(event) {
  const file = event.target.files?.[0]
  if (file) attachment.value = { name: file.name }
  event.target.value = ''
}

let recognition = null

function toggleVoice() {
  if (recording.value) {
    stopVoice()
    return
  }
  const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition
  if (!SpeechRecognition) {
    ElMessage.info('当前浏览器不支持语音输入')
    return
  }
  recognition = new SpeechRecognition()
  recognition.lang = 'zh-CN'
  recognition.interimResults = true
  recognition.continuous = false
  recognition.onresult = (event) => {
    draft.value = Array.from(event.results).map((r) => r[0].transcript).join('')
    autoGrow()
  }
  recognition.onerror = () => stopVoice()
  recognition.onend = () => { recording.value = false }
  recording.value = true
  recognition.start()
}

function stopVoice() {
  if (recognition) {
    try { recognition.stop() } catch (_) { /* 已结束时忽略 */ }
    recognition = null
  }
  recording.value = false
}

function autoGrow() {
  const el = inputRef.value
  if (!el) return
  el.style.height = 'auto'
  el.style.height = `${Math.min(el.scrollHeight, 96)}px`
}

// ---------------- 生命周期 ----------------
function handleWindowResize() {
  resizePanel()
  handleEchartsResize()
}

function handleKeydown(event) {
  if (event.key === 'Escape' && panelVisible.value) closePanel()
}

onMounted(() => {
  if (bubblePos.value) bubblePos.value = clampBubble(bubblePos.value)
  window.addEventListener('resize', handleWindowResize)
  window.addEventListener('keydown', handleKeydown)
})

onBeforeUnmount(() => {
  stop()
  stopVoice()
  destroyAllEcharts()
  cleanup()
  window.removeEventListener('resize', handleWindowResize)
  window.removeEventListener('keydown', handleKeydown)
})
</script>

<style lang="scss" scoped src="@/features/ai-chat/styles/panel/index.scss"></style>
