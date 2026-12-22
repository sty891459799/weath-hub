<script setup>
import { Toaster } from 'vue-sonner'
import 'vue-sonner/style.css'
import { useBeijingTheme } from './useBeijingTheme'

const { dark } = useBeijingTheme()
</script>

<template>
  <RouterView />
  <Toaster position="top-right" :theme="dark ? 'dark' : 'light'" rich-colors close-button />
</template>
