<script setup>
import { useToast } from '@nuxt/ui/composables'
import * as auth from '../api/auth'
import { reactive, ref } from 'vue'

import router, { username as user, notice } from '../router'

const toast = useToast()
const registering = ref(false)
const showPassword = ref(false)
const credentials = reactive({ account: '', email: '', password: '' })
if (notice.value) toast.add({ title: notice.value, color: 'error' })
notice.value = ''
const busy = ref(false)

function switchMode() {
  registering.value = !registering.value
  credentials.password = ''
}

async function submit() {
  if (busy.value) return
  busy.value = true
  try {
    const error = !credentials.account.trim() ? (registering.value ? '请输入用户名' : '请输入账号')
      : registering.value && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(credentials.email.trim()) ? '请输入有效的电子邮件地址'
      : !credentials.password.trim() ? '请输入密码' : ''
    if (error) {
      toast.add({ title: error, color: 'error' })
      return
    }
    const username = credentials.account.trim()
    const password = credentials.password
    if (registering.value) {
      const notice = await auth.register({ username, email: credentials.email.trim(), password })
      switchMode()
      credentials.account = username
      credentials.email = ''
      toast.add({ title: notice, color: 'success' })
      return
    }
    user.value = await auth.login({ username, password })
    await router.replace('/home')
    credentials.password = ''
  } catch (error) { toast.add({ title: error.message, color: 'error' }) }
  finally { busy.value = false }
}

</script>

<template>
  <UButton class="switch" variant="ghost" :disabled="busy" @click="switchMode">
    {{ registering ? '返回登录' : '注册' }}
  </UButton>
  <UForm :key="registering" :state="credentials" class="login" novalidate @submit="submit">
    <h1>{{ registering ? '注册' : '登录' }}</h1>
    <UFormField :label="registering ? '用户名' : '账号'" name="account">
      <UInput v-model="credentials.account" autocomplete="username" size="xl" class="w-full" />
    </UFormField>
    <UFormField v-if="registering" label="电子邮件" name="email">
      <UInput v-model="credentials.email" type="email" autocomplete="email" size="xl" class="w-full" />
    </UFormField>
    <UFormField label="密码" name="password">
      <UInput v-model="credentials.password" :type="showPassword ? 'text' : 'password'"
        :autocomplete="registering ? 'new-password' : 'current-password'" size="xl" class="w-full">
        <template #trailing>
          <UButton type="button" :icon="showPassword ? 'i-lucide-eye-off' : 'i-lucide-eye'"
            color="neutral" variant="ghost" size="xs" :aria-label="showPassword ? '隐藏密码' : '显示密码'" @click="showPassword = !showPassword" />
        </template>
      </UInput>
    </UFormField>
    <UButton type="submit" :loading="busy" size="xl" block>{{ registering ? '创建账户' : '登录' }}</UButton>
  </UForm>
</template>

<style scoped>
.login { display: grid; gap: 22px; width: min(100%, 410px); }
h1 { margin: 0 0 10px; font-size: 36px; font-weight: 700; line-height: 1.25; }
.switch { position: absolute; right: 5%; top: 24px; }
</style>
