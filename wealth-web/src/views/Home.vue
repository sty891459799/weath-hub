<script setup>
import { toast } from 'vue-sonner'

import { computed, onBeforeUnmount, onMounted, ref, shallowRef, nextTick } from 'vue'
import { ElButton, ElDialog } from 'element-plus'
import 'element-plus/es/components/dialog/style/css'
import 'element-plus/es/components/button/style/css'
import { useRouter } from 'vue-router'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'
import '@/shadcn.css'

import { useBeijingTheme } from '../useBeijingTheme'
import { dividendCurrency, formatCurrency } from '../currencyPreferences'
import SiteHeader from '../components/SiteHeader.vue'
import Watchlist from '../components/Watchlist.vue'

import { View, Hide, TrendCharts, Document, Search } from '@element-plus/icons-vue'

import MarketSearch from '../components/MarketSearch.vue'
import http from '../api/http'

const holdingRows = ref([])
const holdingLoading = ref(true)
const holdingError = ref(false)
const quotes = ref({})
const names = ref({})
const request = new AbortController()
const openHoldings = computed(() => holdingRows.value.filter(row => row.quantity !== 0))
const holdingsTab = ref('open')
const closedHoldings = computed(() => holdingRows.value.filter(row => row.quantity === 0))
const visibleHoldings = computed(() => holdingsTab.value === 'open' ? openHoldings.value : closedHoldings.value)
const holdingColumns = [
  { label: '代码' }, { label: '名称' }, { label: '收盘价' }, { label: '变动' },
  { label: '持有数量', value: row => row.quantity },
  { label: '平均成本价', value: row => row.averageCost },
  { label: '市值' },
  { label: '已实现盈亏', value: row => row.realizedPnl },
  { label: '交易总盈亏', value: profit },
  { label: '持仓占比', value: weightOf },
]
const holdingSort = shallowRef({ column: null, descending: true })
const sortedHoldings = computed(() => {
  const { column, descending } = holdingSort.value
  if (!column) return visibleHoldings.value
  const read = row => {
    const value = column.value(row)
    return value == null || !Number.isFinite(Number(value)) ? null : Number(value)
  }
  return visibleHoldings.value.map(row => ({ row, value: read(row) }))
    .sort((a, b) => {
      if (a.value == null) return b.value == null ? 0 : 1
      if (b.value == null) return -1
      return descending ? b.value - a.value : a.value - b.value
    })
    .map(item => item.row)
})

function sortHoldings(column) {
  holdingSort.value = {
    column,
    descending: holdingSort.value.column !== column || !holdingSort.value.descending,
  }
}

const pricedMarketValue = computed(() => openHoldings.value.reduce((sum, row) => sum + (valueOf(row) ?? 0), 0))
const marketValue = computed(() => openHoldings.value.length && openHoldings.value.every(row => valueOf(row) != null)
  ? pricedMarketValue.value : null)

function weightOf(row) {
  const value = valueOf(row)
  return row.quantity !== 0 && value != null && pricedMarketValue.value > 0
    ? value / pricedMarketValue.value * 100 : null
}

function holdingWeight(row) {
  const weight = weightOf(row)
  return weight == null ? '—' : weight.toFixed(2) + '%'
}

function valueOf(row) {
  const price = quotes.value[row.symbol]?.close
  return price == null || row.quantity == null ? null : row.quantity * price
}

function money(value) {
  return value == null ? '—' : formatCurrency(Number(value), 'USD')
}

function profit(row) {
  const value = row.quantity === 0 ? 0 : valueOf(row)
  return value == null || row.cost == null || row.realizedPnl == null
    ? null : Number(row.realizedPnl) + value - Number(row.cost)
}

function quoteChange(symbol) {
  const change = quotes.value[symbol]?.change
  return change == null ? '—' : (change * 100).toFixed(2) + '%'
}

