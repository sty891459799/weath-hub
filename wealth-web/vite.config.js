import { fileURLToPath, URL } from 'node:url'
import ui from '@nuxt/ui/vite'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue(), ui({ colorMode: false, dts: false, autoImport: false })],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080',
        configure(proxy) {
          // 登录由页面处理，保留 401 状态，避免浏览器弹出原生认证框。
          proxy.on('proxyRes', (response, request) => {
            if (request.url.startsWith('/api/v1/auth/')) {
              delete response.headers['www-authenticate']
            }
          })
        },
      },
    },
  },
})
