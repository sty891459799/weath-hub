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
    { path: '/trades/manual/:symbol([A-Z][A-Z0-9.]{0,15})', name: 'manual-trade', component: () => import('./views/TradeImport.vue') },
    { path: '/trades/import', name: 'trade-import', component: () => import('./views/TradeImport.vue') },
    { path: '/trades/records', name: 'trade-records', component: () => import('./views/TradeRecords.vue') },
    { path: '/home', name: 'home', component: () => import('./views/Home.vue') },
    { path: '/settings', name: 'settings', component: () => import('./views/Settings.vue') },
    { path: '/settings/currency', name: 'currency-settings', component: () => import('./views/Settings.vue') },
    { path: '/market/:type(stock|index|fund)/:symbol', name: 'market-detail', component: () => import('./views/MarketDetail.vue') },
    { path: '/:pathMatch(.*)*', redirect: '/home' },
  ],
})

setSessionExpiredHandler(async message => {
  username.value = ''
  notice.value = message
  if (router.currentRoute.value.name === 'login') return
  try {
    await router.replace({ name: 'login' })
  } catch {
    if (!token.get()) window.location.replace(router.resolve({ name: 'login' }).href)
  }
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
export default router
