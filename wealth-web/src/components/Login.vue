<script setup>
import * as auth from '../api/auth'
import { onMounted, reactive, ref } from 'vue'
import { ElButton, ElForm, ElFormItem, ElInput } from 'element-plus'
import 'element-plus/es/components/form/style/css'
import 'element-plus/es/components/input/style/css'
import 'element-plus/es/components/button/style/css'

const form = ref()
const credentials = reactive({ account: '', password: '' })
const rules = {
  account: [{ required: true, whitespace: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, whitespace: true, message: '请输入密码', trigger: 'blur' }],
}
const message = ref('')
const user = ref('')
const busy = ref(false)
const checking = ref(true)

onMounted(async () => {
  try {
    user.value = await auth.restoreUser()
  } catch (error) { message.value = error.message }
  finally { checking.value = false }
})

async function submit() {
  if (busy.value || !await form.value.validate().catch(() => false)) return
  busy.value = true
  message.value = ''
  try {
    user.value = await auth.login({
      username: credentials.account.trim(), password: credentials.password,
    })
    credentials.password = ''
  } catch (error) { message.value = error.message }
  finally { busy.value = false }
}

async function logout() {
  busy.value = true
  message.value = ''
  try { await auth.logout() }
  catch { message.value = '本地已退出，服务端撤销状态未确认。' }
  finally {
    user.value = ''
    credentials.account = ''
    busy.value = false
  }
}
</script>

<template>
  <p v-if="checking">正在检查登录状态…</p>
  <section v-else-if="user" class="login">
    <h1>你好，{{ user }}</h1>
    <ElButton type="primary" :loading="busy" @click="logout">退出登录</ElButton>
    <p role="status">{{ message }}</p>
  </section>
  <ElForm v-else ref="form" class="login" :model="credentials" :rules="rules"
    label-position="top" hide-required-asterisk size="large"
    @submit.prevent="submit" @input="message = ''">
    <h1>登录</h1>
    <ElFormItem label="账号" prop="account">
      <ElInput v-model="credentials.account" autocomplete="username" />
    </ElFormItem>
    <ElFormItem label="密码" prop="password">
      <ElInput v-model="credentials.password" type="password" show-password autocomplete="current-password" />
    </ElFormItem>
    <ElButton type="primary" native-type="submit" :loading="busy">登录</ElButton>
    <p role="status">{{ message }}</p>
  </ElForm>
</template>

<style scoped>
.login {
  width: min(100%, 410px);
  --el-color-primary: #16be91;
  --el-color-primary-light-3: #10a980;
  --el-color-primary-dark-2: #0e9471;
  --el-border-radius-base: 7px;
  --el-border-color: #cad2de;
  --el-color-danger: #c62b3b;
}
h1 { margin: 0 0 36px; font-size: 36px; line-height: 1.25; }
.login .el-form-item { margin-bottom: 30px; }
.login :deep(.el-form-item__label) { color: #526078; font-size: 15px; }
.login :deep(.el-form-item__error) { font-size: 13px; padding-top: 6px; }
.login :deep(.el-input__wrapper) { min-height: 52px; font-size: 16px; }
.login .el-button { width: 100%; height: 52px; font-size: 18px; font-weight: 700; }
p { margin: 14px 0 0; min-height: 22px; font-size: 14px; color: #526078; }
.login p[role="status"] { color: var(--el-color-danger); }
</style>
