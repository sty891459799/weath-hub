<script setup>
import { useAppToast } from '../useAppToast'

import { computed, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import { useRouter } from 'vue-router'

import { useBeijingTheme } from '../useBeijingTheme'
import { dividendCurrency, formatCurrency } from '../currencyPreferences'
import SiteHeader from '../components/SiteHeader.vue'
import Watchlist from '../components/Watchlist.vue'
import PortfolioHistoryChart from '../components/PortfolioHistoryChart.vue'

import { Eye as View, EyeOff as Hide, TrendingUp as TrendCharts } from 'lucide-vue-next'

import http from '../api/http'

const toast = useAppToast()
const pnlTooltipUi = { content: 'z-50 h-auto max-w-[min(20rem,calc(100vw-2rem))] rounded-lg bg-default px-3 py-2 text-left text-highlighted border border-accented ring-0 shadow-md', text: 'overflow-visible whitespace-normal leading-relaxed' }
const modalUi = {
  content: 'z-40 max-w-sm ring-accented',
  overlay: 'z-30 bg-[color:var(--market-search-overlay)]',
}
const holdingRows = ref([])
const dailyPnl = ref(null)
const holdingLoading = ref(true)
const holdingError = ref(false)
const quotes = ref({})
const names = ref({})
const request = new AbortController()
const openHoldings = computed(() => holdingRows.value.filter(row => row.quantity !== 0))
const holdingsTab = ref('open')
const holdingsTabs = computed(() => [
  { label: '当前持仓（' + openHoldings.value.length + '）', value: 'open' },
  { label: '清仓股票列表（' + closedHoldings.value.length + '）', value: 'closed' },
])
const closedHoldings = computed(() => holdingRows.value.filter(row => row.quantity === 0))
const visibleHoldings = computed(() => holdingsTab.value === 'open' ? openHoldings.value : closedHoldings.value)
const holdingColumns = [
  { id: 'symbol', label: '代码' }, { id: 'name', label: '名称' },
  { id: 'change', label: '变动' },
  { id: 'quantity', label: '持有数量', value: row => row.quantity },
  { id: 'close', label: '收盘价', value: row => quotes.value[row.symbol]?.close },
  { id: 'averageCost', label: '平均成本价', value: row => row.averageCost },
  { id: 'realized', label: '已实现盈亏', value: row => row.realizedPnl },
  { id: 'unrealizedRate', label: '未实现盈亏百分比', value: unrealizedRate },
  { id: 'profit', label: '交易总盈亏', value: profit },
  { id: 'weight', label: '持仓占比', value: weightOf },
]
const holdingSort = shallowRef({ column: null, descending: true })
const closedHiddenColumns = new Set(['change', 'close', 'unrealizedRate', 'weight'])
const closedColumns = holdingColumns.filter(column => !closedHiddenColumns.has(column.id)).flatMap(column => {
  if (column.id === 'quantity') return [{ id: column.id, label: '累计卖出股数', value: row => row.soldQuantity }]
  if (column.id === 'averageCost') return [
    { id: 'averageBuyPrice', label: '平均买入价', value: row => row.averageBuyPrice },
    { id: column.id, label: '平均卖出价', value: row => row.averageSalePrice },
  ]
  return [column]
})
const visibleColumns = computed(() => holdingsTab.value === 'closed' ? closedColumns : holdingColumns)
const tableColumns = computed(() => visibleColumns.value.map(({ id, label }) => ({ id, header: label })))
const headerSlot = column => column.id + '-header'
const sortedHoldings = computed(() => {
  const { column, descending } = holdingSort.value
  if (!visibleColumns.value.includes(column)) return visibleHoldings.value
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
  const current = holdingSort.value
  if (current.column === column && !current.descending) {
    holdingSort.value = { column: null, descending: true }
    return
  }
  holdingSort.value = { column, descending: current.column !== column }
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

function pnlColor(value) {
  if (value > 0) return 'text-red-700 dark:text-red-400'
  if (value < 0) return 'text-green-700 dark:text-green-400'
}

function unrealizedRate(row) {
  const value = valueOf(row)
  const cost = Number(row.cost)
  if (!(row.quantity > 0) || !Number.isFinite(value) || !Number.isFinite(cost) || cost <= 0) return null
  return (value - cost) / cost
}

function formatUnrealizedRate(row) {
  const rate = unrealizedRate(row)
  return rate == null ? '—' : accountPnlPercent.format(rate)
}

const accountUnrealized = computed(() => {
  if (marketValue.value == null) return null
  let cost = 0
  for (const row of openHoldings.value) {
    if (row.cost == null || !Number.isFinite(Number(row.cost))) return null
    cost += Number(row.cost)
  }
  const amount = marketValue.value - cost
  return { amount, rate: cost > 0 ? amount / cost : null }
})
const accountPnl = computed(() => accountUnrealized.value?.amount ?? null)
const cumulativeTradingPnl = computed(() => {
  if (!holdingRows.value.length) return null
  let total = openHoldings.value.length ? accountPnl.value : 0
  if (total == null) return null
  for (const row of holdingRows.value) {
    if (row.realizedPnl == null || !Number.isFinite(Number(row.realizedPnl))) return null
    total += Number(row.realizedPnl)
  }
  return total
})
const hoveredPortfolioPoint = shallowRef(null)
const portfolioDateFormat = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' })
const displayedMarketDate = computed(() => hoveredPortfolioPoint.value?.date ?? portfolioDateFormat.format(new Date()))
const displayedMarketValue = computed(() => hoveredPortfolioPoint.value
  ? hoveredPortfolioPoint.value.marketValue : marketValue.value)
const displayedTradingPnl = computed(() => hoveredPortfolioPoint.value
  ? hoveredPortfolioPoint.value.tradingPnl : cumulativeTradingPnl.value)
const accountPnlPercent = new Intl.NumberFormat('zh-CN', {
  style: 'percent', minimumFractionDigits: 2, maximumFractionDigits: 2, signDisplay: 'exceptZero',
})

function quoteChange(symbol) {
  const change = quotes.value[symbol]?.change
  return change == null ? '—' : (change * 100).toFixed(2) + '%'
}

async function loadHoldings() {
  try {
    const snapshot = await http.get('/trades/hsbc/holdings/snapshot', { signal: request.signal })
    if (request.signal.aborted) return
    holdingRows.value = snapshot.holdings
    dailyPnl.value = snapshot.dailyPnl ?? null
    names.value = snapshot.names ?? {}
    quotes.value = Object.fromEntries(snapshot.holdings.flatMap(({ symbol }) => {
      const quote = snapshot.quotes[symbol] ?? quotes.value[symbol]
      return quote ? [[symbol, quote]] : []
    }))
  } catch (error) {
    if (!request.signal.aborted) {
      holdingError.value = true
      toast.add({ title: error.message, color: 'error' })
    }
  } finally {
    holdingLoading.value = false
  }
}

onMounted(loadHoldings)
onBeforeUnmount(() => request.abort())
const siteHeader = ref()
const pendingSearch = ref(false)
function chooseStock() {
  pendingSearch.value = true
  updateOpen.value = false
}
function afterUpdateClosed() {
  if (!pendingSearch.value) return
  pendingSearch.value = false
  siteHeader.value?.openManualTradeSearch()
}
const updateOpen = ref(false)
const { dark, setTheme } = useBeijingTheme()
const amountVisibilityKey = 'wealthhub.home.amount-hidden'
const hidden = ref(sessionStorage.getItem(amountVisibilityKey) === 'true')

function toggleAmountVisibility() {
  hidden.value = !hidden.value
  sessionStorage.setItem(amountVisibilityKey, String(hidden.value))
}
const cash = ref(null)
const cashOpen = ref(false)
const cashDraft = ref('')
const cashSaving = ref(false)
const cashEndpoint = '/asset-accounts/portfolio/cash-balance'
const cashFormat = new Intl.NumberFormat('en-US', {
  style: 'currency', currency: 'USD',
})
onMounted(async () => {
  try {
    const { amount } = await http.get(cashEndpoint)
    cash.value = amount
  } catch {
    toast.add({ title: '现金余额读取失败，请刷新后重试。', color: 'error' })
  }
})
function openCash() {
  if (cash.value === null) return
  cashDraft.value = cash.value
  cashOpen.value = true
}
async function saveCash() {
  if (cashSaving.value) return
  const input = String(cashDraft.value).trim()
  cashSaving.value = true
  try {
    const { amount } = await http.put(cashEndpoint, { amount: input })
    cash.value = amount
    cashOpen.value = false
  } catch {
    toast.add({ title: '现金余额保存失败，请重试。', color: 'error' })
  } finally {
    cashSaving.value = false
  }
}

const title = ref('投资组合')
const tabs = ['投资组合','股息']
const portfolioTabs = tabs.map(value => ({ label: value, value }))
const tabsUi = { indicator: 'bg-[#287dfa]', trigger: 'data-[state=active]:text-white' }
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
    <SiteHeader ref="siteHeader" :dark="dark" @theme-change="setTheme" @brand-click="selectTab(tabs[0])" />
    <UModal v-model:open="updateOpen" @after:leave="afterUpdateClosed" title="导入交易" :ui="modalUi">
      <template #body>
        <div class="update-options">
          <UButton variant="soft" :to="{ name: 'trade-import' }">上传汇丰 PDF</UButton>
          <UButton variant="ghost" @click="chooseStock">手动录入</UButton>
        </div>
      </template>
    </UModal>
    <UModal v-model:open="cashOpen" title="现金余额" :ui="modalUi">
      <template #body>
      <form @submit.prevent="saveCash">
        <UFormField label="金额（USD）">
          <UInput v-model="cashDraft" inputmode="decimal" autofocus class="w-full" />
        </UFormField>
        <div class="cash-actions">
          <UButton type="button" color="neutral" variant="outline" :disabled="cashSaving" @click="cashOpen = false">取消</UButton>
          <UButton type="submit" :loading="cashSaving">确认</UButton>
        </div>
      </form>
      </template>
    </UModal>
    <main :class="{ 'portfolio-layout': title === '投资组合' }">
      <section class="portfolio-overview">
        <h1>{{ title }}</h1>
        <div class="portfolio-overview-content">
        <UTabs :model-value="title" :items="portfolioTabs" :content="false" class="w-fit"
          :ui="tabsUi"
          aria-label="投资组合视图" @update:model-value="selectTab" />
        <div class="balance">
          <span class="balance-amount">
            <span :class="{ 'balance-value--hidden': hidden }">{{ title === '股息' ? formatCurrency(0, dividendCurrency) : money(displayedMarketValue) }}</span>
            <span class="balance-mask" :class="{ 'balance-value--hidden': !hidden }">金额已隐藏</span>
          </span>
          <button :aria-label="hidden ? '显示金额' : '隐藏金额'" @click="toggleAmountVisibility"><component :is="hidden ? Hide : View" width="21" /></button>
          <time v-if="title === '投资组合'" class="text-lg font-semibold text-highlighted" :datetime="displayedMarketDate">
            {{ displayedMarketDate }}
          </time>
        </div>
        <p v-if="title === '股息'">累计股息 · 暂无分红数据</p>
        <p v-else-if="marketValue == null && openHoldings.length">部分持仓缺少估值数据</p>
        <p v-if="title === '投资组合'" class="account-pnl">
          <span class="inline-flex items-center gap-1">
            今日盈亏（USD）
            <UTooltip text="当日收盘持仓市值 − 前收盘持仓市值 + 当日卖出净收入 − 当日买入净支出。百分比为今日盈亏 ÷ 前收盘持仓市值。" :ui="pnlTooltipUi" :delay-duration="0" :content="{ side: 'top' }">
              <button type="button" class="pnl-help" aria-label="今日盈亏计算说明"><UIcon name="i-lucide-circle-help" aria-hidden="true" /></button>
            </UTooltip>
          </span>
          <strong :class="{ positive: !hidden && dailyPnl?.amount > 0, negative: !hidden && dailyPnl?.amount < 0 }">
            {{ hidden ? '••••••' : (dailyPnl?.amount > 0 ? '+' : '') + money(dailyPnl?.amount) }}
            <span v-if="!hidden && dailyPnl?.rate != null">（{{ accountPnlPercent.format(dailyPnl.rate) }}）</span>
          </strong>
          <small v-if="dailyPnl?.date">收盘 {{ dailyPnl.date }}</small>
        </p>
        <p v-if="title === '投资组合'" class="account-pnl">
          <span class="inline-flex items-center gap-1">
            持仓盈亏（USD）
            <UTooltip text="当前股票持仓市值 − 剩余持仓成本。百分比为持仓盈亏 ÷ 剩余持仓成本。" :ui="pnlTooltipUi" :delay-duration="0" :content="{ side: 'top' }">
              <button type="button" class="pnl-help" aria-label="持仓盈亏计算说明"><UIcon name="i-lucide-circle-help" aria-hidden="true" /></button>
            </UTooltip>
          </span>
          <strong :class="{ positive: !hidden && accountPnl > 0, negative: !hidden && accountPnl < 0 }">
            {{ hidden ? '••••••' : (accountPnl > 0 ? '+' : '') + money(accountPnl) }}
            <span v-if="!hidden && accountUnrealized?.rate != null">（{{ accountPnlPercent.format(accountUnrealized.rate) }}）</span>
          </strong>
          <small v-if="!hidden && accountPnl == null && holdingRows.length">缺少成本或收盘价</small>
        </p>
        <p v-if="title === '投资组合'" class="account-pnl">
          <span class="inline-flex items-center gap-1">
            累计交易盈亏（USD）
            <UTooltip text="持仓未实现盈亏 + 所有股票已实现盈亏（含已清仓股票），不含股息。悬停图表时显示对应日期的累计值。" :ui="pnlTooltipUi" :delay-duration="0" :content="{ side: 'top' }">
              <button type="button" class="pnl-help" aria-label="累计交易盈亏计算说明"><UIcon name="i-lucide-circle-help" aria-hidden="true" /></button>
            </UTooltip>
          </span>
          <strong :class="{ positive: !hidden && displayedTradingPnl > 0, negative: !hidden && displayedTradingPnl < 0 }">
            {{ hidden ? '••••••' : (displayedTradingPnl > 0 ? '+' : '') + money(displayedTradingPnl) }}
          </strong>
        </p>
        </div>
      </section>
      <PortfolioHistoryChart v-if="title === '投资组合'" class="home-chart" :dark="dark" :hidden="hidden"
          @hover-point="hoveredPortfolioPoint = $event" />
        <div v-if="title === '投资组合'" class="summary">
          <article>分析<TrendCharts class="card-icon" aria-hidden="true" /></article>
          <article>AI 投研<UIcon name="i-lucide-sparkles" class="card-icon" aria-hidden="true" /></article>
          <article>持仓简报<UIcon name="i-lucide-newspaper" class="card-icon" aria-hidden="true" /></article>
          <article class="cash-card"><button type="button" :disabled="cash === null" @click="openCash">现金<b>{{ hidden ? '••••' : cash === null ? '—' : cashFormat.format(cash) }}</b></button></article>
          <article class="goal">目标<UIcon name="i-lucide-target" class="card-icon" aria-hidden="true" /></article>
          <article class="update-card"><button type="button" @click="updateOpen = true">交易单录入<UIcon name="i-lucide-file-up" class="card-icon" aria-hidden="true" /></button></article>
          <article class="records-card">
            <UButton :to="{ name: 'trade-records' }" color="neutral" variant="ghost" class="records-link">
              导入记录
              <UIcon name="i-lucide-history" class="card-icon" aria-hidden="true" />
            </UButton>
          </article>
        </div>
      <div class="home-watchlist-slot">
        <Watchlist class="home-watchlist" @select="selectStock" />
      </div>
      <section v-if="title === '投资组合'" class="holdings" aria-labelledby="holdings-title">
        <h2 id="holdings-title">股票持仓</h2>
        <UTabs v-model="holdingsTab" :items="holdingsTabs" :content="false"
          :ui="{ ...tabsUi, trigger: tabsUi.trigger + ' h-8 items-center py-0', label: 'block leading-none translate-y-px' }"
          aria-label="股票列表" class="mb-4 w-fit" />
        <p v-if="holdingsTab === 'open' && marketValue == null && pricedMarketValue > 0">部分股票缺少估值，持仓占比按已有市值计算。</p>
        <UTable :data="sortedHoldings" :columns="tableColumns" :loading="holdingLoading"
          :empty="holdingError ? '持仓加载失败' : holdingsTab === 'closed' ? '暂无清仓股票' : '暂无录入的股票持仓'"
          aria-label="股票持仓" class="holdings-table"
          :ui="{ base: 'w-full min-w-max', th: 'whitespace-nowrap', td: 'text-black! dark:text-slate-100!' }">
          <template v-for="column in visibleColumns" :key="column.id" #[headerSlot(column)]>
            <UButton v-if="column.value" type="button" color="neutral" variant="ghost" size="xs"
              :aria-label="column.label + (holdingSort.column === column ? (holdingSort.descending ? '，已降序' : '，已升序') : '，排序')"
              @click="sortHoldings(column)" class="w-max max-w-none flex-nowrap whitespace-nowrap">
              <span class="shrink-0 whitespace-nowrap">{{ column.label }}</span>
              <UIcon
                :name="holdingSort.column === column ? (holdingSort.descending ? 'i-lucide-chevron-down' : 'i-lucide-chevron-up') : 'i-lucide-chevrons-up-down'"
                class="size-4 shrink-0" :class="holdingSort.column === column ? 'text-primary' : 'text-muted'"
                aria-hidden="true" />
            </UButton>
            <template v-else>{{ column.label }}</template>
          </template>
          <template #symbol-cell="{ row: { original: row } }">
            <RouterLink class="holding-link" :to="{ name: 'market-detail', params: { type: 'stock', symbol: row.symbol }, query: { name: names[row.symbol] || row.symbol } }">{{ row.symbol }}</RouterLink>
          </template>
          <template #name-cell="{ row: { original: row } }">{{ names[row.symbol] || row.symbol }}</template>
          <template #change-cell="{ row: { original: row } }">
            <span :class="pnlColor(quotes[row.symbol]?.change)">{{ quoteChange(row.symbol) }}</span>
          </template>
          <template #quantity-cell="{ row: { original: row } }">{{ (holdingsTab === 'closed' ? row.soldQuantity : row.quantity) ?? '—' }}</template>
          <template #close-cell="{ row: { original: row } }">
            {{ money(quotes[row.symbol]?.close) }}<small v-if="quotes[row.symbol]">{{ quotes[row.symbol].date }}</small>
          </template>
          <template #averageBuyPrice-cell="{ row: { original: row } }">{{ money(row.averageBuyPrice) }}</template>
          <template #averageCost-cell="{ row: { original: row } }">{{ money(holdingsTab === 'closed' ? row.averageSalePrice : row.averageCost) }}</template>
          <template #realized-cell="{ row: { original: row } }">
            <span :class="pnlColor(row.realizedPnl)">{{ money(row.realizedPnl) }}</span>
          </template>
          <template #unrealizedRate-cell="{ row: { original: row } }">
            <span :class="pnlColor(unrealizedRate(row))">{{ formatUnrealizedRate(row) }}</span>
          </template>
          <template #profit-cell="{ row: { original: row } }">
            <span :class="pnlColor(profit(row))">{{ money(profit(row)) }}</span>
          </template>
          <template #weight-cell="{ row: { original: row } }">{{ holdingWeight(row) }}</template>
        </UTable>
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
.balance button, .cash-card > button, .update-card > button { background: transparent; border: none; color: inherit; cursor: pointer; padding: 0; }
nav, .balance, h2 { display: flex; align-items: center; }

main { width: min(1480px,94%); margin: auto; padding: 3vh 0; display: grid; grid-template-columns: minmax(0,1fr) 306px; gap: clamp(24px, 4vw, 56px); }
h1,.balance { font-size: clamp(30px,3vw,40px); margin: 0 0 24px; font-weight: 700; letter-spacing: -1px; }
.balance { flex-wrap: wrap; gap: 6px 16px; margin: 5px 0 0; }
.balance-amount { display: inline-grid; white-space: nowrap; }
.balance-amount > span { grid-area: 1 / 1; }
.balance-mask { align-self: center; height: 16px; font-size: 0; background: radial-gradient(circle, currentColor 5.5px, transparent 6px) left center / 20px 16px space no-repeat; }
.balance-value--hidden { visibility: hidden; }
.balance button, p, small, article { color: var(--muted); }
.account-pnl { display: flex; flex-wrap: wrap; align-items: baseline; gap: 8px 12px; }
.pnl-help { display: inline-grid; place-items: center; width: 22px; height: 22px; border: 0; border-radius: 50%; background: transparent; color: var(--muted); cursor: help; font-size: 14px; }
.pnl-help:hover, .pnl-help:focus-visible { background: var(--hover); color: var(--ink); }
.account-pnl strong { color: var(--ink); font-variant-numeric: tabular-nums; }
.account-pnl .positive { color: var(--trend); }
.account-pnl .negative { color: #f87171; }
.light .account-pnl .negative { color: #b91c1c; }
polyline { fill: none; stroke: var(--trend); stroke-width: 2; }
.summary { display: grid; grid-template-columns: repeat(auto-fit, minmax(112px, 1fr)); gap: 12px; margin-top: 34px; }
.holdings { grid-column: 1 / -1; min-width: 0; }
.holdings h2 { padding: 0; margin-bottom: 12px; border: 0; font-size: 22px; }
.holdings-table { --symbol-column-width: 5.5rem; width: 100%; overflow-x: auto; border: 1px solid var(--line); border-radius: 12px; }
.holdings-table :deep(:is(th, td):nth-child(-n+2):not([colspan])) {
  position: sticky;
  z-index: 1;
  background: var(--bg);
}
.holdings-table :deep(:is(th, td):first-child:not([colspan])) {
  left: 0;
  width: var(--symbol-column-width);
  min-width: var(--symbol-column-width);
  max-width: var(--symbol-column-width);
  overflow-wrap: anywhere;
}
.holdings-table :deep(:is(th, td):nth-child(2)) {
  left: var(--symbol-column-width);
  max-width: clamp(8rem, 32vw, 18rem);
  overflow-wrap: anywhere;
  box-shadow: 1px 0 var(--line);
}
.holdings-table :deep(th), .holdings-table :deep(th button) { white-space: nowrap; }
.holdings-table :deep(th:not(:nth-child(-n+2))), .holdings-table :deep(td:not(:nth-child(-n+2))) { text-align: right; font-variant-numeric: tabular-nums; }
.holding-link { color: inherit; text-decoration: underline; text-underline-offset: .2em; }
.holding-link:hover { color: var(--ink); }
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
@media (min-width: 911px) {
  .portfolio-layout { row-gap: 0; }
  .portfolio-layout .portfolio-overview { display: contents; }
  .portfolio-layout .portfolio-overview > h1 { grid-column: 1; grid-row: 1; }
  .portfolio-layout .portfolio-overview-content { grid-column: 1; grid-row: 2; min-width: 0; }
  .portfolio-layout .home-chart { grid-column: 1; grid-row: 3; margin-bottom: 0; }
  .portfolio-layout .home-watchlist-slot { grid-column: 2; grid-row: 1 / 4; position: relative; min-width: 0; min-height: 0; }
  .portfolio-layout .home-watchlist { position: absolute; inset: 0; width: 100%; height: 100%; display: flex; flex-direction: column; border-radius: 12px; overflow: hidden; isolation: isolate; }
  .portfolio-layout .home-watchlist :deep(h2) { flex: none; background: var(--panel); border-radius: 11px 11px 0 0; }
  .portfolio-layout .home-watchlist :deep(.watchlist-rows) { flex: 1; min-height: 0; overflow-y: auto; border-radius: 0 0 11px 11px; }
  .portfolio-layout .summary { grid-column: 1 / -1; grid-row: 4; }
  .portfolio-layout .holdings { grid-row: 5; margin-top: clamp(24px, 4vw, 56px); }
}
@media(max-width: 910px) {
  main { grid-template-columns: 100%; gap: 32px; padding: 24px 0; }
  .summary { gap: 6px; }
  article { padding: 14px 8px; font-size: 12px; }
  b { font-size: 14px; }

}
@media(max-width: 480px) {
  .summary { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
.update-card button { text-align: left; width: 100%; height: 100%; }
.update-options { display: grid; gap: 10px; }
.update-options > * { margin: 0; justify-content: flex-start; height: 44px; }
.summary .cash-card { padding: 0; }
.summary .records-card { padding: 0; display: flex; }
.records-link { flex: 1; flex-direction: column; align-items: flex-start; justify-content: flex-start; gap: 0; padding: 18px; border-radius: inherit; color: inherit; font: inherit; }
.cash-card > button { padding: 18px; width: 100%; height: 100%; min-height: inherit; text-align: left; border-radius: inherit; }
.cash-card > button:hover { background: var(--hover); }
.cash-card b { color: #f87171; }
.light .cash-card b { color: #b91c1c; }
.cash-actions { display: flex; justify-content: flex-end; gap: 10px; margin-top: 18px; }
</style>