async function loadHoldings() {
  try {
    const snapshot = await http.get('/trades/hsbc/holdings/snapshot', { signal: request.signal })
    if (request.signal.aborted) return
    holdingRows.value = snapshot.holdings
    names.value = snapshot.names ?? {}
    quotes.value = Object.fromEntries(snapshot.holdings.flatMap(({ symbol }) => {
      const quote = snapshot.quotes[symbol] ?? quotes.value[symbol]
      return quote ? [[symbol, quote]] : []
    }))
  } catch (error) {
    if (!request.signal.aborted) {
      holdingError.value = true
      toast.error(error.message)
    }
  } finally {
    holdingLoading.value = false
  }
}

onMounted(loadHoldings)
onBeforeUnmount(() => request.abort())
const tradeSearch = ref()
const choosingStock = ref(false)
const pendingSearch = ref(false)
function chooseStock() {
  pendingSearch.value = true
  updateOpen.value = false
}
async function afterUpdateClosed() {
  if (!pendingSearch.value) return
  pendingSearch.value = false
  choosingStock.value = true
  await nextTick()
  tradeSearch.value?.focus()
}
function openTrade([symbol, name]) {
  choosingStock.value = false
  return router.push({ name: 'manual-trade', params: { symbol }, query: { name } })
}
const updateOpen = ref(false)
const { dark, setTheme } = useBeijingTheme()
const hidden = ref(false)
const cash = ref(0)
const cashDialog = ref()
const cashDraft = ref('')
const cashError = ref('')
const cashFormat = new Intl.NumberFormat('en-US', {
  style: 'currency', currency: 'USD',
})
function openCash() {
  cashDraft.value = cash.value.toFixed(2)
  cashError.value = ''
  cashDialog.value.showModal()
}
function saveCash() {
  const input = String(cashDraft.value).trim()
  if (!/^\d{1,12}(?:\.\d{1,2})?$/.test(input)) {
    cashError.value = '请输入有效的美元金额，最多两位小数。'
    toast.error(cashError.value)
    return
  }
  cash.value = Number(input)
  cashDialog.value.close()
}

const title = ref('投资组合')
const tabs = ['投资组合','股息']
const router = useRouter()
function selectTab(tab) {
  title.value = tab
}
function selectStock([symbol, name]) {
  return router.push({ name: 'market-detail', params: { type: 'stock', symbol }, query: { name } })
}

</script>

