<script setup>
import { nextTick, ref, watch } from 'vue'
import holyxieBrand from '../assets/holyxie-brand.png'
import holyxieBrandDark from '../assets/holyxie-brand-dark.png'
import MarketSearch from './MarketSearch.vue'
import router, { username, notice } from '../router'
import { logout } from '../api/auth'
import { Settings, UserRound as UserFilled, Power as SwitchButton } from 'lucide-vue-next'
import { stocks } from './watchlistData'

defineProps({ dark: Boolean })
const emit = defineEmits(['theme-change', 'brand-click'])
const busy = ref(false)
const profileOpen = ref(false)
const search = ref()
const searchOpen = ref(false)
const manualTrade = ref(false)
watch(searchOpen, (open) => {
  if (!open) manualTrade.value = false
})

async function openManualTradeSearch() {
  manualTrade.value = true
  searchOpen.value = true
  await nextTick()
  search.value?.focus()
}
defineExpose({ openManualTradeSearch })
function openProfilePage(name) {
  profileOpen.value = false
  return router.push({ name })
}

const funds = [
  stocks.find(([code]) => code === 'SGOV'),
  ['000043.FUND','嘉实美国成长股票（QDII）人民币','2.3014',0.31],
  ['000044.FUND','嘉实美国成长股票（QDII）美元现汇','0.3271',0.32],
]
const groups = { 基金: funds }

function openMarketDetail(row) {
  const [symbol, name, , , type = 'fund'] = row
  if (manualTrade.value) {
    manualTrade.value = false
    return router.push({ name: 'manual-trade', params: { symbol }, query: { name } })
  }
  return router.push({ name: 'market-detail', params: { type, symbol }, query: { name } })
}
async function signOut() {
  busy.value = true
  logout()
  username.value = ''
  notice.value = ''
  await router.replace('/login')
}
</script>

<template>
    <header class="site-header" :class="{ 'site-header--light': !dark }">
      <button class="brand" aria-label="HolyXie，返回投资组合" @click="emit('brand-click')">
        <img :src="dark ? holyxieBrandDark : holyxieBrand" alt="" width="250" />
      </button>
      <MarketSearch ref="search" v-model:open="searchOpen" :groups="groups" :stock-only="manualTrade" @select="openMarketDetail" />
      <UPopover v-model:open="profileOpen" :content="{ align: 'end' }" :portal="false" :ui="{ content: 'profile' }">
        <UButton class="profile-trigger" color="neutral" variant="soft" icon="i-lucide-user-round" aria-label="账户菜单" />
        <template #content>
        <div class="profile-identity">
          <span class="profile-avatar" aria-hidden="true"><UserFilled width="22" /></span>
          <div class="profile-account">
            <small>当前账号</small>
            <strong>{{ username || '账号暂不可用' }}</strong>
          </div>
        </div>
        <div class="theme-status">
          <div class="theme-row"><span>深色模式</span><USwitch :model-value="dark" aria-label="深色模式" @change="emit('theme-change', !dark)" /></div>
        </div>
        <UButton color="neutral" variant="ghost" class="profile-logout" @click="openProfilePage('settings')"><Settings :size="18" />设置</UButton>
        <UButton color="neutral" variant="ghost" class="profile-logout" :disabled="busy" @click="signOut"><SwitchButton :size="18" />退出登录</UButton>
        </template>
      </UPopover>
    </header>
</template>

<style scoped>
.site-header, .brand { display: flex; align-items: center; }
.brand, .profile-logout { background: transparent; border: 0; color: inherit; font: inherit; cursor: pointer; }
.brand { padding: 0; }
header { justify-content: space-between; padding: 5px 3%; position: sticky; top: 0; z-index: 20; background: var(--bg); }
.brand { border-radius: 8px; }
.brand img { display: block; width: clamp(132px, 24vw, 250px); height: auto; border-radius: inherit; }
header .profile-trigger { width: 42px; height: 42px; justify-content: center; border-radius: 50%; }
header :deep(.profile) { width: min(320px, calc(100vw - 24px)); background: var(--panel); color: var(--ink); border: 1px solid var(--line); border-radius: 12px; overflow: hidden; padding: 0; }
.site-header--light :deep(.profile) {
  background: var(--bg);
  border-color: var(--surface-border, var(--line));
  box-shadow: var(--menu-shadow, 0 8px 24px rgb(24 40 64 / 14%));
}
.profile-identity { display: flex; align-items: center; gap: 12px; padding: 16px 18px; background: var(--hover); }
.profile-avatar { display: grid; place-items: center; flex: 0 0 42px; height: 42px; border-radius: 50%; background: #475569; color: white; }
.profile-account { min-width: 0; }
.profile-account strong { display: block; font-size: 16px; overflow-wrap: anywhere; }
.theme-status { padding: 12px 18px; border-block: 1px solid var(--line); }
.theme-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.profile-logout { display: flex; align-items: center; gap: 9px; width: 100%; padding: 14px 18px; }
.profile-logout:hover { background: var(--hover); }
@media (max-width: 910px) { .site-header { flex-wrap: wrap; gap: 14px; } }
</style>
