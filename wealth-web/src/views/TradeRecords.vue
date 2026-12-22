<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { toast } from 'vue-sonner'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import TradeDatePicker from '@/components/ui/TradeDatePicker.vue'
import SiteHeader from '../components/SiteHeader.vue'
import { listStatements } from '../api/hsbcStatement'
import { useBeijingTheme } from '../useBeijingTheme'

const { dark, setTheme } = useBeijingTheme()
const filters = reactive({ symbol: '', side: '', from: '', to: '' })
const rows = ref([])
const loading = ref(true)
const failed = ref(false)
const invalidRange = computed(() => filters.from && filters.to && filters.from > filters.to)
const filtered = computed(() => {
  const symbol = filters.symbol.trim().toUpperCase()
  if (invalidRange.value) return []
  return rows.value.filter(row =>
    row.symbol.includes(symbol) &&
    (!filters.side || row.side === filters.side) &&
    (!filters.from || row.tradeDate >= filters.from) &&
    (!filters.to || row.tradeDate <= filters.to))
})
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
}

async function loadRecords() {
  loading.value = true
  failed.value = false
  try {
    rows.value = await listStatements()
  } catch (error) {
    failed.value = true
    toast.error(error.message)
  } finally {
    loading.value = false
  }
}

onMounted(loadRecords)
</script>

<template>
  <div class="records-page" :class="{ dark }">
    <SiteHeader :dark="dark" @theme-change="setTheme" @brand-click="$router.push({ name: 'home' })" />
    <main>
      <h1>导入记录</h1>
      <div class="filters" aria-label="交易筛选">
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
        <Button variant="outline" @click="reset">重置</Button>
      </div>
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
            <tr v-for="row in filtered" :key="row.sourceRef">
              <td>{{ row.symbol }}</td><td>{{ row.side === 'BUY' ? '买入' : '卖出' }}</td>
              <td>{{ row.tradeDate }}</td><td>{{ row.quantity }}</td><td>{{ formatUsd(row.price) }}</td>
              <td>{{ formatUsd(row.settlementAmount) }}</td><td>{{ importTime(row.importedAt) }}</td>
            </tr>
            <tr v-if="!filtered.length"><td colspan="7">没有符合条件的记录</td></tr>
          </tbody>
        </table>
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
select { min-height: 36px; border: 1px solid var(--line); border-radius: 6px; padding-inline: 10px; background: var(--panel); color: var(--ink); }
.records-table { overflow-x: auto; border: 1px solid var(--line); border-radius: 10px; background: var(--panel); }
table { width: 100%; border-collapse: collapse; text-align: left; white-space: nowrap; }
th, td { padding: 12px 16px; border-bottom: 1px solid var(--line); }
tbody tr:last-child td { border-bottom: 0; }
</style>
