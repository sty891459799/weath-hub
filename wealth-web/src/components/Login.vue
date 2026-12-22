<script setup>
import { toast } from 'vue-sonner'
import * as auth from '../api/auth'
import { computed, reactive, ref } from 'vue'
import { ElButton, ElForm, ElFormItem, ElInput } from 'element-plus'
import 'element-plus/es/components/form/style/css'
import 'element-plus/es/components/input/style/css'
import 'element-plus/es/components/button/style/css'

import router, { username as user, notice } from '../router'

const registering = ref(false)
const form = ref()
const credentials = reactive({ account: '', email: '', password: '' })
const rules = computed(() => ({
  account: [{ required: true, whitespace: true, message: registering.value ? '请输入用户名' : '请输入账号', trigger: 'blur' }],
  email: [
    { required: true, message: '请输入电子邮件', trigger: 'blur' },
    { type: 'email', message: '请输入有效的电子邮件地址', trigger: 'blur' },
  ],
  password: [{ required: true, whitespace: true, message: '请输入密码', trigger: 'blur' }],
}))
if (notice.value) toast.error(notice.value)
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
    if (!await form.value.validate().catch(fields => {
      toast.error(Object.values(fields ?? {}).flat()[0]?.message || '请检查表单内容。')
      return false
    })) return
    const username = credentials.account.trim()
    const password = credentials.password
    if (registering.value) {
      const notice = await auth.register({ username, email: credentials.email.trim(), password })
      switchMode()
      credentials.account = username
      credentials.email = ''
      toast.success(notice)
      return
    }
    user.value = await auth.login({ username, password })
    await router.replace('/home')
    credentials.password = ''
  } catch (error) { toast.error(error.message) }
  finally { busy.value = false }
}

</script>

<template>
  <ElButton class="switch" link :disabled="busy" @click="switchMode">
    {{ registering ? '返回登录' : '注册' }}
  </ElButton>
  <ElForm :key="registering" novalidate ref="form" class="login" :model="credentials" :rules="rules"
    label-position="top" hide-required-asterisk :show-message="false" size="large"
    @submit.prevent="submit">
    <h1>{{ registering ? '注册' : '登录' }}</h1>
    <ElFormItem :label="registering ? '用户名' : '账号'" prop="account">
      <ElInput v-model="credentials.account" autocomplete="username" />
    </ElFormItem>
    <ElFormItem v-if="registering" label="电子邮件" prop="email">
      <ElInput v-model.trim="credentials.email" type="email" autocomplete="email" />
    </ElFormItem>
    <ElFormItem label="密码" prop="password">
      <ElInput v-model="credentials.password" type="password" show-password :autocomplete="registering ? 'new-password' : 'current-password'" />
    </ElFormItem>
    <ElButton type="primary" native-type="submit" :loading="busy">{{ registering ? '创建账户' : '登录' }}</ElButton>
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
.login :deep(.el-form-item__content) { position: relative; }
.login :deep(.el-input__wrapper) { min-height: 52px; font-size: 16px; }
.login .el-button--primary { width: 100%; height: 52px; font-size: 18px; font-weight: 700; }
.switch.el-button { position: absolute; right: 5%; top: 24px; color: #008667; font-size: 16px; }
</style>

