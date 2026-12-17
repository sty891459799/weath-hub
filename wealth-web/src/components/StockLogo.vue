<script setup>
import { computed, ref } from 'vue'
import { ElIcon } from 'element-plus'
import { OfficeBuilding } from '@element-plus/icons-vue'

const props = defineProps({ symbol: { type: String, required: true } })
const token = import.meta.env.VITE_LOGO_DEV_TOKEN?.trim()
const failed = ref('')
const url = computed(() => {
  if (!token?.startsWith('pk_')) return ''
  const ticker = encodeURIComponent(props.symbol.toUpperCase())
  return 'https://img.logo.dev/ticker/' + ticker + '?token=' + encodeURIComponent(token) + '&fallback=404'
})
</script>

<template>
  <span class="ticker-logo" aria-hidden="true">
    <img v-if="url && failed !== url" :key="url" :src="url" alt="" loading="lazy"
      @error="failed = $event.target.src" />
    <ElIcon v-else><OfficeBuilding /></ElIcon>
  </span>
</template>

<style scoped>
.ticker-logo { width: var(--logo-size, 46px); aspect-ratio: 1; flex: none; display: grid; place-items: center; border-radius: 50%; overflow: hidden; background: var(--panel); color: #287dfa; font-size: 21px; }
img { width: 100%; height: 100%; object-fit: contain; padding: 12%; background: white; }
</style>
