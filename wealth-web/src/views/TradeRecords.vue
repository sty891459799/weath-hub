<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { toast } from 'vue-sonner'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import TradeDatePicker from '@/components/ui/TradeDatePicker.vue'
import SiteHeader from '../components/SiteHeader.vue'
import { pageStatements } from '../api/hsbcStatement'
import { useBeijingTheme } from '../useBeijingTheme'

const { dark, setTheme } = useBeijingTheme()
const filters = reactive({ symbol: '', side: '', from: '', to: '' })
const rows = ref([])
const loading = ref(true)
const failed = ref(false)
const invalidRange = computed(() => filters.from && filters.to && filters.from > filters.to)
const page = ref(1)
const total = ref(0)
const size = 20
const pageCount = computed(() => Math.max(1, Math.ceil(total.value / size)))
let activeFilters = { ...filters }
let pendingRequest
const dateTime = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai', dateStyle: 'short', timeStyle: 'medium',
})

const usd = new Intl.NumberFormat('en-US', {
  useGrouping: false, minimumFractionDigits: 2, maximumFractionDigits: 2,
})

function formatUsd(value) {
  if (value == null || value === '' || !Number.isFinite(Number(value))) return '—'
  return usd.format(value)
}

function importTime(value) {
  if (!value || !Number.isFinite(Date.parse(value))) return '—'
  return dateTime.format(new Date(value))
}

function reset() {
  Object.assign(filters, { symbol: '', side: '', from: '', to: '' })
  applyFilters()
}

function applyFilters() {
  if (invalidRange.value) return
  activeFilters = { ...filters, symbol: filters.symbol.trim().toUpperCase() }
  page.value = 1
  loadRecords()
}

function goToPage(nextPage) {
  page.value = nextPage
  loadRecords()
}

async function loadRecords() {
  pendingRequest?.abort()
  const request = new AbortController()
  pendingRequest = request
  loading.value = true
  failed.value = false
  try {
    const result = await pageStatements({ ...activeFilters, page: page.value, size }, request.signal)
    if (request.signal.aborted) return
    total.value = result.total
    if (page.value > pageCount.value) {
      page.value = pageCount.value
      await loadRecords()
      return
    }
    rows.value = result.items
  } catch (error) {
    if (request.signal.aborted) return
    failed.value = true
    toast.error(error.message)
  } finally {
    if (pendingRequest === request) loading.value = false
  }
}

onMounted(loadRecords)
onBeforeUnmount(() => pendingRequest?.abort())
</script>

<template>
  <div class="records-page" :class="{ dark }">
    <SiteHeader :dark="dark" @theme-change="setTheme" @brand-click="$router.push({ name: 'home' })" />
    <main>
      <h1>导入记录</h1>
      <form class="filters" aria-label="交易筛选" @submit.prevent="applyFilters">
        <div><Label for="record-symbol">股票代码</Label><Input id="record-symbol" v-model="filters.symbol" placeholder="例如 AAPL" /></div>
        <div>
          <Label for="record-side">交易方向</Label>
          <select id="record-side" v-model="filters.side">
            <option value="">全部</option>
            <option value="BUY">买入</option>
            <option value="SELL">卖出</option>
          </select>
        </div>
        <div><Label for="record-from">成交日期起</Label><TradeDatePicker id="record-from" v-model="filters.from" :dark="dark" /></div>
        <div><Label for="record-to">成交日期止</Label><TradeDatePicker id="record-to" v-model="filters.to" :dark="dark" /></div>
        <Button type="submit" class="filter-button" :disabled="Boolean(invalidRange)">筛选</Button>
        <Button type="button" class="reset-button" variant="outline" @click="reset">重置</Button>
      </form>
      <p v-if="invalidRange" role="status">开始日期不能晚于结束日期。</p>
      <p v-if="loading" role="status">正在加载导入记录…</p>
      <Button v-else-if="failed" variant="outline" @click="loadRecords">重新加载</Button>
      <div v-else class="records-table">
        <table aria-label="已导入交易">
          <thead><tr>
            <th>股票代码</th><th>交易方向</th><th>成交日期</th><th>股数</th>
            <th>单价（USD）</th><th>交收金额（USD）</th><th>导入时间（北京时间）</th>
          </tr></thead>
          <tbody>
            <tr v-for="row in rows" :key="row.sourceRef">
              <td>{{ row.symbol }}</td><td>{{ row.side === 'BUY' ? '买入' : '卖出' }}</td>
              <td>{{ row.tradeDate }}</td><td>{{ row.quantity }}</td><td>{{ formatUsd(row.price) }}</td>
              <td>{{ formatUsd(row.settlementAmount) }}</td><td>{{ importTime(row.importedAt) }}</td>
            </tr>
            <tr v-if="!rows.length"><td colspan="7">没有符合条件的记录</td></tr>
          </tbody>
        </table>
        <nav v-if="total" class="pagination" aria-label="导入记录分页">
          <span>共 {{ total }} 笔 · 第 {{ page }} / {{ pageCount }} 页</span>
          <Button variant="outline" :disabled="page <= 1" @click="goToPage(page - 1)">上一页</Button>
          <Button variant="outline" :disabled="page >= pageCount" @click="goToPage(page + 1)">下一页</Button>
        </nav>
      </div>
    </main>
  </div>
</template>

<style scoped>
.records-page { --bg: #f5f8fb; --panel: #fff; --ink: #182438; --line: #d7e1ec; min-height: 100vh; background: var(--bg); color: var(--ink); }
.records-page.dark { --bg: #0b111a; --panel: #151f30; --ink: #edf4ff; --line: #334359; }
main { width: min(1180px, 94%); margin-inline: auto; padding-block: 32px; }
h1 { margin: 0 0 24px; }
.filters { display: grid; grid-template-columns: repeat(auto-fit, minmax(145px, 1fr)); gap: 16px; align-items: end; margin-bottom: 24px; }
.filters > div { display: grid; gap: 8px; min-width: 0; }
.filter-button { background: #2563eb; border-color: #2563eb; color: #fff; }
.filter-button:hover:not(:disabled) { background: #1d4ed8; border-color: #1d4ed8; }
.reset-button { background: var(--panel); border-color: #2563eb; color: #1d4ed8; }
.reset-button:hover:not(:disabled) { background: #eff6ff; color: #1d4ed8; }
.dark .reset-button { border-color: #60a5fa; color: #93c5fd; }
.dark .reset-button:hover:not(:disabled) { background: #1e3a5f; color: #bfdbfe; }
select { min-height: 36px; border: 1px solid var(--line); border-radius: 6px; padding-inline: 10px; background: var(--panel); color: var(--ink); }
.records-table { overflow-x: auto; border: 1px solid var(--line); border-radius: 10px; background: var(--panel); }
table { width: 100%; border-collapse: collapse; text-align: left; white-space: nowrap; }
th, td { padding: 12px 16px; border-bottom: 1px solid var(--line); }
tbody tr:last-child td { border-bottom: 0; }
.pagination { display: flex; align-items: center; justify-content: flex-end; gap: 10px; padding: 12px 16px; flex-wrap: wrap; }
</style>
