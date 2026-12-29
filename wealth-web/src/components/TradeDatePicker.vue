<script setup>
import { computed, ref } from 'vue'
import { parseDate, today } from '@internationalized/date'

defineProps({ id: String })
const model = defineModel({ type: String, required: true })
const open = ref(false)
const selected = computed(() => model.value ? parseDate(model.value) : undefined)

function select(date) {
  model.value = date?.toString() ?? ''
  open.value = false
}
</script>

<template>
  <UPopover v-model:open="open" :content="{ align: 'start' }" :ui="{ content: 'z-20' }">
    <UButton :id="id" type="button" color="neutral" variant="outline" block
      trailing-icon="i-lucide-calendar-days" class="justify-between">
      {{ model || '请选择成交日期' }}
    </UButton>
    <template #content>
      <div class="w-[var(--reka-popover-trigger-width)] min-w-64 p-3">
        <UCalendar :model-value="selected" @update:model-value="select" />
        <div class="mt-2 flex justify-between border-t border-default pt-2">
          <UButton type="button" variant="ghost" color="neutral" @click="select()">清除</UButton>
          <UButton type="button" variant="ghost" @click="select(today('Asia/Shanghai'))">今天</UButton>
        </div>
      </div>
    </template>
  </UPopover>
</template>
