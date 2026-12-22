<script setup>
import { SelectContent, SelectViewport } from 'reka-ui'
</script>

<template>
  <SelectContent position="popper" align="start" :side-offset="8" :collision-padding="12">
    <SelectViewport>
      <slot />
    </SelectViewport>
  </SelectContent>
</template>
