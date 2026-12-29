<script setup>
import { watch } from 'vue'
import { zh_cn } from '@nuxt/ui/locale'
import { useBeijingTheme } from './useBeijingTheme'

const { dark } = useBeijingTheme()
watch(dark, value => document.documentElement.classList.toggle('dark', value), { immediate: true })
</script>

<template>
  <UApp :locale="zh_cn" :toaster="{ position: 'top-right', expand: false }">
    <RouterView />
  </UApp>
</template>
