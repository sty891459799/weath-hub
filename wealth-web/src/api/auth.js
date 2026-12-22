import http, { token } from './http'

export async function register(details) {
  const result = await http.post('/auth/register', details, { skipAuth: true })
  if (result?.code !== 201) throw new Error(result?.message || '注册响应格式异常。')
  return result.message
}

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

export function logout() {
  const accessToken = token.get()
  token.clear()
  if (accessToken) {
    void http.post('/auth/logout', undefined, {
      headers: { Authorization: 'Bearer ' + accessToken },
    }).catch(() => {})
  }
}
