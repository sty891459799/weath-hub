import axios from 'axios'

const tokenKey = 'wealth.accessToken'
let onSessionExpired
let expirationTimer
const expiredMessage = '登录已失效，请重新登录。'

export function setSessionExpiredHandler(handler) {
  onSessionExpired = handler
  scheduleExpiration(token.get())
}
export const token = {
  get: () => sessionStorage.getItem(tokenKey),
  set(value) {
    sessionStorage.setItem(tokenKey, value)
    scheduleExpiration(value)
  },
  clear() {
    window.clearTimeout(expirationTimer)
    sessionStorage.removeItem(tokenKey)
  },
}

function expireSession(value) {
  if (value !== token.get()) return
  token.clear()
  onSessionExpired?.(expiredMessage)
}

function scheduleExpiration(value) {
  window.clearTimeout(expirationTimer)
  if (!value) return
  try {
    const payload = value.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    const { exp } = JSON.parse(atob(payload))
    if (Number.isFinite(exp)) {
      expirationTimer = window.setTimeout(() => expireSession(value), Math.max(0, exp * 1000 - Date.now()))
    }
  } catch {
    // 解析失败时仍由服务端验证，并通过 401 处理失效。
  }
}

const http = axios.create({
  baseURL: '/api/v1',
  timeout: 10_000,
  // 保留原来的 credentials: omit，同源请求也不携带 Cookie。
  adapter: 'fetch',
  withCredentials: false,
  allowAbsoluteUrls: false,
})

http.interceptors.request.use(config => {
  const value = token.get()
  if (value && !config.skipAuth) config.headers.Authorization = `Bearer ${value}`
  return config
})

http.interceptors.response.use(
  response => response.data,
  error => {
    const { response, config } = error
    let message = '服务不可用，请检查后端和数据库连接。'
    if (response?.status === 401) {
      message = config.skipAuth ? '账号或密码错误，或账号不可用。' : expiredMessage
      const currentToken = token.get()
      const authorization = config.headers.get('Authorization')
      if (!config.skipAuth && (currentToken ? authorization === `Bearer ${currentToken}` : !authorization)) {
        expireSession(currentToken)
      }
    } else if (error.code === 'ETIMEDOUT' || error.code === 'ECONNABORTED') {
      message = '请求超时，请稍后重试。'
    } else if (!response) {
      message = '无法连接服务器，请检查网络或后端服务。'
    }
    error.message = response?.data?.message || message
    throw error
  },
)

export default http
