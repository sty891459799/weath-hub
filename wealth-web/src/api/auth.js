import http, { token } from './http'

export async function login(credentials) {
  const result = await http.post('/auth/login', credentials, { skipAuth: true })
  if (!result?.accessToken || !result.username) throw new Error('登录响应格式异常。')
  token.set(result.accessToken)
  return result.username
}

export async function restoreUser() {
  if (!token.get()) return ''
  const result = await http.get('/auth/me')
  if (!result?.username) throw new Error('用户信息格式异常。')
  return result.username
}

export async function logout() {
  try {
    await http.post('/auth/logout')
  } finally {
    token.clear()
  }
}
