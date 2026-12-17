import axios from 'axios'

const tokenKey = 'wealth.accessToken'
let onSessionExpired

export function setSessionExpiredHandler(handler) {
  onSessionExpired = handler
}
export const token = {
  get: () => sessionStorage.getItem(tokenKey),
  set: value => sessionStorage.setItem(tokenKey, value),
  clear: () => sessionStorage.removeItem(tokenKey),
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
      message = config.skipAuth ? '账号或密码错误，或账号不可用。' : '登录已失效，请重新登录。'
      const currentToken = token.get()
      if (currentToken && !config.skipAuth && config.headers.get('Authorization') === `Bearer ${currentToken}`) {
        token.clear()
        onSessionExpired?.(message)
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
