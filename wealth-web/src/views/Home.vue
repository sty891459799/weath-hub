<script setup>
import { computed, ref, shallowRef } from 'vue'
import { ElButton, ElPopover, ElSwitch } from 'element-plus'
import 'element-plus/es/components/switch/style/css'
import 'element-plus/es/components/button/style/css'
import 'element-plus/es/components/input/style/css'
import 'element-plus/es/components/popover/style/css'
import { useBeijingTheme } from '../useBeijingTheme'
import Watchlist from '../components/Watchlist.vue'
import { stocks } from '../components/watchlistData'
import MarketSearch from '../components/MarketSearch.vue'
import { UserFilled, SwitchButton, View, Hide, TrendCharts, Refresh } from '@element-plus/icons-vue'
import router, { username, notice } from '../router'
import { logout } from '../api/auth'
import StockChart from '../components/StockChart.vue'
import { useHistory } from '../api/useHistory'

const funds = [
  stocks.find(([code]) => code === 'SGOV'),
  ['000043.FUND','嘉实美国成长股票（QDII）人民币','2.3014',0.31],
  ['000044.FUND','嘉实美国成长股票（QDII）美元现汇','0.3271',0.32],
]
const groups = { 股票: stocks.filter(row => !funds.includes(row)), 基金: funds }
const periods = ['近5条','近22条','近66条','近252条']
const period = ref(0)
const selected = shallowRef(null)
const { dark, setTheme } = useBeijingTheme()
const hidden = ref(false)
const busy = ref(false)
const title = ref('投资组合')
const tabs = ['投资组合','股息','自选']
const { history, status: historyStatus } = useHistory(() => selected.value?.[0], () => selected.value?.[4] === 'index')
const price = computed(() => {
  if (!selected.value) return 'HK$0.00'
  const last = history.value.at(-1)
  if (!last) return '—'
  return (selected.value[0].endsWith('.FUND') ? '净值 ' : '$') + last.value
})
function selectTab(tab) {
  title.value = tab
  selected.value = tab === '自选' ? stocks[0] : null
  period.value = 0
}
function selectStock(stock) {
  title.value = '自选'
  selected.value = stock
  period.value = 0
}
function openMarketDetail(row) {
  const [symbol, name, , , type = 'fund'] = row
  return router.push({ name: 'market-detail', params: { type, symbol }, query: { name } })
}
async function signOut() {
  busy.value = true
  try { await logout() }
  catch { notice.value = '本地已退出，服务端撤销状态未确认。' }
  finally { username.value = ''; await router.replace('/login') }
}
</script>

<template>
  <div class="home" :class="{ light: !dark }">
    <header>
      <button class="brand" @click="selectTab(tabs[0])"><img src="/wealth.svg" width="34" />WealthHub</button>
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
          <div class="theme-row"><span>深色模式</span><ElSwitch :model-value="dark" aria-label="深色模式" @change="setTheme" /></div>
        </div>
        <button class="profile-logout" :disabled="busy" @click="signOut"><SwitchButton width="18" height="18" />退出登录</button>
      </ElPopover>
    </header>
    <main>
      <section>
        <h1>{{ selected ? selected[1] + ' · ' + selected[0] : title }}</h1>
        <nav class="portfolio-tabs"><button v-for="tab in tabs" :key="tab" :class="{ active: title === tab }" @click="selectTab(tab)">{{ tab }}</button></nav>
        <div class="balance">{{ hidden ? '••••••' : price }}
          <button :aria-label="hidden ? '显示金额' : '隐藏金额'" @click="hidden = !hidden"><component :is="hidden ? Hide : View" width="21" /></button>
        </div>
        <p v-if="!selected">{{ title === '股息' ? '累计股息' : '总资产' }} · 暂无{{ title === '股息' ? '分红' : '持仓' }}数据</p>
        <template v-if="selected">
          <small role="status">{{ historyStatus }}</small>
          <StockChart v-if="history.length" :symbol="selected[0]" :rows="history" :light="!dark" />
        </template>
        <template v-else>
        <div class="chart">
          <svg viewBox="0 0 100 100" preserveAspectRatio="none" :aria-label="periods[period] + '走势'">
            <polyline points="0,50 100,50" vector-effect="non-scaling-stroke" />
          </svg>
          <small>{{ periods[period] }} · 暂无记录</small>
        </div>
        <nav class="ranges"><button v-for="(item,i) in periods" :key="item" :class="{ active: period === i }" @click="period = i">{{ item }}</button></nav>
        </template>
        <div v-if="title === '投资组合'" class="summary">
          <article>分析<TrendCharts class="card-icon" aria-hidden="true" /></article>
          <article>现金<b>{{ hidden ? '••••' : 'HK$0.00' }}</b></article>
          <article class="goal">目标</article>
          <article>更新<Refresh class="card-icon" aria-hidden="true" /></article>
        </div>
      </section>
      <Watchlist :symbol="selected?.[0]" @select="selectStock" />
      <section v-if="title === '投资组合'" class="holdings" aria-labelledby="holdings-title">
        <h2 id="holdings-title">股票持仓</h2>
        <div class="table-scroll" tabindex="0" role="region" aria-label="股票持仓表格">
          <table aria-labelledby="holdings-title">
            <thead>
              <tr>
                <th v-for="column in ['代码', '名称', '价格', '变动', '持有数量', '平均成本价', '市值', '今日盈亏', '总盈亏金额', '持仓占比']"
                  :key="column" scope="col">{{ column }}</th>
              </tr>
            </thead>
            <tbody>
              <tr><td colspan="10">暂无录入的股票持仓</td></tr>
            </tbody>
          </table>
        </div>
      </section>
    </main>
  </div>
