<script setup>
import { computed, ref, watch } from 'vue'
import { useToast } from '@nuxt/ui/composables'
import { useRoute, useRouter } from 'vue-router'
import StockLogo from '../components/StockLogo.vue'
import SiteHeader from '../components/SiteHeader.vue'
import { measure, signed } from '../components/chartData'
import Watchlist from '../components/Watchlist.vue'
import StockChart from '../components/StockChart.vue'
import { useHistory } from '../api/useHistory'
import { listStockHoldings, listStockTrades } from '../api/hsbcStatement'
import { useBeijingTheme } from '../useBeijingTheme'

const toast = useToast()
const route = useRoute()
const router = useRouter()
function selectWatchlistStock([symbol, name]) {
  return router.push({ name: 'market-detail', params: { type: 'stock', symbol }, query: { name } })
}
const { dark, setTheme } = useBeijingTheme()
const symbol = computed(() => String(route.params.symbol ?? ''))
const isStock = computed(() => route.params.type === 'stock')
const trades = ref([])
const holding = ref(null)
watch([symbol, isStock], async ([code, stock], _, onCleanup) => {
  trades.value = []
  holding.value = null
  if (!stock || !code) return
  const request = new AbortController()
  onCleanup(() => request.abort())
  try {
    const rows = await listStockTrades(code, request.signal)
    if (!request.signal.aborted) trades.value = rows.map(row => ({ ...row, date: row.tradeDate }))
  } catch (error) {
    if (!request.signal.aborted) toast.add({ title: '个人交易标记加载失败。' + error.message, color: 'error' })
  }
  if (request.signal.aborted || !trades.value.length) return
  try {
    const holdings = await listStockHoldings(request.signal)
    if (!request.signal.aborted) holding.value = holdings.find(row => row.symbol === code) ?? null
  } catch {
    // The trade list remains available when holdings cannot be loaded.
  }
}, { immediate: true })
const category = computed(() => ({ stock: '股票', index: '指数', fund: '基金' })[route.params.type])
const name = computed(() => typeof route.query.name === 'string' && route.query.name.trim()
  ? route.query.name : symbol.value)
const last = computed(() => history.value.at(-1))
const { history, status, loading } = useHistory(symbol, () => route.params.type === 'index')
const fund = computed(() => symbol.value.endsWith('.FUND'))
const daily = computed(() => history.value.length > 1 ? measure(history.value.at(-2), last.value) : null)
</script>

<template>
  <div class="detail" :class="{ light: !dark }" :aria-busy="loading">
    <SiteHeader :dark="dark" @theme-change="setTheme" @brand-click="router.push({ name: 'home' })" />
    <main>
      <section class="chart-column">
        <nav class="breadcrumbs" aria-label="面包屑">
          <ol>
            <li><RouterLink :to="{ name: 'home' }">投资组合</RouterLink></li>
            <li><span aria-hidden="true">/</span>{{ category }}</li>
            <li aria-current="page"><span aria-hidden="true">/</span>{{ symbol }}</li>
          </ol>
        </nav>
        <header>
          <StockLogo v-if="!fund && route.params.type !== 'index'" :symbol="symbol" />
          <div>
            <h1>{{ name }}</h1>
            <span v-if="name !== symbol" class="ticker">{{ symbol }}</span>
            <div v-if="last" class="value">
              {{ Number(last.value).toFixed(fund ? 4 : 2) }}
              <small>{{ fund ? '净值' : 'USD' }}</small>
              <strong v-if="daily && daily.rate !== null" :class="{ loss: daily.change < 0 }">
                {{ signed(daily.change, fund ? 4 : 2) }}　{{ signed(daily.rate) }}%
              </strong>
            </div>
            <div v-if="!loading" class="muted" role="status">{{ status }}</div>
          </div>
        </header>
        <StockChart v-if="history.length" :key="symbol" :symbol="symbol" :rows="history" :trades="trades"
          :holding="holding" :line="isStock" :light="!dark" />
      </section>
      <Watchlist class="detail-watchlist" :symbol="symbol" @select="selectWatchlistStock" />
    </main>
    <div v-if="loading" class="market-loading" role="status">
      <span class="loading-spinner" aria-hidden="true"></span>
      正在加载行情…
    </div>
  </div>
