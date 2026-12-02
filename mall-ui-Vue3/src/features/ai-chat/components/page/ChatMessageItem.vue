<template>
  <div class="message-row" :class="[message.role === 'user' ? 'message-row-user' : 'message-row-ai']">
    <!-- 用户消息：头像 + 昵称行，换行后输出右对齐气泡 -->
    <template v-if="message.role === 'user'">
      <div class="message-sender">
        <span class="sender-name" :class="{ 'is-dark': isDark }">{{ userName }}</span>
        <img class="chat-user-avatar" :src="userAvatar" />
      </div>
      <div class="user-bubble" :class="{ 'is-dark': isDark }">
        <div class="markdown-body" v-html="renderMessage(message)"></div>
      </div>
      <!-- 发送失败：保留用户提问并提供重试（后端按轮次ID幂等，不会产生重复历史） -->
      <div v-if="message.status === 'FAILED'" class="user-send-failed">
        <i class="fas fa-circle-exclamation"></i>
        <span>{{ message.errorMsg || '发送失败' }}</span>
        <button type="button" class="retry-send-btn" :disabled="loading" @click="$emit('retry')">重试</button>
      </div>
    </template>
    <!-- AI 消息：头像 + 名称行，换行后输出全宽正文，不再使用问答式气泡 -->
    <template v-else>
      <div class="message-sender">
        <div class="chat-robot-avatar" :class="{ 'is-dark': isDark }">
          <i class="fas fa-robot"></i>
        </div>
        <span class="sender-name" :class="{ 'is-dark': isDark }">假维斯</span>
      </div>
      <div class="ai-content" :class="{ 'is-dark': isDark }">
        <!-- RAG 知识库检索区块 -->
        <RagBlock v-if="message.ragRetrieve" :data="message.ragRetrieve" :is-dark="isDark" />

        <!-- 工具调用区块 -->
        <ToolCallBlock
          v-if="message.toolCalls && message.toolCalls.length > 0"
          :tool-calls="message.toolCalls"
          :visible="message.toolDetailVisible"
          :is-dark="isDark"
          @toggle="$emit('toggle-tool')" />

        <!-- 交互卡片：8003 确认 / 8002 表单补全 -->
        <InteractionCard
          v-if="message.interaction"
          :interaction="message.interaction"
          :form-data="formData"
          :index="index"
          :is-dark="isDark"
          :is-loading="loading"
          @confirm="(approved) => $emit('confirm', approved)"
          @submit="$emit('submit')"
          @cancel="$emit('cancel')"
          @toggle-candidate="(id) => $emit('toggle-candidate', id)"
          @toggle-all="$emit('toggle-all')" />

        <!-- 业务结果条（200 成功 / 500 失败 / 8001 菜单导航） -->
        <ResultBanner :result="message.result" :is-dark="isDark" @open-route="(url) => $emit('open-route', url)" />

        <div class="markdown-body" v-html="renderMessage(message)"></div>

        <!-- 查询结果分页：上一页 / 下一页 / 自定义区间 -->
        <DataPager
          v-if="message.dataTable && message.dataTable.length"
          :message="message"
          :is-dark="isDark"
          :disabled="loading"
          :page="page"
          :range="range"
          :total="message.dataRowCount != null ? message.dataRowCount : null"
          :can-prev="canPrev"
          :can-more="canMore"
          @prev="$emit('pager-prev')"
          @next="$emit('pager-next')"
          @more="$emit('pager-more')" />

        <div v-if="message.isLoading"
             class="typing-dots flex space-x-1 mt-2" :class="{ 'is-dark': isDark }">
          <div class="typing-dot animate-pulse"></div>
          <div class="typing-dot animate-pulse delay-100"></div>
          <div class="typing-dot animate-pulse delay-200"></div>
        </div>

        <div v-if="message.errorMsg" class="ai-error-text" :class="{ 'is-dark': isDark }">{{ message.errorMsg }}</div>
      </div>
    </template>
  </div>
</template>

<script setup>
/**
 * 页面端单条消息行：用户气泡 / AI 正文 + RAG、工具、交互卡片、结果条、数据表格与分页
 * 通过 props 注入渲染函数与分页状态，事件统一抛给父级（父级携带 index 处理）。
 */
import RagBlock from './RagBlock.vue'
import ToolCallBlock from './ToolCallBlock.vue'
import InteractionCard from './InteractionCard.vue'
import ResultBanner from './ResultBanner.vue'
import DataPager from './DataPager.vue'

defineProps({
  /** 消息对象 */
  message: { type: Object, required: true },
  /** 消息在列表中的索引 */
  index: { type: Number, required: true },
  isDark: { type: Boolean, default: false },
  /** 全局生成中状态（禁用重试/翻页/卡片操作） */
  loading: { type: Boolean, default: false },
  /** Markdown 渲染函数 (message) => html */
  renderMessage: { type: Function, required: true },
  userName: { type: String, default: '用户' },
  userAvatar: { type: String, default: '' },
  /** 该消息对应的交互卡片表单数据 */
  formData: { type: Object, default: null },
  /** 当前页码 */
  page: { type: Number, default: 1 },
  /** 已展示条数区间，如 11–20 */
  range: { type: String, default: '' },
  canPrev: { type: Boolean, default: false },
  canMore: { type: Boolean, default: false }
})

defineEmits([
  'retry',
  'toggle-tool',
  'open-route',
  'pager-prev',
  'pager-next',
  'pager-more',
  'confirm',
  'submit',
  'cancel',
  'toggle-candidate',
  'toggle-all'
])
</script>

<style lang="scss" scoped src="@/features/ai-chat/styles/page/message.scss"></style>
