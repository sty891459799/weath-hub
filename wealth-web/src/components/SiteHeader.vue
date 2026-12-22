<script setup>
import { ref } from 'vue'
import holyxieBrand from '../assets/holyxie-brand.png'
import holyxieBrandDark from '../assets/holyxie-brand-dark.png'
import { ElButton, ElPopover, ElSwitch } from 'element-plus'
import 'element-plus/es/components/switch/style/css'
import 'element-plus/es/components/button/style/css'
import 'element-plus/es/components/input/style/css'
import 'element-plus/es/components/popover/style/css'
import MarketSearch from './MarketSearch.vue'
import router, { username, notice } from '../router'
import { logout } from '../api/auth'
import { History, Settings } from 'lucide-vue-next'
import { UserFilled, SwitchButton, Upload } from '@element-plus/icons-vue'
import { stocks } from './watchlistData'

defineProps({ dark: Boolean })
const emit = defineEmits(['theme-change', 'brand-click'])
const busy = ref(false)

const funds = [
  stocks.find(([code]) => code === 'SGOV'),
  ['000043.FUND','嘉实美国成长股票（QDII）人民币','2.3014',0.31],
  ['000044.FUND','嘉实美国成长股票（QDII）美元现汇','0.3271',0.32],
]
const groups = { 基金: funds }

function openMarketDetail(row) {
  const [symbol, name, , , type = 'fund'] = row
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
      <MarketSearch :groups="groups" @select="openMarketDetail" />
      <ElPopover trigger="click" placement="bottom-end" width="min(320px, calc(100vw - 24px))" :show-arrow="false" :teleported="false" popper-class="profile">
        <template #reference><ElButton class="profile-trigger" circle :icon="UserFilled" aria-label="账户菜单" /></template>
        <div class="profile-identity">
          <span class="profile-avatar" aria-hidden="true"><UserFilled width="22" /></span>
          <div class="profile-account">
            <small>当前账号</small>
            <strong>{{ username || '账号暂不可用' }}</strong>
          </div>
        </div>
        <div class="theme-status">
          <div class="theme-row"><span>深色模式</span><ElSwitch :model-value="dark" aria-label="深色模式" @change="emit('theme-change', $event)" /></div>
        </div>
        <button class="profile-logout" @click="router.push({ name: 'trade-import' })"><Upload width="18" height="18" aria-hidden="true" />导入交易</button>
        <button class="profile-logout" @click="router.push({ name: 'trade-records' })"><History :size="18" aria-hidden="true" />导入记录</button>
        <button class="profile-logout" @click="router.push({ name: 'settings' })"><Settings :size="18" aria-hidden="true" />设置</button>
        <button class="profile-logout" :disabled="busy" @click="signOut"><SwitchButton width="18" height="18" />退出登录</button>
      </ElPopover>
    </header>
</template>

<style scoped>
.site-header, .brand { display: flex; align-items: center; }
.brand, .profile-logout { background: transparent; border: 0; color: inherit; font: inherit; cursor: pointer; }
.brand { padding: 0; }
header { justify-content: space-between; padding: 5px 3%; position: sticky; top: 0; z-index: 20; background: var(--bg); }
.brand { border-radius: 8px; }
.brand img { display: block; width: clamp(132px, 24vw, 250px); height: auto; border-radius: inherit; }
header .profile-trigger { width: 42px; height: 42px; background: #475569; border: none; color: white; font-size: 22px; }
header :deep(.profile) { background: var(--panel); color: var(--ink); border: 1px solid var(--line); border-radius: 12px; overflow: hidden; padding: 0; }
.site-header--light :deep(.profile) {
  --el-border-color-light: var(--surface-border, var(--line));
  --el-box-shadow-light: var(--menu-shadow, 0 8px 24px rgb(24 40 64 / 14%));
  background: var(--bg);
  border-color: var(--surface-border);
  box-shadow: var(--el-box-shadow-light);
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
