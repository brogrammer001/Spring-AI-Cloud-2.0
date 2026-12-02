<template>
  <div
    v-if="result"
    class="result-banner mb-3"
    :class="{
      'result-banner-error': result.kind === 'error',
      'is-dark': isDark
    }"
  >
    <i class="fas result-banner-icon" :class="iconClass"></i>
    <span class="result-banner-text">{{ result.msg }}</span>
    <button
      v-if="result.kind === 'nav'"
      class="result-banner-action px-3 rounded-md text-xs font-medium"
      @click="$emit('open-route', result.routeUrl)"
    >
      <i class="fas fa-external-link-alt mr-1"></i>
      打开页面
    </button>
  </div>
</template>

<script setup>
/**
 * 业务结果条（200 成功 / 500 失败 / 8001 菜单导航）
 * 中性描边、纯黑文字，靠图标区分语义；8001 额外提供"打开页面"入口。
 */
import { computed } from 'vue'

const props = defineProps({
  /** 结果对象 { kind: 'success'|'error'|'nav', code, msg, routeUrl? } */
  result: { type: Object, default: null },
  isDark: { type: Boolean, default: false }
})

defineEmits(['open-route'])

const iconClass = computed(() => {
  const kind = props.result && props.result.kind
  if (kind === 'success') return 'fa-check-circle'
  if (kind === 'error') return 'fa-circle-exclamation'
  return 'fa-arrow-up-right-from-square'
})
</script>

<style lang="scss" scoped src="@/features/ai-chat/styles/page/result.scss"></style>
