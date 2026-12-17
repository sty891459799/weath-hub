<script setup>
import { computed, ref, shallowRef, watch } from 'vue'
import { ElButton, ElPopover, ElSwitch } from 'element-plus'
import 'element-plus/es/components/button/style/css'
import 'element-plus/es/components/input/style/css'
import 'element-plus/es/components/popover/style/css'
import 'element-plus/es/components/switch/style/css'
import StockLogo from '../components/StockLogo.vue'
import MarketSearch from '../components/MarketSearch.vue'
import { UserFilled, SwitchButton, View, Hide, TrendCharts, Refresh } from '@element-plus/icons-vue'
import router, { username, notice } from '../router'
import { logout } from '../api/auth'
import http from '../api/http'

const stocks = [
  ['AAPL','苹果公司','332.66',-0.02], ['AMD','超威半导体','412.90',1.08],
  ['AMZN','亚马逊','254.60',0.52], ['AVGO','博通','354.70',1.89],
  ['COST','好市多','1,041.00',0.43], ['META','Meta Platforms','663.20',0.62],
  ['MSFT','微软','430.85',0.62], ['NVDA','英伟达','124.10',0.39],
  ['ORCL','甲骨文','101.42',2.86], ['OXY','西方石油','49.19',0.12],
  ['SGOV','美国短期国债 ETF','100.57',0.01], ['TSLA','特斯拉','365.45',0.79],
]
const funds = [
  stocks.find(([code]) => code === 'SGOV'),
  ['000043.FUND','嘉实美国成长股票（QDII）人民币','2.3014',0.31],
  ['000044.FUND','嘉实美国成长股票（QDII）美元现汇','0.3271',0.32],
]
const groups = { 股票: stocks.filter(row => !funds.includes(row)), 基金: funds }
const universe = Object.values(groups).flat()
const periods = ['近5条','近22条','近66条','近252条']
const period = ref(0)
const selected = shallowRef(null)
const dark = ref(localStorage.getItem('wealth.theme') !== 'light')
const hidden = ref(false)
const busy = ref(false)
const title = ref('投资组合')
const tabs = ['投资组合','股息','自选']
const history = ref([])
const historyStatus = ref('')
const chartPoints = computed(() => {
  const values = history.value.map(row => Number(row.value))
  if (!values.length) return selected.value ? '' : '0,50 100,50'
  if (values.length === 1) return '0,50 100,50'
  const low = Math.min(...values)
  const span = Math.max(...values) - low
  return values.map((value, i) =>
    (i * 100 / (values.length - 1)) + ',' + (span ? 92 - 84 * (value - low) / span : 50)
  ).join(' ')
})
const price = computed(() => {
  if (!selected.value) return 'HK$0.00'
  const last = history.value.at(-1)
  if (!last) return '—'
  return (selected.value[0].endsWith('.FUND') ? '净值 ' : '$') + last.value
})
watch([selected, period], async ([item, range], _, onCleanup) => {
  history.value = []
  historyStatus.value = ''
  if (!item) return
  if (item[4] === 'index') {
    historyStatus.value = '该指数的历史行情暂未接入'
    return
  }
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  historyStatus.value = '正在加载…'
  try {
    const data = await http.get('/market/history', {
      params: { symbol: item[0], limit: [5, 22, 66, 252][range] },
      signal: controller.signal,
      timeout: 18000,
    })
    if (controller.signal.aborted) return
    history.value = data
    historyStatus.value = data.length ? '截至 ' + data.at(-1).date : '暂无数据'
  } catch (error) {
    if (!controller.signal.aborted) historyStatus.value = error.message
  }
}, { flush: 'sync' })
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
// 仅用于展示的走势，未接入行情服务。
function points(stock, range = 0) {
  if (!stock) return '0,50 100,50'
  const seed = universe.indexOf(stock) + 1 + range * 13
  return Array.from({ length: 81 }, (_, i) => {
    const y = 50 + (40-i)*Math.sign(stock[3])*0.56 + 12*Math.sin(i/6+seed) +
      7*Math.cos(i/2+seed) + 6*Math.sin(i*seed*3.7)
    return i*1.25 + ',' + y
  }).join(' ')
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
      <ElPopover trigger="click" placement="bottom-end" :width="264" :show-arrow="false" :teleported="false" popper-class="profile">
        <template #reference><ElButton circle :icon="UserFilled" aria-label="账户菜单" /></template>
        <strong>{{ username }}</strong>
        <label>深色模式 <ElSwitch v-model="dark" @change="value => localStorage.setItem('wealth.theme', value ? 'dark' : 'light')" /></label>
        <button :disabled="busy" @click="signOut"><SwitchButton width="18" height="18" />退出登录</button>
      </ElPopover>
    </header>
    <main>
      <section>
        <h1>{{ selected ? selected[1] + ' · ' + selected[0] : title }}</h1>
        <nav><button v-for="tab in tabs" :key="tab" :class="{ active: title === tab }" @click="selectTab(tab)">{{ tab }}</button></nav>
        <div class="balance">{{ hidden ? '••••••' : price }}
          <button :aria-label="hidden ? '显示金额' : '隐藏金额'" @click="hidden = !hidden"><component :is="hidden ? Hide : View" width="21" /></button>
        </div>
        <p v-if="!selected">{{ title === '股息' ? '累计股息' : '总资产' }} · 暂无{{ title === '股息' ? '分红' : '持仓' }}数据</p>
        <div class="chart">
          <svg viewBox="0 0 100 100" preserveAspectRatio="none" :aria-label="periods[period] + '走势'">
            <polyline :points="chartPoints" vector-effect="non-scaling-stroke" />
          </svg>
          <small>{{ periods[period] }} · {{ selected ? historyStatus : '暂无记录' }}</small>
        </div>
        <nav class="ranges"><button v-for="(item,i) in periods" :key="item" :class="{ active: period === i }" @click="period = i">{{ item }}</button></nav>
        <div v-if="title === '投资组合'" class="summary">
          <article>分析<TrendCharts class="card-icon" aria-hidden="true" /></article>
          <article>现金<b>{{ hidden ? '••••' : 'HK$0.00' }}</b></article>
          <article class="goal">目标</article>
          <article>更新<Refresh class="card-icon" aria-hidden="true" /></article>
        </div>
      </section>
      <aside>
        <h2>自选列表 <small>示例数据</small></h2>
        <button v-for="stock in stocks" :key="stock[0]" :class="{ active: selected?.[0] === stock[0], down: stock[3] < 0 }" @click="selectStock(stock)">
          <StockLogo :symbol="stock[0]" />
          <span>{{ stock[0] }}<small>{{ stock[1] }}</small></span>
          <svg viewBox="0 0 100 100" preserveAspectRatio="none"><polyline :points="points(stock)" vector-effect="non-scaling-stroke" /></svg>
          <span>${{ stock[2] }}<small class="rate">{{ stock[3] > 0 ? '+' : '' }}{{ stock[3].toFixed(2) }}%</small></span>
        </button>

      </aside>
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
  --bg: #fff; --panel: #f2f6fa; --hover: #e2eaf2; --ink: #101824;
  --muted: #566579; --trend: #008264; --line: #dbe3eb;
}
.down { --trend: #f45d55; }
button { background: transparent; border: none; color: inherit; font: inherit; cursor: pointer; padding: 0; }
header, nav, .brand, .balance, h2, label { display: flex; align-items: center; }
header { justify-content: space-between; padding: 18px 3%; position: relative; }
.brand { gap: 8px; font-weight: 700; font-size: 20px; }
.home:not(.light) img { filter: invert(1); }
header .el-button { width: 42px; height: 42px; background: #475569; border: none; color: white; font-size: 22px; }
header :deep(.profile) { background: var(--panel); color: var(--ink); border: 1px solid var(--line); padding: 0; }
strong, label, header :deep(.profile button) { padding: 15px 20px; display: flex; gap: 10px; align-items: center; overflow-wrap: anywhere; }
label { justify-content: space-between; border-block: 1px solid var(--line); --el-switch-on-color: #16be91; }
main { width: min(1480px,94%); margin: auto; padding: 6vh 0; display: grid; grid-template-columns: minmax(0,1fr) 306px; gap: clamp(24px, 4vw, 56px); }
h1,.balance { font-size: clamp(30px,3vw,40px); margin: 0 0 24px; font-weight: 700; letter-spacing: -1px; }
nav button { padding: 9px 17px; border-radius: 7px; font-weight: bold; }
button.active,nav button:hover,aside button:hover { background: var(--hover); color: var(--ink); }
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
article,aside { background: var(--panel); border-radius: 12px; }
article { padding: 18px; min-height: 104px; box-sizing: border-box; font-size: 14px; }
.goal { background: var(--hover); }
.card-icon { display: block; width: 28px; height: 28px; margin-top: 16px; color: var(--ink); }
b { display: block; color: var(--ink); font-size: 19px; margin-top: 18px; }
aside { align-self: start; overflow: hidden; }
h2 { justify-content: space-between; padding: 20px; margin: 0; font-size: 17px; border-bottom: 1px solid var(--bg); }
aside button { display: grid; width: 100%; grid-template-columns: 36px 1fr 22% 1fr; --logo-size: 29px; align-items: center; padding: 12px 20px; text-align: left; font-size: 14px; font-weight: bold; }
aside svg { width: 100%; height: 34px; }
aside polyline { stroke-width: 1.3; }
aside p { padding: 0 20px; }
span:last-child { text-align: right; }
small { display: block; font-size: 12px; font-weight: normal; margin-top: 3px; }
.rate { color: var(--trend); }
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




