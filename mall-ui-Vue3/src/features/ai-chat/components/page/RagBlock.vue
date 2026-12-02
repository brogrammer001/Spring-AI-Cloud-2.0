<template>
  <div v-if="data" class="mb-3" :class="{ 'is-dark': isDark }">
    <div class="rag-title flex items-center text-sm font-medium mb-1" :class="{ 'is-dark': isDark }">
      <i class="fas fa-book-open mr-1.5"></i> 知识库检索
    </div>
    <div class="rag-box flex items-center gap-2 px-2.5 py-2 rounded-md text-sm" :class="{ 'is-dark': isDark }">
      <i class="fas fa-book-bookmark flex-shrink-0"></i>
      <span class="font-semibold">检索状态</span>
      <span
        v-if="data.status === 'running'"
        class="rag-badge rag-badge-running inline-flex items-center gap-1 px-1.5 py-0.5 rounded text-xs"
        :class="{ 'is-dark': isDark }">
        <i class="fas fa-circle-notch fa-spin"></i> 检索中
      </span>
      <span
        v-else-if="data.status === 'done' && data.result === 'success'"
        class="rag-badge rag-badge-success inline-flex items-center gap-1 px-1.5 py-0.5 rounded text-xs"
        :class="{ 'is-dark': isDark }">
        <i class="fas fa-check"></i> 已检索到内容
      </span>
      <span
        v-else-if="data.status === 'done' && data.result === 'empty'"
        class="rag-badge rag-badge-empty inline-flex items-center gap-1 px-1.5 py-0.5 rounded text-xs"
        :class="{ 'is-dark': isDark }">
        <i class="fas fa-circle-info"></i> 未检索到内容
      </span>
      <span
        v-else
        class="rag-badge rag-badge-success inline-flex items-center gap-1 px-1.5 py-0.5 rounded text-xs"
        :class="{ 'is-dark': isDark }">
        <i class="fas fa-check"></i> 完成
      </span>
    </div>

    <!-- 引用来源：默认收起，点击汇总条展开（与工具调用区块一致） -->
    <div v-if="references.length" class="rag-refs" :class="{ 'is-dark': isDark }">
      <div
        class="rag-refs-summary"
        :class="{ 'is-dark': isDark }"
        title="点击查看/收起引用来源"
        @click="expanded = !expanded">
        <i class="fas fa-quote-right flex-shrink-0"></i>
        <span>引用来源</span>
        <span class="rag-refs-count" :class="{ 'is-dark': isDark }">{{ references.length }}</span>
        <i class="fas fa-chevron-down rag-refs-chevron" :class="{ 'is-expanded': expanded, 'is-dark': isDark }"></i>
      </div>
      <div v-show="expanded" class="rag-refs-list">
        <div
          v-for="(ref, refIdx) in references"
          :key="ref.chunkId || refIdx"
          class="rag-ref-item"
          :class="{ 'is-dark': isDark }"
          :title="ref.chunkId ? `分块ID：${ref.chunkId}` : ''">
          <span class="rag-ref-index" :class="{ 'is-dark': isDark }">{{ refIdx + 1 }}</span>
          <div class="rag-ref-body">
            <span class="rag-ref-name" :class="{ 'is-dark': isDark }">
              {{ ref.knowledgeName || '未知知识库' }}<template v-if="ref.documentName"> · {{ ref.documentName }}</template>
            </span>
            <span v-if="ref.content" class="rag-ref-snippet" :class="{ 'is-dark': isDark }">{{ ref.content }}</span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
/** RAG 知识库检索区块：展示检索状态与引用来源（知识库 / 文档 / 分块摘要） */
const props = defineProps({
  /** { status: 'running'|'done', result: 'success'|'empty', references: [{ knowledgeName, documentName, chunkId, content }] } */
  data: { type: Object, default: null },
  isDark: { type: Boolean, default: false }
})

const references = computed(() => (Array.isArray(props.data?.references) ? props.data.references : []))

/** 引用列表展开状态：默认收起，点击汇总条切换 */
const expanded = ref(false)
</script>

<style lang="scss" scoped src="@/features/ai-chat/styles/page/rag.scss"></style>
