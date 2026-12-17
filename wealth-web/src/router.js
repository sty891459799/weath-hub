import { ref } from 'vue'
import { createRouter, createWebHistory } from 'vue-router'
import { restoreUser } from './api/auth'
import { setSessionExpiredHandler, token } from './api/http'

export const username = ref('')
export const notice = ref('')
const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: () => import('./views/Auth.vue') },
    { path: '/home', component: () => import('./views/Home.vue') },
    { path: '/:pathMatch(.*)*', redirect: '/home' },
  ],
})

setSessionExpiredHandler(message => {
  username.value = ''
  notice.value = message
  if (router.currentRoute.value.path === '/home') void router.replace('/login')
})

router.beforeEach(async to => {
  if (!token.get()) username.value = ''
  else if (!username.value && !notice.value) {
    try { username.value = await restoreUser() }
    catch (error) { notice.value = error.message }
  }
  const path = username.value ? '/home' : '/login'
  if (to.path !== path) return path
})
router.afterEach(to => {
  document.title = (to.path === '/home' ? '首页' : '登录') + ' · WealthHub'
})
export default router
