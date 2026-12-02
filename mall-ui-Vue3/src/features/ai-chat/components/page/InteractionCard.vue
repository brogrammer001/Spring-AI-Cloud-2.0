<template>
  <div
    v-if="interaction"
    class="interaction-card mb-3"
    :class="{
      'interaction-card-resolved': interaction.resolved,
      'interaction-card-cancelled': interaction.cancelled,
      'is-dark': isDark
    }">
    <!-- 标题行 -->
    <div class="interaction-header flex items-center gap-2 mb-2">
      <i class="fas" :class="interaction.type === 'confirm' ? 'fa-shield-alt' : 'fa-edit'"></i>
      <span class="font-medium text-sm">{{ interaction.title }}</span>
      <span v-if="operationLabel(interaction.operationType)"
            class="interaction-op-tag text-xs px-1.5 py-0.5 rounded">
        {{ operationLabel(interaction.operationType) }}
      </span>
      <span v-if="interaction.tool"
            class="interaction-tool-tag ml-auto text-[10px] px-1.5 py-0.5 rounded font-mono opacity-70">
        {{ interaction.tool }}
      </span>
    </div>

    <!-- 提示正文（支持换行） -->
    <div v-if="interaction.message"
         class="interaction-message text-xs mb-2 whitespace-pre-wrap leading-relaxed"
         :class="{ 'is-dark': isDark }">
      {{ interaction.message }}
    </div>

    <!-- 类型 1：确认卡片（type=confirm） -->
    <template v-if="interaction.type === 'confirm'">
      <div v-if="interaction.fields && interaction.fields.length && !interaction.resolved"
           class="interaction-form space-y-2 pt-1">
        <div class="text-xs opacity-70">修改参数后执行（可选）</div>
        <div v-for="field in interaction.fields" :key="field.name" class="interaction-field">
          <label class="interaction-field-label block text-xs mb-1">{{ field.label || field.name }}</label>
          <input
            class="interaction-input w-full h-9 px-2.5 text-sm rounded-md border transition-colors"
            :class="{ 'is-dark': isDark }"
            :type="field.inputType === 'number' ? 'number' : 'text'"
            :disabled="interaction.resolved"
            v-model="formData[field.name]" />
        </div>
      </div>
      <div class="interaction-actions flex gap-2 pt-1"
           :class="{ 'interaction-actions-disabled': interaction.resolved }">
        <button
          class="interaction-btn interaction-btn-primary flex-1 h-9 rounded-md text-sm font-medium"
          :disabled="interaction.resolved || isLoading"
          @click="$emit('confirm', true)">
          <i class="fas fa-check mr-1.5"></i>
          {{ interaction.confirmText || '同意' }}
        </button>
        <button
          class="interaction-btn interaction-btn-ghost flex-1 h-9 rounded-md text-sm font-medium"
          :disabled="interaction.resolved || isLoading"
          @click="$emit('confirm', false)">
          <i class="fas fa-times mr-1.5"></i>
          {{ interaction.cancelText || '取消' }}
        </button>
      </div>
    </template>

    <!-- 类型 2：表单补全卡片（type=form） -->
    <template v-else-if="interaction.type === 'form'">
      <div class="interaction-form space-y-2 pt-1"
           :class="{ 'interaction-form-disabled': interaction.resolved }">
        <template v-if="interaction.mode === 'disambiguate'">
          <el-checkbox
            v-if="interaction.allowSelectAll && interaction.candidates.length > 1 && !interaction.resolved"
            :model-value="allSelected"
            :disabled="interaction.resolved"
            class="interaction-selectall"
            :class="{ 'is-dark': isDark }"
            @change="$emit('toggle-all')">
            全选（共 {{ interaction.total }} 条）
          </el-checkbox>
          <div class="flex flex-col gap-1.5">
            <template v-if="interaction.multiSelect">
              <el-checkbox
                v-for="c in interaction.candidates"
                :key="c.id"
                :model-value="isCandidateSelected(c.id)"
                :disabled="interaction.resolved"
                class="interaction-choice"
                :class="{ 'is-dark': isDark }"
                @change="$emit('toggle-candidate', c.id)">
                <span class="leading-5">{{ c.label }}</span>
                <span v-if="c.summary" class="interaction-choice__summary">{{ c.summary }}</span>
              </el-checkbox>
            </template>
            <el-radio-group
              v-else
              :model-value="singleSelectedId"
              class="interaction-radio-group"
              @change="(val) => $emit('toggle-candidate', val)">
              <el-radio
                v-for="c in interaction.candidates"
                :key="c.id"
                :value="c.id"
                :disabled="interaction.resolved"
                class="interaction-choice"
                :class="{ 'is-dark': isDark }">
                <span class="leading-5">{{ c.label }}</span>
                <span v-if="c.summary" class="interaction-choice__summary">{{ c.summary }}</span>
              </el-radio>
            </el-radio-group>
          </div>
          <div v-if="interaction.refineFields.length" class="flex flex-col gap-1">
            <span class="text-xs opacity-70">补充筛选条件（只填条件可重新查询）</span>
            <input
              v-for="f in interaction.refineFields"
              :key="f.name"
              class="interaction-input w-full h-9 px-2.5 text-sm rounded-md border transition-colors"
              :class="{ 'is-dark': isDark }"
              :placeholder="f.label"
              :disabled="interaction.resolved"
              v-model="formData[f.name]" />
          </div>
        </template>
        <template v-else>
          <div v-for="field in interaction.fields"
               :key="field.name"
               class="interaction-field">
            <label class="interaction-field-label block text-xs mb-1">
              {{ field.label || field.name }}
              <span v-if="field.required" class="interaction-field-required">*</span>
            </label>
            <input
              v-if="field.inputType === 'text' || !field.inputType"
              type="text"
              class="interaction-input w-full h-9 px-2.5 text-sm rounded-md border transition-colors"
              :class="{ 'is-dark': isDark }"
              :placeholder="field.placeholder || ''"
              :minlength="field.minLength"
              :maxlength="field.maxLength"
              :disabled="interaction.resolved"
              v-model="formData[field.name]" />
            <input
              v-else-if="field.inputType === 'number'"
              type="number"
              class="interaction-input w-full h-9 px-2.5 text-sm rounded-md border transition-colors"
              :class="{ 'is-dark': isDark }"
              :placeholder="field.placeholder || ''"
              :disabled="interaction.resolved"
              v-model.number="formData[field.name]" />
            <textarea
              v-else-if="field.inputType === 'textarea'"
              class="interaction-input interaction-textarea w-full px-2.5 py-1.5 text-sm rounded-md border transition-colors resize-y min-h-[64px]"
              :class="{ 'is-dark': isDark }"
              :placeholder="field.placeholder || ''"
              :minlength="field.minLength"
              :maxlength="field.maxLength"
              :disabled="interaction.resolved"
              v-model="formData[field.name]"></textarea>
            <!-- 下拉单选（field.inputType = select；未声明类型但带 options 时也按下拉渲染，radio 单独分支） -->
            <select
              v-else-if="field.inputType === 'select' || (!field.inputType && field.options && field.options.length > 0)"
              class="interaction-input interaction-select w-full h-9 px-2.5 text-sm rounded-md border transition-colors"
              :class="{ 'is-dark': isDark }"
              :disabled="interaction.resolved"
              v-model="formData[field.name]">
              <option value="" disabled>{{ field.placeholder || ('请选择' + (field.label || field.name)) }}</option>
              <option v-for="option in field.options || []"
                      :key="option.value"
                      :value="option.value">
                {{ option.label }}
              </option>
            </select>
            <el-radio-group
              v-else-if="field.inputType === 'radio'"
              v-model="formData[field.name]"
              class="interaction-radio flex flex-col gap-1.5">
              <el-radio
                v-for="option in field.options || []"
                :key="option.value"
                :value="option.value"
                :disabled="interaction.resolved"
                class="interaction-choice"
                :class="{ 'is-dark': isDark }">
                <span class="leading-5">{{ option.label }}</span>
              </el-radio>
            </el-radio-group>
            <span v-if="field.message"
                  class="interaction-field-message text-[11px] mt-0.5 block">
              {{ field.message }}
            </span>
          </div>
        </template>
        <div class="interaction-actions flex gap-2 pt-2">
          <button
            class="interaction-btn interaction-btn-primary flex-1 h-9 rounded-md text-sm font-medium"
            :disabled="interaction.resolved || isLoading"
            @click="$emit('submit')">
            <i class="fas fa-paper-plane mr-1.5"></i>
            {{ interaction.submitText || '提交' }}
          </button>
          <button
            class="interaction-btn interaction-btn-ghost flex-1 h-9 rounded-md text-sm font-medium"
            :disabled="interaction.resolved || isLoading"
            @click="$emit('cancel')">
            <i class="fas fa-times mr-1.5"></i>
            取消
          </button>
        </div>
      </div>
    </template>

    <!-- 已处理 / 已取消的状态提示 -->
    <div v-if="interaction.resolved"
         class="interaction-resolved-hint text-xs mt-2 pt-1.5"
         :class="{
           'is-cancelled': interaction.cancelled,
           'is-dark': isDark
         }">
      <i class="fas"
         :class="interaction.cancelled ? 'fa-ban' : 'fa-check-circle'"></i>
      {{ interaction.cancelled ? '已取消' : '已处理' }}
    </div>
  </div>
