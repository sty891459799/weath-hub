<script setup>
import { useAppToast } from '../useAppToast'
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import TradeDatePicker from '@/components/TradeDatePicker.vue'
import StockLogo from '../components/StockLogo.vue'
import { confirmStatements, readStatement, saveManualTrade } from '../api/hsbcStatement'
import { useBeijingTheme } from '../useBeijingTheme'

const toast = useAppToast()
const route = useRoute()
const router = useRouter()
const { dark } = useBeijingTheme()
const manual = computed(() => route.name === 'manual-trade')
const importSteps = [{ title: '上传', value: 'upload' }, { title: '预览', value: 'preview' }]
const previewColumns = [
  { accessorKey: 'symbol', header: '代码' },
  { accessorKey: 'side', header: '方向' },
  { accessorKey: 'tradeDate', header: '成交日期' },
  { accessorKey: 'quantity', header: '股数' },
  { accessorKey: 'price', header: '单价（USD）' },
  { accessorKey: 'settlementAmount', header: '交收金额' },
  { accessorKey: 'importStatus', header: '导入状态' },
]
let pendingManual
const form = reactive({ side: 'BUY', tradeDate: '', quantity: 1, price: '' })
const maxFiles = 20
const previewLabels = {
  NO_TRADES: '确认无可导入买卖',
  UNRECOGNIZED: '无法识别结单',
  PARTIAL: '买卖解析有失败',
  SUCCESS: '成功解析',
}
const batches = ref([])
const rows = computed(() => batches.value.flatMap(batch => batch.rows.filter(row => row.importStatus === 'READY')))
const hasConflicts = computed(() => batches.value.some(batch => batch.conflictRefs?.length))
const importStatuses = {
  READY: { label: '可导入', color: 'neutral' },
  DUPLICATE: { label: '已导入', color: 'neutral' },
  CONFLICT: { label: '流水号冲突', color: 'error' },
}
const busy = ref(false)
async function processFiles(files) {
  if (busy.value || !files.length) return
  if (files.length > maxFiles) {
    toast.add({ title: `一次最多选择 ${maxFiles} 份 PDF。`, color: 'error' })
    return
  }
  batches.value = []
  busy.value = true
  try {
    for (const file of files) {
      const batch = { name: file.name, rows: [], skipped: 0, status: '' }
      if (!/\.pdf$/i.test(file.name) || !file.size || file.size > 15 * 1024 * 1024) {
        batch.status = '请选择 15 MB 以内的非空 PDF 文件。'
      } else {
        try {
          Object.assign(batch, await readStatement(file))
          const duplicates = new Set(batch.duplicateRefs)
          const conflicts = new Set(batch.conflictRefs)
          batch.rows = batch.rows.map(row => ({
            ...row,
            importStatus: conflicts.has(row.sourceRef) ? 'CONFLICT' : duplicates.has(row.sourceRef) ? 'DUPLICATE' : 'READY',
          }))
        } catch (failure) {
          batch.status = failure.response?.status === 422 ? '无法读取该 PDF。' : failure.message
        }
      }
      batches.value.push(batch)
    }
  } finally {
    busy.value = false
  }
}


async function saveStatements() {
  if (busy.value || hasConflicts.value || !rows.value.length) return
  if (rows.value.length > 5000) {
    toast.add({ title: '一次最多保存 5000 笔交易，请分批上传。', color: 'error' })
    return
  }
  busy.value = true
  try {
    const result = await confirmStatements(rows.value.map(({ importStatus, ...row }) => row))
    toast.add({ title: '已保存 ' + result.inserted + ' 笔，跳过重复 ' + result.duplicates + ' 笔。', color: 'success' })
    batches.value = []
  } catch (failure) {
    toast.add({ title: failure.response?.status === 409 ? '同一流水号的交易内容不一致，请核对结单。' : failure.message, color: 'error' })
  } finally {
    busy.value = false
  }
}
async function submitManual() {
  if (busy.value) return
  const symbol = String(route.params.symbol ?? '')
  const { side, tradeDate } = form
  const quantity = Number(form.quantity)
  const price = String(form.price).trim()
  if (!/^[A-Z][A-Z0-9.]{0,15}$/.test(symbol) || !tradeDate || !Number.isInteger(quantity)
      || quantity <= 0 || quantity > 2147483647 || !/^\d{1,14}(?:\.\d{1,10})?$/.test(price) || Number(price) <= 0) {
    toast.add({ title: '请填写有效代码、日期、整数股数量和成交价格。', color: 'error' })
    return
  }
  const payload = { symbol, side, tradeDate, quantity, price }
  const fingerprint = JSON.stringify(payload)
  if (pendingManual?.fingerprint !== fingerprint) pendingManual = { fingerprint, requestId: crypto.randomUUID() }
  busy.value = true
  try {
    await saveManualTrade({ ...payload, requestId: pendingManual.requestId })
    toast.add({ title: '交易已保存，可在导入记录查看。', color: 'success' })
    await router.push({ name: 'trade-records' })
  } catch (error) {
    toast.add({ title: error.message, color: 'error' })
  } finally {
    busy.value = false
  }
}
function reset() { batches.value = [] }
</script>

