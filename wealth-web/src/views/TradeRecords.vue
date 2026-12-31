<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useToast } from '@nuxt/ui/composables'
import TradeDatePicker from '@/components/TradeDatePicker.vue'
import SiteHeader from '../components/SiteHeader.vue'
import { deleteManualTrade, pageStatements } from '../api/hsbcStatement'
import { useBeijingTheme } from '../useBeijingTheme'

const { dark, setTheme } = useBeijingTheme()
const toast = useToast()
const siteHeader = ref()
const sideItems = [
  { label: '全部', value: 'ALL' },
  { label: '买入', value: 'BUY' },
  { label: '卖出', value: 'SELL' },
]
const recordColumns = [
  { accessorKey: 'symbol', header: '股票代码' },
  { accessorKey: 'side', header: '交易方向' },
  { id: 'source', header: '导入方式' },
  { accessorKey: 'tradeDate', header: '成交日期' },
  { accessorKey: 'quantity', header: '股数' },
  { accessorKey: 'price', header: '单价（USD）' },
  { accessorKey: 'settlementAmount', header: '交收金额（USD）' },
  { accessorKey: 'importedAt', header: '导入时间（北京时间）' },
  { id: 'actions', header: '操作' },
]
const deleteTarget = ref(null)
const deleting = ref(false)

function setDeleteOpen(row, open) {
  if (deleting.value || row.importSource !== 'MANUAL') return
  if (open) deleteTarget.value = row
  else if (deleteTarget.value?.sourceRef === row.sourceRef) deleteTarget.value = null
}

async function confirmDelete() {
  if (!deleteTarget.value || deleting.value) return
  deleting.value = true
  try {
    await deleteManualTrade(deleteTarget.value.sourceRef)
    deleteTarget.value = null
    toast.add({ title: '手工交易已删除', color: 'success' })
    await loadRecords()
  } catch (error) {
    toast.add({ title: error.response?.status === 404 ? '这笔记录已不存在或不支持删除。' : error.message, color: 'error' })
  } finally {
    deleting.value = false
  }
}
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
    toast.add({ title: error.message, color: 'error' })
  } finally {
    if (pendingRequest === request) loading.value = false
  }
}

onMounted(loadRecords)
onBeforeUnmount(() => pendingRequest?.abort())
</script>

