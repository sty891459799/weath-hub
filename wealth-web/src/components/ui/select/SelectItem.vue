<script setup>
import { SelectItem, SelectItemIndicator, SelectItemText } from 'reka-ui'
import { Check } from 'lucide-vue-next'

defineProps({
  value: { type: String, required: true },
  textValue: { type: String, required: true },
})
</script>

<template>
  <SelectItem :value="value" :text-value="textValue">
    <SelectItemText as-child>
      <span class="select-item-text"><slot /></span>
    </SelectItemText>
    <SelectItemIndicator data-selected-icon>
      <Check :size="16" aria-hidden="true" />
    </SelectItemIndicator>
  </SelectItem>
</template>

<style scoped>
.select-item-text { display: flex; align-items: center; gap: inherit; }
</style>
