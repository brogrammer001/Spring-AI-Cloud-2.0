<template>
  <div v-if="hasRows" class="data-pager mt-2" :class="{ 'is-dark': isDark }">
    <span class="data-pager-info">
      第 {{ page }} 页 · 已显示第 {{ range }} 条<template v-if="total != null"> / 共 {{ total }} 条</template>
    </span>
    <span v-if="message.moreLoading" class="data-pager-loading">
      <i class="fas fa-spinner fa-spin mr-1"></i>正在加载…
    </span>
    <button class="data-pager-btn" :disabled="locked || !canPrev" @click="$emit('prev')">
      <i class="fas fa-chevron-left mr-1"></i>上一页
    </button>
    <button class="data-pager-btn data-pager-btn-primary" :disabled="locked || !canMore" @click="$emit('next')">
      下一页<i class="fas fa-chevron-right ml-1"></i>
    </button>
    <div class="data-pager-custom">
      <span>第</span>
      <input type="number" min="1" class="data-pager-input" v-model.number="message.rangeStart" :disabled="locked" />
      <span>–</span>
      <input type="number" min="1" class="data-pager-input" v-model.number="message.rangeEnd" :disabled="locked" />
      <span>条</span>
      <button class="data-pager-btn" :disabled="locked" @click="$emit('more')">查询</button>
    </div>
    <span class="data-pager-hint">单次最多 10 条</span>
  </div>
</template>

<script setup>
/**
 * 9999 查询结果分页：上一页 / 下一页 / 自定义区间（单次最多 10 条）
 * 直接读写 message 上的 rangeStart / rangeEnd（与父级共享同一消息对象）。
 */
import { computed } from 'vue'

const props = defineProps({
  /** 消息对象（读取 dataTable / rangeStart / rangeEnd / moreLoading） */
  message: { type: Object, required: true },
  isDark: { type: Boolean, default: false },
  /** 全局忙态（生成中禁止翻页） */
  disabled: { type: Boolean, default: false },
  page: { type: Number, default: 1 },
  range: { type: String, default: '' },
  total: { type: Number, default: null },
  canPrev: { type: Boolean, default: false },
  canMore: { type: Boolean, default: false }
})

defineEmits(['prev', 'next', 'more'])

const hasRows = computed(() => !!(props.message && props.message.dataTable && props.message.dataTable.length))
const locked = computed(() => props.disabled || !!(props.message && props.message.moreLoading))
</script>

<style lang="scss" scoped src="@/features/ai-chat/styles/page/pager.scss"></style>