<template>
  <div class="records-page" :class="{ dark }">
    <SiteHeader ref="siteHeader" :dark="dark" @theme-change="setTheme" @brand-click="$router.push({ name: 'home' })" />
    <main>
      <div class="records-heading">
        <h1>导入记录</h1>
        <UButton type="button" icon="i-lucide-plus" @click="siteHeader?.openManualTradeSearch()">手工导入</UButton>
      </div>
      <form class="filters" aria-label="交易筛选" @submit.prevent="applyFilters">
        <div><label for="record-symbol">股票代码</label><UInput id="record-symbol" v-model="filters.symbol" placeholder="例如 AAPL" /></div>
        <div>
          <label for="record-side">交易方向</label>
          <USelect id="record-side" :items="sideItems" :model-value="filters.side || 'ALL'"
            @update:model-value="filters.side = $event === 'ALL' ? '' : $event" />
        </div>
        <div><label for="record-from">成交日期起</label><TradeDatePicker id="record-from" v-model="filters.from" /></div>
        <div><label for="record-to">成交日期止</label><TradeDatePicker id="record-to" v-model="filters.to" /></div>
        <UButton type="submit" class="filter-button justify-center" :disabled="Boolean(invalidRange)">筛选</UButton>
        <UButton type="button" class="reset-button justify-center" variant="outline" @click="reset">重置</UButton>
      </form>
      <p v-if="invalidRange" role="status">开始日期不能晚于结束日期。</p>
      <p v-if="loading" role="status">正在加载导入记录…</p>
      <UButton v-else-if="failed" variant="outline" @click="loadRecords">重新加载</UButton>
      <div v-else class="records-table">
        <UTable :columns="recordColumns" :data="rows" empty="没有符合条件的记录" aria-label="已导入交易"
          :ui="{ td: 'text-black! dark:text-slate-100!' }">
          <template #side-cell="{ row }">
            <UBadge variant="soft" :color="row.original.side === 'BUY' ? 'error' : 'primary'">
              {{ row.original.side === 'BUY' ? '买入' : '卖出' }}
            </UBadge>
          </template>
          <template #source-cell="{ row }">
            <UBadge variant="soft" :color="row.original.importSource === 'MANUAL' ? 'primary' : 'neutral'">
              {{ { MANUAL: '手工录入', PDF: 'PDF 导入' }[row.original.importSource] ?? '—' }}
            </UBadge>
          </template>
          <template #price-cell="{ row }">{{ formatUsd(row.original.price) }}</template>
          <template #settlementAmount-cell="{ row }">{{ formatUsd(row.original.settlementAmount) }}</template>
          <template #importedAt-cell="{ row }">{{ importTime(row.original.importedAt) }}</template>
          <template #actions-cell="{ row }">
            <UPopover v-if="row.original.importSource === 'MANUAL'"
              :open="deleteTarget?.sourceRef === row.original.sourceRef"
              :content="{ align: 'end' }"
              @update:open="setDeleteOpen(row.original, $event)">
              <UButton color="error" variant="ghost" size="sm" icon="i-lucide-trash-2" :disabled="deleting">删除</UButton>
              <template #content>
                <div class="space-y-2 p-3">
                  <p class="text-sm">删除这笔交易？</p>
                  <div class="flex gap-2">
                    <UButton color="neutral" variant="outline" size="sm" :disabled="deleting" @click="deleteTarget = null">取消</UButton>
                    <UButton color="error" size="sm" :loading="deleting" @click="confirmDelete">删除</UButton>
                  </div>
                </div>
              </template>
            </UPopover>
          </template>
        </UTable>
        <nav v-if="total" class="pagination" aria-label="导入记录分页">
          <span>共 {{ total }} 笔 · 第 {{ page }} / {{ pageCount }} 页</span>
          <UPagination :page="page" :total="total" :items-per-page="size" @update:page="goToPage" />
        </nav>
      </div>
    </main>
  </div>
</template>

<style scoped>
.records-page { --bg: #f5f8fb; --panel: #fff; --ink: #182438; --line: #d7e1ec; min-height: 100vh; background: var(--bg); color: var(--ink); }
.records-page.dark { --bg: #0b111a; --panel: #151f30; --ink: #edf4ff; --line: #334359; }
main { width: min(1180px, 94%); margin-inline: auto; padding-block: 32px; }
.records-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 24px; }
h1 { margin: 0; font-size: clamp(24px, 3vw, 34px); font-weight: 700; letter-spacing: -.025em; }
.filters { display: grid; grid-template-columns: repeat(auto-fit, minmax(145px, 1fr)); gap: 16px; align-items: end; margin-bottom: 24px; }
.filters > div { display: grid; gap: 8px; min-width: 0; }
.filter-button { background: #2563eb; border-color: #2563eb; color: #fff; }
.filter-button:hover:not(:disabled) { background: #1d4ed8; border-color: #1d4ed8; }
.reset-button { background: var(--panel); border-color: #2563eb; color: #1d4ed8; }
.reset-button:hover:not(:disabled) { background: #eff6ff; color: #1d4ed8; }
.dark .reset-button { border-color: #60a5fa; color: #93c5fd; }
.dark .reset-button:hover:not(:disabled) { background: #1e3a5f; color: #bfdbfe; }
.records-table { overflow-x: auto; border: 1px solid var(--line); border-radius: 10px; background: var(--panel); }
.pagination { display: flex; align-items: center; justify-content: flex-end; gap: 10px; padding: 12px 16px; flex-wrap: wrap; }
</style>