<template>
  <div class="home" :class="{ light: !dark }">
    <SiteHeader :dark="dark" @theme-change="setTheme" @brand-click="selectTab(tabs[0])" />
    <ElDialog v-model="updateOpen" @closed="afterUpdateClosed" title="更新交易" width="min(420px, 92vw)" :style="{ background: dark ? '#151f30' : '#fff', '--el-text-color-primary': dark ? '#edf4ff' : '#182438' }">
      <div class="update-options">
        <ElButton @click="router.push({ name: 'trade-import' })">上传汇丰 PDF</ElButton>
        <ElButton @click="chooseStock">手动录入</ElButton>
      </div>
    </ElDialog>
    <div v-if="choosingStock" class="trade-search" @keydown.esc="choosingStock = false">
      <MarketSearch ref="tradeSearch" stock-only @select="openTrade" />
      <button class="close-trade-search" aria-label="取消选股" @click="choosingStock = false">×</button>
    </div>
    <dialog ref="cashDialog" class="cash-dialog" aria-labelledby="cash-heading">
      <form @submit.prevent="saveCash">
        <h2 id="cash-heading">现金余额</h2>
        <Label for="cash-input">金额（USD）</Label>
        <Input id="cash-input" v-model="cashDraft" inputmode="decimal" autofocus :aria-invalid="Boolean(cashError)" />
        <div class="cash-actions">
          <Button type="button" @click="cashDialog.close()">取消</Button>
          <Button type="submit">确认</Button>
        </div>
      </form>
    </dialog>
    <main>
      <section>
        <h1>{{ title }}</h1>
        <nav class="portfolio-tabs" aria-label="投资组合视图"><button v-for="tab in tabs" :key="tab" :aria-pressed="title === tab" @click="selectTab(tab)">{{ tab }}</button></nav>
        <div class="balance">{{ hidden ? '••••••' : title === '股息' ? formatCurrency(0, dividendCurrency) : money(marketValue) }}
          <button :aria-label="hidden ? '显示金额' : '隐藏金额'" @click="hidden = !hidden"><component :is="hidden ? Hide : View" width="21" /></button>
        </div>
        <p v-if="title === '股息'">累计股息 · 暂无分红数据</p>
        <p v-else>股票市值（USD）{{ marketValue == null && openHoldings.length ? ' · 部分持仓缺少估值数据' : '' }}</p>
        <div class="chart">
          <svg viewBox="0 0 100 100" preserveAspectRatio="none" aria-label="投资组合走势">
            <polyline points="0,50 100,50" vector-effect="non-scaling-stroke" />
          </svg>
        </div>
        <div v-if="title === '投资组合'" class="summary">
          <article>分析<TrendCharts class="card-icon" aria-hidden="true" /></article>
          <article class="cash-card"><button type="button" @click="openCash">现金<b>{{ hidden ? '••••' : cashFormat.format(cash) }}</b></button></article>
          <article class="goal">目标</article>
          <article class="update-card"><button type="button" @click="updateOpen = true">更新<span class="update-icon" aria-hidden="true"><Document /><Search /></span></button></article>
        </div>
      </section>
      <Watchlist class="home-watchlist" @select="selectStock" />
      <section v-if="title === '投资组合'" class="holdings" aria-labelledby="holdings-title">
        <h2 id="holdings-title">股票持仓</h2>
        <Tabs v-model="holdingsTab" class="holdings-tabs">
          <TabsList aria-label="股票列表">
            <TabsTrigger value="open">当前持仓</TabsTrigger>
            <TabsTrigger value="closed">清仓股票列表</TabsTrigger>
          </TabsList>
        <TabsContent :key="holdingsTab" :value="holdingsTab">
        <p v-if="holdingsTab === 'open' && marketValue == null && pricedMarketValue > 0">部分股票缺少估值，持仓占比按已有市值计算。</p>
        <div class="table-scroll" tabindex="0" role="region" aria-label="股票持仓表格">
          <table aria-labelledby="holdings-title">
            <thead>
              <tr>
                <th v-for="column in holdingColumns" :key="column.label" scope="col"
                  :aria-sort="holdingSort.column === column ? (holdingSort.descending ? 'descending' : 'ascending') : undefined">
                  <button v-if="column.value" type="button" class="sort-heading" @click="sortHoldings(column)">
                    {{ column.label }}
                    <span aria-hidden="true">{{ holdingSort.column === column ? (holdingSort.descending ? '↓' : '↑') : '↕' }}</span>
                  </button>
                  <template v-else>{{ column.label }}</template>
                </th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in sortedHoldings" :key="row.symbol">
                <td>{{ row.symbol }}</td><td>{{ names[row.symbol] || row.symbol }}</td>
                <td>{{ money(quotes[row.symbol]?.close) }}<small v-if="quotes[row.symbol]">{{ quotes[row.symbol].date }}</small></td>
                <td>{{ quoteChange(row.symbol) }}</td><td>{{ row.quantity ?? '—' }}</td>
                <td>{{ money(row.averageCost) }}</td><td>{{ money(row.quantity === 0 ? 0 : valueOf(row)) }}</td>
                <td>{{ money(row.realizedPnl) }}</td><td>{{ money(profit(row)) }}</td>
                <td>{{ holdingWeight(row) }}</td>
              </tr>
              <tr v-if="!visibleHoldings.length"><td colspan="10">{{ holdingLoading ? '正在加载…' : holdingError ? '持仓加载失败' : holdingsTab === 'closed' ? '暂无清仓股票' : '暂无录入的股票持仓' }}</td></tr>
            </tbody>
          </table>
        </div>
        </TabsContent>
        </Tabs>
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
nav, .balance, h2 { display: flex; align-items: center; }

