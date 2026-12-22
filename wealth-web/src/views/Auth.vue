<script setup>
import Showcase from '../components/Showcase.vue'
import Login from '../components/Login.vue'
import holyxieBrand from '../assets/holyxie-brand.png'
</script>

<template>
  <div class="auth-page"><Showcase />
  <main>
    <header><img class="auth-brand" :src="holyxieBrand" alt="HolyXie 资产管理平台" width="264" /></header>
    <Login />
  </main></div>
</template>

<style scoped>
.auth-brand { display: block; width: min(264px, 72vw); height: auto; border-radius: 10px; }
</style>