<template>
  <div class="trade-import" :class="{ dark, 'manual-page': manual }">
    <header>
      <strong>{{ manual ? '手动录入' : '导入交易' }}</strong>
      <UStepper v-if="!manual" :items="importSteps" :model-value="batches.length ? 'preview' : 'upload'" disabled class="w-[min(410px,65%)]" />
      <RouterLink :to="{ name: 'home' }" aria-label="返回首页">×</RouterLink>
    </header>
    <main>
      <form v-if="manual" class="manual" novalidate @submit.prevent="submitManual">
        <div class="trade-heading">
          <StockLogo :symbol="route.params.symbol" />
          <div>
            <h1>{{ route.query.name || route.params.symbol }}</h1>
            <p>{{ route.params.symbol }} · USD</p>
          </div>
        </div>
        <div class="trade-side" role="group" aria-label="交易类型">
          <UButton type="button" class="buy-side justify-center" :aria-pressed="form.side === 'BUY'" @click="form.side = 'BUY'">＋ 买入</UButton>
          <UButton type="button" class="sell-side justify-center" :aria-pressed="form.side === 'SELL'" @click="form.side = 'SELL'">− 卖出</UButton>
        </div>
        <div class="trade-quantity">
          <label for="trade-quantity">成交股数</label>
          <UInput id="trade-quantity" v-model="form.quantity" type="number" min="1" step="1" />
        </div>
        <div class="trade-field">
          <label for="trade-price">成交单价</label>
          <div class="trade-price">
            <UInput id="trade-price" v-model="form.price" inputmode="decimal" />
            <span>USD</span>
          </div>
        </div>
        <div class="trade-field">
          <label for="trade-date">成交日期</label>
          <TradeDatePicker id="trade-date" v-model="form.tradeDate" />
        </div>
        <div class="manual-actions">
          <UButton type="submit" :loading="busy" class="justify-center">保存交易</UButton>
          <UButton :to="{ name: 'home' }" color="neutral" variant="soft">取消</UButton>
        </div>
        </form>
      <div v-else>
        <section v-if="batches.length">
          <div class="preview-heading">
            <h1>核对交易</h1>
            <UButton variant="outline" :disabled="busy" @click="reset">重新选择</UButton>
          </div>
          <details v-for="(batch, index) in batches" :key="index" open>
            <summary>
              {{ batch.name }} · {{ previewLabels[batch.status] ?? '上传未完成' }}
              <template v-if="previewLabels[batch.status]"> · {{ batch.rows.filter(row => row.importStatus === 'READY').length }} 笔可导入</template>
              <template v-if="batch.duplicateRefs?.length"> · {{ batch.duplicateRefs.length }} 笔已导入</template>
            </summary>
            <p v-if="batch.skipped">有 {{ batch.skipped }} 笔买卖未能解析，请核对原结单。</p>
            <p v-if="batch.unsupported">已跳过 {{ batch.unsupported }} 笔超出支持范围的买卖（如港币基金）。</p>
            <p v-if="batch.dividends || batch.fees || batch.otherNonTrades">
              非交易项（仅统计） · 股息 {{ batch.dividends }} 笔 · 费用 {{ batch.fees }} 笔 · 其他 {{ batch.otherNonTrades }} 笔
            </p>
            <p v-if="batch.status && !previewLabels[batch.status]">{{ batch.status }}</p>
            <UTable v-if="batch.rows.length" :data="batch.rows" :columns="previewColumns" class="max-h-[360px]" sticky>
              <template #side-cell="{ row }">{{ row.original.side === 'BUY' ? '买入' : '卖出' }}</template>
              <template #importStatus-cell="{ row }">
                <UBadge variant="soft" :color="importStatuses[row.original.importStatus].color">{{ importStatuses[row.original.importStatus].label }}</UBadge>
              </template>
            </UTable>
          </details>
          <div class="actions">
            <p v-if="hasConflicts" role="status">同一流水号的交易内容不一致，请核对后重新选择结单。</p>
            <UButton class="confirm-save" :disabled="busy || hasConflicts || !rows.length" @click="saveStatements">确认保存 {{ rows.length }} 笔</UButton>
          </div>
        </section>
        <section v-else class="upload">
          <h1>添加汇丰结单</h1>
          <p>一次最多选择 {{ maxFiles }} 份带文字层的 PDF，每份不超过 15 MB。</p>
          <UFileUpload multiple reset :preview="false" :disabled="busy" accept=".pdf"
            :label="busy ? '正在处理…' : '将汇丰 PDF 拖放到这里'"
            description="或点击此区域选择文件"
            class="mx-auto mt-8 max-w-3xl"
            :ui="{ base: 'min-h-64 border-2 border-dashed border-slate-300 dark:border-slate-600 hover:border-primary focus-visible:border-primary' }"
            @update:model-value="files => processFiles(files ?? [])">
            <template #leading>
              <span class="grid size-16 place-items-center rounded-full bg-primary/10 text-primary" aria-hidden="true">
                <UIcon name="i-lucide-upload-cloud" class="size-10" />
              </span>
            </template>
          </UFileUpload>
        </section>
      </div>
    </main>
  </div>