main { width: min(1480px,94%); margin: auto; padding: 3vh 0; display: grid; grid-template-columns: minmax(0,1fr) 306px; gap: clamp(24px, 4vw, 56px); }
h1,.balance { font-size: clamp(30px,3vw,40px); margin: 0 0 24px; font-weight: 700; letter-spacing: -1px; }
nav button { padding: 9px 17px; border-radius: 7px; font-weight: bold; }
button.active,nav button:hover { background: var(--hover); color: var(--ink); }
.light .portfolio-tabs button[aria-pressed="false"]:is(:hover, :focus-visible) { background: #d2deec; color: #153d64; }
.portfolio-tabs button[aria-pressed="true"] { background: #2563eb; color: #fff; }
.portfolio-tabs button:focus-visible { outline: 2px solid #2563eb; outline-offset: 2px; }
.balance { gap: 16px; margin: 42px 0 0; }
.balance button, p, small, article { color: var(--muted); }
.chart { height: clamp(185px,31vh,370px); position: relative; margin: 24px 0; background: repeating-linear-gradient(to bottom,var(--line) 0 1px,transparent 1px 25%); }
.chart svg { height: 100%; width: 100%; }
polyline { fill: none; stroke: var(--trend); stroke-width: 2; }
.summary { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin-top: 34px; }
.holdings { grid-column: 1 / -1; min-width: 0; }
.holdings h2 { padding: 0; margin-bottom: 12px; border: 0; font-size: 22px; }
.table-scroll { overflow-x: auto; }
.holdings table { width: 100%; border-collapse: collapse; white-space: nowrap; }
.holdings th, .holdings td { padding: 13px 10px; border-bottom: 1px solid var(--line); }
.holdings th { text-align: right; font-size: 13px; font-weight: 600; color: var(--muted); }
.holdings th:nth-child(-n+2) { text-align: left; }
.holdings td { text-align: right; color: var(--muted); font-variant-numeric: tabular-nums; }
.holdings td:nth-child(-n+2) { text-align: left; }
.holdings td[colspan] { text-align: center; }
.holdings-tabs { margin-bottom: 12px; }
.holdings-tabs :deep([data-state="active"][role="tab"]) { background: #2563eb; color: #fff; }
article { background: var(--panel); border-radius: 12px; }
.light .summary article,
.light .home-watchlist {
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

}
@media(max-width: 480px) {
  .summary { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
.update-icon { display: flex; align-items: center; margin-top: 14px; color: var(--ink); }
.update-icon svg { width: 24px; height: 24px; }
.update-icon svg + svg { margin-left: -3px; transform: translateY(3px); }
.update-card button { text-align: left; width: 100%; height: 100%; }
.update-options { display: grid; gap: 10px; }
.update-options :deep(.el-button) { margin: 0; justify-content: flex-start; height: 44px; }
.trade-search { position: fixed; inset: 0; z-index: 2100; background: rgb(0 0 0 / 25%); padding-top: 18px; }
.trade-search :deep(.search) { position: relative; inset: auto; width: min(84%, 860px); margin-inline: auto; }
.trade-search :deep(.results) { height: min(64dvh, 600px); }
.close-trade-search { position: absolute; right: 2%; top: 18px; z-index: 6; background: var(--panel); color: var(--ink); border-radius: 50%; width: 32px; height: 32px; font-size: 22px; }
.summary .cash-card { padding: 0; }
.cash-card > button { padding: 18px; width: 100%; height: 100%; min-height: inherit; text-align: left; border-radius: inherit; }
.cash-card > button:hover { background: var(--hover); }
.cash-dialog { width: min(400px, 92vw); border: 1px solid var(--line); border-radius: 16px; padding: 22px; color: var(--ink); background: var(--panel); }
.cash-dialog::backdrop { background: rgb(0 0 0 / 40%); }
.cash-dialog h2 { padding: 0; border: 0; margin-bottom: 18px; }
.cash-dialog input { margin-top: 8px; padding: 9px 12px; background: var(--bg); color: var(--ink); border: 1px solid var(--line); }
.cash-dialog p { color: #d54359; }
.cash-actions { display: flex; justify-content: flex-end; gap: 10px; margin-top: 18px; }
.cash-actions button { padding: 8px 16px; border-radius: 20px; background: var(--hover); }
.cash-actions button[type=submit] { background: #087866; color: white; }
.sort-heading { display: inline-flex; align-items: center; gap: 5px; padding: 0; border: 0; background: transparent; color: inherit; font: inherit; cursor: pointer; }
.sort-heading:hover, th[aria-sort] .sort-heading { color: var(--ink); }
</style>
