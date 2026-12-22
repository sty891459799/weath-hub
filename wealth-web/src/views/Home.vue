<script setup>

import { ref, nextTick } from 'vue'
import { ElButton, ElDialog } from 'element-plus'
import 'element-plus/es/components/dialog/style/css'
import 'element-plus/es/components/button/style/css'
import { useRouter } from 'vue-router'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import '@/shadcn.css'

import { useBeijingTheme } from '../useBeijingTheme'
import { dividendCurrency, formatCurrency, portfolioCurrency } from '../currencyPreferences'
import SiteHeader from '../components/SiteHeader.vue'
import Watchlist from '../components/Watchlist.vue'

import { View, Hide, TrendCharts, Document, Search } from '@element-plus/icons-vue'

import MarketSearch from '../components/MarketSearch.vue'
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
const periods = ['近5条','近22条','近66条','近252条']
const period = ref(0)
const { dark, setTheme } = useBeijingTheme()
const hidden = ref(false)
const cash = ref(0)
const cashDialog = ref()
const cashDraft = ref('')
const cashError = ref('')
const cashFormat = new Intl.NumberFormat('en-HK', {
  style: 'currency', currency: 'HKD', currencyDisplay: 'narrowSymbol',
})
function openCash() {
  cashDraft.value = cash.value.toFixed(2)
  cashError.value = ''
  cashDialog.value.showModal()
}
function saveCash() {
  const input = String(cashDraft.value).trim()
  if (!/^\d{1,12}(?:\.\d{1,2})?$/.test(input)) {
    cashError.value = '请输入有效的港币金额，最多两位小数。'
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
  period.value = 0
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
        <Label for="cash-input">金额（HKD）</Label>
        <Input id="cash-input" v-model="cashDraft" inputmode="decimal" autofocus :aria-invalid="Boolean(cashError)" />
        <p v-if="cashError" role="alert">{{ cashError }}</p>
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
        <div class="balance">{{ hidden ? '••••••' : formatCurrency(0, title === '股息' ? dividendCurrency : portfolioCurrency) }}
          <button :aria-label="hidden ? '显示金额' : '隐藏金额'" @click="hidden = !hidden"><component :is="hidden ? Hide : View" width="21" /></button>
        </div>
        <p>{{ title === '股息' ? '累计股息' : '总资产' }} · 暂无{{ title === '股息' ? '分红' : '持仓' }}数据</p>
        <div class="chart">
          <svg viewBox="0 0 100 100" preserveAspectRatio="none" :aria-label="periods[period] + '走势'">
            <polyline points="0,50 100,50" vector-effect="non-scaling-stroke" />
          </svg>
          <small>{{ periods[period] }} · 暂无记录</small>
        </div>
        <nav class="ranges"><button v-for="(item,i) in periods" :key="item" :class="{ active: period === i }" @click="period = i">{{ item }}</button></nav>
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
nav, .balance, h2 { display: flex; align-items: center; }

main { width: min(1480px,94%); margin: auto; padding: 3vh 0; display: grid; grid-template-columns: minmax(0,1fr) 306px; gap: clamp(24px, 4vw, 56px); }
h1,.balance { font-size: clamp(30px,3vw,40px); margin: 0 0 24px; font-weight: 700; letter-spacing: -1px; }
nav button { padding: 9px 17px; border-radius: 7px; font-weight: bold; }
button.active,nav button:hover { background: var(--hover); color: var(--ink); }
.light .portfolio-tabs button[aria-pressed="false"]:is(:hover, :focus-visible) { background: #d2deec; color: #153d64; }
.portfolio-tabs button[aria-pressed="true"] { background: #2563eb; color: #fff; }
.portfolio-tabs button:focus-visible { outline: 2px solid #2563eb; outline-offset: 2px; }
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
  .ranges button { padding: 7px 5px; font-size: 12px; }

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
</style>