</template>

<style scoped>
details { margin: 16px 0; }
summary { cursor: pointer; padding: 12px; font-size: 18px; font-weight: 700; }
.trade-import { --bg: #f5f8fb; --ink: #182438; --panel: white; --line: #d7e1ec; min-height: 100vh; background: var(--bg); color: var(--ink); }
.trade-import.dark { --bg: #0b111a; --ink: #edf4ff; --panel: #151f30; --line: #334359; }
header { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 18px clamp(16px, 7vw, 96px); border-bottom: 1px solid var(--line); }
header a { font-size: 26px; color: inherit; text-decoration: none; }
main { width: min(900px, 92%); margin: 40px auto; }
.upload { text-align: center; }
.upload svg { color: #5289e8; }
.manual { max-width: 420px; margin: auto; }
.actions { display: flex; justify-content: flex-end; margin-top: 18px; }
.preview-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.preview-heading h1 { margin: 0; }
.confirm-save { background: #2563eb; border-color: #2563eb; color: #fff; }
.confirm-save:hover:not(:disabled) { background: #1d4ed8; border-color: #1d4ed8; }
.trade-heading {
  --name-line-height: 2.4rem;
  --ticker-line-height: 1.5rem;
  --title-gap: 6px;
  --logo-size: calc(var(--name-line-height) + var(--ticker-line-height) + var(--title-gap));
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 14px;
  margin-bottom: 30px;
}
.trade-heading > :first-child { align-self: stretch; }
.trade-heading p { margin: 0; line-height: var(--ticker-line-height); }
.trade-heading h1 { margin: 0 0 var(--title-gap); font-size: 2em; line-height: var(--name-line-height); }
.trade-side { display: flex; gap: 8px; padding: 5px; background: var(--panel); border-radius: 32px; margin: 24px 0; }
.manual-page { --trade-primary: #007b63; --trade-primary-ink: #fff; --trade-muted: #55667b; }
.manual-page.dark { --bg: #090e16; --trade-primary: #2ad6af; --trade-primary-ink: #072a22; --trade-muted: #a2b0c4; color-scheme: dark; }
.trade-field { display: grid; gap: 8px; margin-bottom: 16px; }
.manual button { box-shadow: none; border: 0; }
.manual button:focus-visible { outline: 2px solid var(--trade-primary); outline-offset: 2px; }
.trade-side button { flex: 1; border-radius: 24px; font-weight: 700; }
.trade-side .buy-side { background: var(--trade-primary); color: var(--trade-primary-ink); }
.trade-side .sell-side { background: #b42338; color: white; }
.trade-side button[aria-pressed=false] { background: #e1e7ee; color: #526174; }
.dark .trade-side button[aria-pressed=false] { background: #263244; color: #bec9d8; }
.trade-quantity { display: grid; justify-items: center; gap: 10px; margin: 28px 0; }
.trade-quantity :deep(input) { width: 160px; height: 64px; text-align: center; font-size: 36px; }
.trade-price { position: relative; }
.trade-price :deep(input) { padding-right: 62px; }
.trade-price span { position: absolute; right: 12px; top: 50%; transform: translateY(-50%); color: var(--trade-primary); font-weight: 700; }
.trade-field > :deep([data-slot="root"]), .trade-price > :deep([data-slot="root"]) { width: 100%; }
.trade-field :deep(input) { height: 44px; }
.manual-actions { display: grid; gap: 10px; margin-top: 28px; }
.manual-actions > * { border-radius: 28px; min-height: 46px; font-weight: 700; }
.manual-actions a { background: var(--panel); color: var(--ink); text-decoration: none; }
.dark .record-values strong.sell { color: #ff7284; }
</style>
