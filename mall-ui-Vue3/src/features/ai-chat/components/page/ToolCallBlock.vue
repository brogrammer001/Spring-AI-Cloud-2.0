<template>
  <div v-if="toolCalls && toolCalls.length > 0" class="mb-3" :class="{ 'is-dark': isDark }">
    <!-- 标题行：与"知识库检索"标题同款样式 -->
    <div class="tool-title flex items-center text-sm font-medium mb-1" :class="{ 'is-dark': isDark }">
      <i class="fas fa-wand-magic-sparkles mr-1.5"></i> 工具调用
    </div>
    <!-- 汇总条：调用次数 + 状态 + 展开图标 -->
    <div
      class="tool-summary flex items-center gap-2 px-2.5 py-2 rounded-md text-sm cursor-pointer select-none"
      :class="{ 'is-dark': isDark }"
      title="点击查看/收起工具调用详情"
      @click="$emit('toggle')">
      <i class="fas fa-wand-magic-sparkles tool-title flex-shrink-0" :class="{ 'is-dark': isDark }"></i>
      <span class="font-medium tool-summary-text" :class="{ 'is-dark': isDark }">已调用工具</span>
      <span
        class="tool-count-badge inline-flex items-center justify-center px-1.5 h-[20px] min-w-[22px] rounded-full text-xs font-bold"
        :class="{ 'is-dark': isDark }">{{ toolCalls.length }}</span>
      <span
        v-if="toolCalls.some(t => t.status === 'running')"
        class="tool-badge tool-badge-running inline-flex items-center gap-1 px-1.5 py-0.5 rounded text-xs"
        :class="{ 'is-dark': isDark }">
        <i class="fas fa-circle-notch fa-spin"></i> 调用中
      </span>
      <span
        v-else
        class="tool-badge tool-badge-done inline-flex items-center gap-1 px-1.5 py-0.5 rounded text-xs"
        :class="{ 'is-dark': isDark }">
        <i class="fas fa-check"></i> 完成
      </span>
      <span class="tool-toggle-icon ml-auto flex-shrink-0" :class="{ 'is-expanded': visible, 'is-dark': isDark }">
        <i class="fas fa-chevron-down"></i>
      </span>
    </div>
    <!-- 详情列表：工具名称逐条展示（点击汇总条展开/收起） -->
    <div v-show="visible" class="mt-1.5 space-y-1.5">
      <div
        v-for="(tc, tcIdx) in toolCalls"
        :key="tcIdx"
        class="tool-box flex items-start gap-2.5 px-2.5 py-2 rounded-md text-sm"
        :class="{ 'is-dark': isDark }">
        <span class="flex-shrink-0 mt-0.5">
          <i class="fas" :class="toolIcon(tc.toolName)"></i>
        </span>
        <div class="flex-1 min-w-0">
          <div class="flex items-center gap-1.5 flex-wrap">
            <span class="font-semibold">{{ tc.toolName }}</span>
            <span
              v-if="tc.status === 'running'"
              class="tool-badge tool-badge-running inline-flex items-center gap-1 px-1.5 py-0.5 rounded text-xs"
              :class="{ 'is-dark': isDark }">
              <i class="fas fa-circle-notch fa-spin"></i> 调用中
            </span>
            <span
              v-else-if="tc.status === 'done'"
              class="tool-badge tool-badge-done inline-flex items-center gap-1 px-1.5 py-0.5 rounded text-xs"
              :class="{ 'is-dark': isDark }">
              <i class="fas fa-check"></i> 完成
            </span>
          </div>
          <div class="tool-desc mt-0.5 truncate" :class="{ 'is-dark': isDark }" :title="tc.description">
            {{ tc.description }}
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
/** 工具调用区块：默认仅展示调用次数，点击汇总条展开/收起详情 */
defineProps({
  toolCalls: { type: Array, default: () => [] },
  visible: { type: Boolean, default: false },
  isDark: { type: Boolean, default: false }
})

defineEmits(['toggle'])

/** 按工具名推断图标 */
function toolIcon(name) {
  const n = String(name || '').toLowerCase()
  if (n.includes('search') || name.includes('查询') || name.includes('搜索')) return 'fa-magnifying-glass'
  if (n.includes('menu') || name.includes('菜单')) return 'fa-bars'
  if (n.includes('sql') || n.includes('query') || name.includes('数据')) return 'fa-database'
  return 'fa-plug'
}
</script>

<style lang="scss" scoped src="@/features/ai-chat/styles/page/tool.scss"></style>
