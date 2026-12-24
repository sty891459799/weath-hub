<script setup>
import { toast } from 'vue-sonner'
import { computed, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElStep, ElSteps, ElTable, ElTableColumn } from 'element-plus'
import 'element-plus/es/components/step/style/css'
import 'element-plus/es/components/steps/style/css'
import 'element-plus/es/components/table/style/css'
import 'element-plus/es/components/table-column/style/css'

import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Textarea } from '@/components/ui/textarea'
import { Label } from '@/components/ui/label'
import TradeDatePicker from '@/components/ui/TradeDatePicker.vue'
import { Tabs, TabsList, TabsTrigger, TabsContent } from '@/components/ui/tabs'
import '@/shadcn.css'
import StockLogo from '../components/StockLogo.vue'
import { UploadFilled } from '@element-plus/icons-vue'
import { confirmStatements, readStatement } from '../api/hsbcStatement'
import { useBeijingTheme } from '../useBeijingTheme'

const route = useRoute()
const { dark } = useBeijingTheme()
const manual = computed(() => route.name === 'manual-trade')
const tradeTab = ref('entry')
const dollars = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' })
function displayDate(date) {
  const [year, month, day] = date.split('-')
  return year + '年' + Number(month) + '月' + Number(day) + '日'
}
const drafts = ref([])
const records = computed(() => drafts.value.filter(row => row.symbol === route.params.symbol))
const manualNotice = ref('')
const form = reactive({ side: 'BUY', tradeDate: '', quantity: 1, price: '', note: '' })
const maxFiles = 20
const previewLabels = {
  NO_TRADES: '确认无可导入买卖',
  UNRECOGNIZED: '无法识别结单',
  PARTIAL: '买卖解析有失败',
  SUCCESS: '成功解析',
}
const batches = ref([])
const rows = computed(() => batches.value.flatMap(batch => batch.rows))
const busy = ref(false)
async function processFiles(files) {
  if (busy.value || !files.length) return
  if (files.length > maxFiles) {
    toast.error(`一次最多选择 ${maxFiles} 份 PDF。`)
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

function selectFiles(event) {
  const files = Array.from(event.target.files)
  event.target.value = ''
  return processFiles(files)
}

async function saveStatements() {
  if (busy.value || !rows.value.length) return
  if (rows.value.length > 5000) {
    toast.error('一次最多保存 5000 笔交易，请分批上传。')
    return
  }
  busy.value = true
  try {
    const result = await confirmStatements(rows.value)
    toast.success('已保存 ' + result.inserted + ' 笔，跳过重复 ' + result.duplicates + ' 笔。')
    batches.value = []
  } catch (failure) {
    toast.error(failure.response?.status === 409 ? '同一流水号的交易内容不一致，请核对结单。' : failure.message)
  } finally {
    busy.value = false
  }
}
function addManualPreview() {
  const symbol = String(route.params.symbol ?? '')
  if (manual.value && (!/^[A-Z][A-Z0-9.]{0,15}$/.test(symbol) || !form.tradeDate ||
      !Number.isInteger(Number(form.quantity)) || Number(form.quantity) <= 0 || !(Number(form.price) > 0))) {
    toast.error('请填写有效代码、日期、整数股数量和成交价格。')
    return
  }
  if (manual.value) {
    drafts.value.unshift({ ...form, quantity: Number(form.quantity), note: form.note.trim(), symbol, id: drafts.value.length + 1 })
    manualNotice.value = '已添加到本页预览，刷新后清空。'
    return
  }
}
function reset() { batches.value = [] }
</script>

<template>
  <div class="trade-import" :class="{ dark, 'manual-page': manual }">
    <header>
      <strong>{{ manual ? '手动录入' : '导入交易' }}</strong>
      <ElSteps v-if="!manual" :active="rows.length ? 1 : 0" finish-status="success" simple>
        <ElStep title="上传" /><ElStep title="预览" />
      </ElSteps>
      <RouterLink :to="{ name: 'home' }" aria-label="返回首页">×</RouterLink>
    </header>
    <main>
      <Tabs v-if="manual" v-model="tradeTab" class="trade-tabs">
        <TabsList class="trade-tab-list" aria-label="手动交易">
          <TabsTrigger value="entry">录入</TabsTrigger>
          <TabsTrigger value="records">交易记录（{{ records.length }}）</TabsTrigger>
        </TabsList>
        <TabsContent value="entry">
          <form class="manual" novalidate @submit.prevent="addManualPreview">
        <div class="trade-heading">
          <StockLogo :symbol="route.params.symbol" />
          <div>
            <h1>{{ route.query.name || route.params.symbol }}</h1>
            <p>{{ route.params.symbol }} · USD</p>
          </div>
        </div>
        <div class="trade-side" role="group" aria-label="交易类型">
          <Button type="button" class="buy-side" :aria-pressed="form.side === 'BUY'" @click="form.side = 'BUY'">＋ 买入</Button>
          <Button type="button" class="sell-side" :aria-pressed="form.side === 'SELL'" @click="form.side = 'SELL'">− 卖出</Button>
        </div>
        <div class="trade-quantity">
          <Label for="trade-quantity">成交股数</Label>
          <Input id="trade-quantity" v-model="form.quantity" type="number" min="1" step="1" />
        </div>
        <div class="trade-field">
          <Label for="trade-price">成交单价</Label>
          <div class="trade-price">
            <Input id="trade-price" v-model="form.price" inputmode="decimal" />
            <span>USD</span>
          </div>
        </div>
        <div class="trade-field">
          <Label for="trade-date">成交日期</Label>
          <TradeDatePicker id="trade-date" v-model="form.tradeDate" :dark="dark" />
        </div>
        <div class="trade-field">
          <Label for="trade-note">备注（选填）</Label>
          <Textarea id="trade-note" v-model="form.note" :rows="3" maxlength="300" />
        </div>
        <div class="manual-actions">
          <Button type="submit">添加到记录预览</Button>
          <Button as-child variant="secondary"><RouterLink :to="{ name: 'home' }">取消</RouterLink></Button>
        </div>
        <p v-if="manualNotice" role="status">{{ manualNotice }}</p>
          </form>
        </TabsContent>
      <TabsContent value="records" class="manual-history">
        <h2>手动交易记录预览</h2>
        <p v-if="!records.length">这只股票还没有手动交易记录。</p>
        <ul v-else>
          <li v-for="record in records" :key="record.id">
            <span class="trade-sign" aria-hidden="true">{{ record.side === 'BUY' ? '+' : '−' }}</span>
            <div><strong>{{ record.side === 'BUY' ? '买入' : '卖出' }}</strong><small>{{ displayDate(record.tradeDate) }}</small><small v-if="record.note" class="record-note">{{ record.note }}</small></div>
            <div class="record-values"><strong :class="{ sell: record.side === 'SELL' }">{{ dollars.format(Number(record.price) * record.quantity * (record.side === 'SELL' ? -1 : 1)) }}</strong><small>{{ record.quantity }} 股 @ {{ dollars.format(Number(record.price)) }}</small></div>
          </li>
        </ul>
      </TabsContent>
      </Tabs>
      <div v-else>
        <section v-if="batches.length">
          <div class="preview-heading">
            <h1>核对交易</h1>
            <Button variant="outline" :disabled="busy" @click="reset">重新选择</Button>
          </div>
          <details v-for="(batch, index) in batches" :key="index" open>
            <summary>
              {{ batch.name }} · {{ previewLabels[batch.status] ?? '上传未完成' }}
              <template v-if="previewLabels[batch.status]"> · {{ batch.rows.length }} 笔可导入</template>
            </summary>
            <p v-if="batch.skipped">有 {{ batch.skipped }} 笔买卖未能解析，请核对原结单。</p>
            <p v-if="batch.unsupported">已跳过 {{ batch.unsupported }} 笔超出支持范围的买卖（如港币基金）。</p>
            <p v-if="batch.dividends || batch.fees || batch.otherNonTrades">
              非交易项（仅统计） · 股息 {{ batch.dividends }} 笔 · 费用 {{ batch.fees }} 笔 · 其他 {{ batch.otherNonTrades }} 笔
            </p>
            <p v-if="batch.status && !previewLabels[batch.status]">{{ batch.status }}</p>
            <ElTable v-if="batch.rows.length" :data="batch.rows" max-height="360">
              <ElTableColumn prop="symbol" label="代码" />
              <ElTableColumn label="方向"><template #default="{ row }">{{ row.side === 'BUY' ? '买入' : '卖出' }}</template></ElTableColumn>
              <ElTableColumn prop="tradeDate" label="成交日期" min-width="115" />
              <ElTableColumn prop="quantity" label="股数" />
              <ElTableColumn prop="price" label="单价（USD）" />
              <ElTableColumn prop="settlementAmount" label="交收金额" />
            </ElTable>
          </details>
          <div class="actions">
            <Button class="confirm-save" :disabled="busy || !rows.length" @click="saveStatements">确认保存 {{ rows.length }} 笔</Button>
          </div>
        </section>
        <section v-else class="upload">
          <h1>添加汇丰结单</h1>
          <p>一次最多选择 {{ maxFiles }} 份带文字层的 PDF，每份不超过 15 MB。</p>
          <div class="batch-drop" @dragover.prevent @drop.prevent="processFiles(Array.from($event.dataTransfer.files))">
            <UploadFilled width="44" aria-hidden="true" />
            <strong>{{ busy ? '正在处理…' : '将汇丰 PDF 拖放到这里' }}</strong>
            <span v-if="!busy">或点击此区域选择文件</span>
            <input class="file-picker" type="file" aria-label="选择汇丰 PDF 文件" accept=".pdf" multiple :disabled="busy" @change="selectFiles" />
          </div>
        </section>
      </div>
    </main>
  </div>
</template>

<style scoped>
.batch-drop {
  position: relative;
  display: grid;
  place-content: center;
  justify-items: center;
  gap: 12px;
  width: min(100%, 760px);
  min-height: clamp(220px, 28vh, 300px);
  margin: 32px auto 0;
  padding: 24px;
  border: 2px dashed var(--line);
  background: var(--panel);
  border-radius: 16px;
}
.batch-drop span { opacity: .72; }
.batch-drop:hover, .batch-drop:focus-within { border-color: #5289e8; }
.file-picker { position: absolute; inset: 0; width: 100%; height: 100%; opacity: 0; cursor: pointer; }
.file-picker:disabled { cursor: wait; }
details { margin: 16px 0; }
summary { cursor: pointer; padding: 12px; font-size: 18px; font-weight: 700; }
.trade-import { --bg: #f5f8fb; --ink: #182438; --panel: white; --line: #d7e1ec; min-height: 100vh; background: var(--bg); color: var(--ink); }
.trade-import.dark { --bg: #0b111a; --ink: #edf4ff; --panel: #151f30; --line: #334359; --el-text-color-primary: var(--ink); --el-text-color-regular: #c0cee2; --el-fill-color-blank: var(--panel); --el-fill-color-light: #1b2940; --el-bg-color: var(--panel); --el-border-color: var(--line); --el-border-color-lighter: var(--line); }
header { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 18px clamp(16px, 7vw, 96px); border-bottom: 1px solid var(--line); }
header a { font-size: 26px; color: inherit; text-decoration: none; }
header :deep(.el-steps) { width: min(410px, 65%); background: var(--panel); padding-inline: 10px; }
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
.record-note { white-space: pre-wrap; overflow-wrap: anywhere; }
.trade-heading h1 { margin: 0 0 var(--title-gap); font-size: 2em; line-height: var(--name-line-height); }
.manual-history { max-width: 640px; margin: 40px auto 0; }
.manual-history ul { padding: 0; list-style: none; }
.manual-history li { display: flex; align-items: center; gap: 14px; margin-bottom: 10px; padding: 14px; border: 1px solid var(--line); border-radius: 12px; background: var(--panel); }
.manual-history small { display: block; margin-top: 5px; }
.trade-sign { display: grid; place-items: center; width: 36px; height: 36px; border: 1px solid var(--line); border-radius: 50%; }
.record-values { margin-inline-start: auto; text-align: end; }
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
.trade-quantity input { width: 160px; height: 76px; text-align: center; font-size: 48px; border: 0; border-bottom: 2px solid var(--line); border-radius: 0; box-shadow: none; }
.trade-price { position: relative; }
.trade-price input { padding-right: 62px; }
.trade-price span { position: absolute; right: 12px; top: 50%; transform: translateY(-50%); color: var(--trade-primary); font-weight: 700; }
.trade-field input { height: 44px; }
.manual-actions { display: grid; gap: 10px; margin-top: 28px; }
.manual-actions > * { border-radius: 28px; min-height: 46px; font-weight: 700; }
.manual-actions a { background: var(--panel); color: var(--ink); text-decoration: none; }
.trade-tabs :deep(.trade-tab-list) { width: 100%; height: auto; padding: 4px; border-radius: 32px; background: var(--panel); border: 1px solid var(--line); margin-bottom: 28px; }
.trade-tab-list :deep([role=tab]) { min-height: 42px; border: 0; border-radius: 28px; color: var(--trade-muted); background: transparent; box-shadow: none; }
.trade-tab-list :deep([data-state=active]) { background: var(--bg); color: var(--trade-primary); font-weight: 700; }
.manual-history { max-width: none; margin-top: 0; }
.manual-history li { padding: 18px; }
.manual-history li > div:first-of-type { min-width: 0; }
.record-values { flex-shrink: 0; }
.record-values strong { color: var(--trade-primary); }
.record-values strong.sell { color: #d54359; }
.dark .record-values strong.sell { color: #ff7284; }
.manual-history small { color: var(--trade-muted); }
header :deep(.el-step__head.is-success .el-step__icon-inner svg) {
  scale: 1.45;
}
</style>