</template>

<style scoped>
.home {
  --bg: #030507; --panel: #111927; --hover: #202c3e; --ink: #f6f8fb;
  --muted: #98a6bb; --trend: #20d5a5; --line: #243041;
  min-height: 100vh; background: var(--bg); color: var(--ink);
  font-variant-numeric: tabular-nums;
}
.light {
  --surface-border: #d1dbe6;
  --card-shadow: 0 2px 4px rgb(24 40 64 / 8%), 0 8px 18px rgb(24 40 64 / 7%);
  --menu-shadow: 0 4px 10px rgb(24 40 64 / 10%), 0 14px 32px rgb(24 40 64 / 16%);
  --bg: #fff; --panel: #f2f6fa; --hover: #e2eaf2; --ink: #101824;
  --muted: #566579; --trend: #008264; --line: #dbe3eb;
}
button { background: transparent; border: none; color: inherit; font: inherit; cursor: pointer; padding: 0; }
header, nav, .brand, .balance, h2, label { display: flex; align-items: center; }
header { justify-content: space-between; padding: 18px 3%; position: relative; }
.brand { gap: 8px; font-weight: 700; font-size: 20px; }
.home:not(.light) img { filter: invert(1); }
header .profile-trigger { width: 42px; height: 42px; background: #475569; border: none; color: white; font-size: 22px; }
header :deep(.profile) { background: var(--panel); color: var(--ink); border: 1px solid var(--line); border-radius: 12px; overflow: hidden; padding: 0; }
.light header :deep(.profile) {
  --el-border-color-light: var(--surface-border);
  --el-box-shadow-light: var(--menu-shadow);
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
main { width: min(1480px,94%); margin: auto; padding: 6vh 0; display: grid; grid-template-columns: minmax(0,1fr) 306px; gap: clamp(24px, 4vw, 56px); }
h1,.balance { font-size: clamp(30px,3vw,40px); margin: 0 0 24px; font-weight: 700; letter-spacing: -1px; }
nav button { padding: 9px 17px; border-radius: 7px; font-weight: bold; }
button.active,nav button:hover { background: var(--hover); color: var(--ink); }
.light .portfolio-tabs button:is(:hover, :focus-visible) { background: #d2deec; color: #153d64; }
.balance { gap: 16px; margin: 42px 0 0; }
.balance button, p, small, article,.ranges { color: var(--muted); }
.chart { height: clamp(185px,31vh,370px); position: relative; margin: 24px 0; background: repeating-linear-gradient(to bottom,var(--line) 0 1px,transparent 1px 25%); }
.chart small { position: absolute; right: 0; bottom: 0; }
.chart svg { height: 100%; width: 100%; }
polyline { fill: none; stroke: var(--trend); stroke-width: 2; }
.ranges { justify-content: space-between; flex-wrap: wrap; }
.ranges button { padding: 8px 12px; border-radius: 24px; font-size: 14px; font-weight: normal; }
.ranges .active { background: var(--ink); color: var(--bg); }
.summary { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin-top: 34px; }
.holdings { grid-column: 1 / -1; min-width: 0; }
.holdings h2 { padding: 0; margin-bottom: 12px; border: 0; font-size: 22px; }
.table-scroll { overflow-x: auto; }
.holdings table { width: 100%; border-collapse: collapse; white-space: nowrap; }
.holdings th, .holdings td { padding: 13px 10px; border-bottom: 1px solid var(--line); }
.holdings th { text-align: right; font-size: 13px; font-weight: 600; color: var(--muted); }
.holdings th:nth-child(-n+2) { text-align: left; }
.holdings td { text-align: left; color: var(--muted); }
article { background: var(--panel); border-radius: 12px; }
.light .summary article {
  border: 1px solid var(--surface-border);
  box-shadow: var(--card-shadow);
}
article { padding: 18px; min-height: 104px; box-sizing: border-box; font-size: 14px; }
.goal { background: var(--hover); }
.card-icon { display: block; width: 28px; height: 28px; margin-top: 16px; color: var(--ink); }
b { display: block; color: var(--ink); font-size: 19px; margin-top: 18px; }
h2 { justify-content: space-between; padding: 20px; margin: 0; font-size: 17px; border-bottom: 1px solid var(--bg); }
span:last-child { text-align: right; }
small { display: block; font-size: 12px; font-weight: normal; margin-top: 3px; }
@media(max-width: 910px) {
  main { grid-template-columns: 100%; gap: 32px; padding: 24px 0; }
  .summary { gap: 6px; }
  article { padding: 14px 8px; font-size: 12px; }
  b { font-size: 14px; }
  .ranges button { padding: 7px 5px; font-size: 12px; }
  header { flex-wrap: wrap; gap: 14px; }
}
@media(max-width: 480px) {
  .summary { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>






