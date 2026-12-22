<script setup>
import { SelectIcon, SelectTrigger } from 'reka-ui'
import { ChevronDown } from 'lucide-vue-next'
</script>

<template>
  <SelectTrigger>
    <slot />
    <SelectIcon as-child>
      <ChevronDown :size="16" aria-hidden="true" />
    </SelectIcon>
  </SelectTrigger>
</template>
