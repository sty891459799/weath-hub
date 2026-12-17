import { ref } from 'vue'
import { createRouter, createWebHistory } from 'vue-router'
import { restoreUser } from './api/auth'
import { setSessionExpiredHandler, token } from './api/http'

export const username = ref('')
export const notice = ref('')
const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: () => import('./views/Auth.vue') },
    { path: '/home', name: 'home', component: () => import('./views/Home.vue') },
    { path: '/market/:type(stock|index|fund)/:symbol', name: 'market-detail', component: () => import('./views/MarketDetail.vue') },
    { path: '/:pathMatch(.*)*', redirect: '/home' },
  ],
})

setSessionExpiredHandler(message => {
  username.value = ''
  notice.value = message
  if (router.currentRoute.value.name !== 'login') void router.replace('/login')
})

router.beforeEach(async to => {
  if (!token.get()) username.value = ''
  else if (!username.value && !notice.value) {
    try { username.value = await restoreUser() }
    catch (error) { notice.value = error.message }
  }
  if (!username.value && to.name !== 'login') return { name: 'login' }
  if (username.value && to.name === 'login') return { name: 'home' }
})
router.afterEach(to => {
  document.title = (to.name === 'market-detail' ? to.params.symbol : to.name === 'home' ? '首页' : '登录') + ' · WealthHub'
})
export default router