</template>

<script setup>
/**
 * 交互卡片（8003 确认 / 8002 表单补全 / 消歧）
 * 直接读写父级传入的 formData（同一 reactive 对象），v-model 双向生效。
 */
import { computed } from 'vue'
import { operationLabel } from '@/features/ai-chat/constants'

const props = defineProps({
  /** 交互对象 { type, title, message, fields, candidates, refineFields, ... } */
  interaction: { type: Object, required: true },
  /** 该消息对应的表单数据对象（含 __selected） */
  formData: { type: Object, required: true },
  /** 消息索引（用于单选/多选组的唯一 name） */
  index: { type: Number, required: true },
  isDark: { type: Boolean, default: false },
  isLoading: { type: Boolean, default: false }
})

defineEmits(['confirm', 'submit', 'cancel', 'toggle-candidate', 'toggle-all'])

const selected = computed(() => props.formData.__selected || [])

const isCandidateSelected = (id) => selected.value.some((v) => String(v) === String(id))

const allSelected = computed(() => {
  const candidates = (props.interaction && props.interaction.candidates) || []
  return candidates.length > 0 && selected.value.length >= candidates.length
})

// 单选消歧：当前选中项（el-radio-group 需要一个标量值）
const singleSelectedId = computed(() => (selected.value.length ? selected.value[0] : null))
</script>

<style lang="scss" scoped src="@/features/ai-chat/styles/page/interaction.scss"></style>