</template>

<style scoped>
.market-loading { position: fixed; inset: 0; z-index: 80; display: grid; place-content: center; justify-items: center; gap: 12px; background: rgba(3, 5, 7, .78); color: #e9f5ff; backdrop-filter: blur(3px); }
.loading-spinner { width: 32px; height: 32px; border: 3px solid #42dfb84d; border-top-color: #42dfb8; border-radius: 50%; animation: market-spin .8s linear infinite; }
@keyframes market-spin { to { transform: rotate(360deg); } }
@media (prefers-reduced-motion: reduce) { .loading-spinner { animation: none; } }
.detail { --bg: #030507; --ink: #f6f8fb; --muted: #98a6bb; --panel: #182231; --hover: #243349; --line: #243041; --trend: #20d5a5; background: var(--bg); color: var(--ink); min-height: 100vh; }
.light { --bg: #fff; --ink: #101824; --muted: #566579; --panel: #e2eaf2; --hover: #d7e2f0; --line: #dbe3eb; --trend: #008264; }
main { margin-inline: calc(3% + clamp(10px, 1.92vw, 20px)) clamp(16px, 2.4vw, 56px); padding: 40px 0; display: grid; grid-template-columns: minmax(0, 1fr) clamp(280px, 21vw, 390px); gap: clamp(20px, 3vw, 64px); }
.chart-column { min-width: 0; }
@media (min-width: 861px) {
  .detail { display: flex; flex-direction: column; min-height: max(500px, 100dvh); height: max(500px, 100dvh); }
  .detail > :first-child { flex: none; }
  main { box-sizing: border-box; flex: 1; min-height: 360px; margin-block: 0; padding-block: clamp(16px, 3vh, 40px); }
  .chart-column { display: flex; flex-direction: column; min-height: 0; }
  .chart-column > header { flex: none; }
  .chart-column :deep(.market-chart:not(.full)) {
    display: flex; flex-direction: column; flex: 1; min-height: 0; margin-block: 0; overflow-y: auto;
  }
  .chart-column :deep(.market-chart:not(.full) .plot) { flex: 1; min-height: 180px; height: auto; }
  .chart-column :deep(.market-chart:not(.full) > :not(.plot)) { flex-shrink: 0; }
  .detail-watchlist { align-self: stretch; min-height: 0; overflow-y: auto; }
  .detail-watchlist :deep(h2) { position: sticky; top: 0; z-index: 1; background: var(--panel); }
}
@media (max-width: 860px) {
  main { grid-template-columns: minmax(0, 1fr); }
}
.breadcrumbs { margin: 0; font-size: 16px; color: var(--muted); }
.breadcrumbs ol { display: flex; flex-wrap: wrap; align-items: center; gap: 6px 12px; list-style: none; margin: 0; padding: 0; }
.breadcrumbs li { display: flex; align-items: center; gap: 12px; overflow-wrap: anywhere; }
.breadcrumbs li span { opacity: .6; }
.breadcrumbs a { color: inherit; text-decoration: none; border-radius: 4px; }
.breadcrumbs a:hover, .breadcrumbs a:focus-visible { color: var(--ink); text-decoration: underline; text-underline-offset: 4px; }
.breadcrumbs [aria-current] { color: var(--ink); font-weight: 600; }
.chart-column > header { display: flex; align-items: center; gap: clamp(14px, 2vw, 30px); margin: 30px 0; --logo-size: clamp(70px, 12vw, 146px); }
h1 { font-size: clamp(22px, 3vw, 38px); margin: 0 0 8px; overflow-wrap: anywhere; }
.ticker { padding: 2px 8px; background: var(--panel); border-radius: 6px; font-size: 13px; }
.muted { color: var(--muted); font-size: 14px; }
.value { display: flex; gap: 10px; align-items: baseline; flex-wrap: wrap; font-size: clamp(26px, 4vw, 42px); margin: 12px 0 5px; font-weight: 700; }
small { font-size: 15px; }
strong { font-size: clamp(16px, 2vw, 21px); color: var(--trend); }
.loss { color: #f44b60; }
</style>
