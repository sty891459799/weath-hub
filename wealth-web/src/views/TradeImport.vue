<script setup>
import { computed, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElAlert, ElButton, ElStep, ElSteps, ElTable, ElTableColumn, ElUpload } from 'element-plus'
import 'element-plus/es/components/alert/style/css'
import 'element-plus/es/components/button/style/css'
import 'element-plus/es/components/step/style/css'
import 'element-plus/es/components/steps/style/css'
import 'element-plus/es/components/table/style/css'
import 'element-plus/es/components/table-column/style/css'
import 'element-plus/es/components/upload/style/css'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Textarea } from '@/components/ui/textarea'
import { Label } from '@/components/ui/label'
import TradeDatePicker from '@/components/ui/TradeDatePicker.vue'
import { Tabs, TabsList, TabsTrigger, TabsContent } from '@/components/ui/tabs'
import '@/shadcn.css'
import StockLogo from '../components/StockLogo.vue'
import { UploadFilled } from '@element-plus/icons-vue'
import { readStatement } from '../api/hsbcStatement'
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
const rows = ref([])
const skipped = ref(0)
const busy = ref(false)
const error = ref('')
async function processFile({ raw }) {
  if (!raw || busy.value) return
  error.value = ''
  if (!/\.pdf$/i.test(raw.name) || raw.size > 15 * 1024 * 1024) {
    error.value = '请选择 15 MB 以内的 PDF 文件。'
    return
  }
  busy.value = true
  try {
    const preview = await readStatement(raw)
    rows.value = preview.rows
    skipped.value = preview.skipped
    if (!rows.value.length) error.value = '未识别到可导入的汇丰美元证券交易。'
  } catch {
    error.value = '无法读取该 PDF，请确认它可打开并且含有可选中的文字。'
  } finally {
    busy.value = false
  }
}
function addManualPreview() {
  error.value = ''
  const symbol = String(route.params.symbol ?? '')
  if (manual.value && (!/^[A-Z][A-Z0-9.]{0,15}$/.test(symbol) || !form.tradeDate ||
      !Number.isInteger(Number(form.quantity)) || Number(form.quantity) <= 0 || !(Number(form.price) > 0))) {
    error.value = '请填写有效代码、日期、整数股数量和成交价格。'
    return
  }
  if (manual.value) {
    drafts.value.unshift({ ...form, quantity: Number(form.quantity), note: form.note.trim(), symbol, id: drafts.value.length + 1 })
    manualNotice.value = '已添加到本页预览，刷新后清空。'
    return
  }
}
function reset() {
  rows.value = []
  skipped.value = 0
  error.value = ''
}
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
      <p v-if="manual && error" class="trade-error" role="alert">{{ error }}</p>
      <ElAlert v-if="!manual && error" :title="error" type="error" :closable="false" show-icon />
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
      <section v-else-if="rows.length">
        <h1>核对交易</h1>
        <p>当前仅预览，尚未保存到数据库。</p>
        <p>识别 {{ rows.length }} 笔交易<span v-if="skipped">，另有 {{ skipped }} 笔未识别，请与原结单核对</span>。</p>
        <ElTable :data="rows" max-height="460">
          <ElTableColumn prop="symbol" label="代码" />
          <ElTableColumn label="方向"><template #default="{ row }">{{ row.side === 'BUY' ? '买入' : '卖出' }}</template></ElTableColumn>
          <ElTableColumn prop="tradeDate" label="成交日期" min-width="115" />
          <ElTableColumn prop="quantity" label="股数" />
          <ElTableColumn prop="price" label="单价（USD）" />
          <ElTableColumn prop="settlementAmount" label="交收金额" />
        </ElTable>
        <div class="actions"><ElButton :disabled="busy" @click="reset">重新选择</ElButton></div>
      </section>
      <section v-else class="upload">
        <h1>添加汇丰结单</h1>
        <p>上传带文字层的汇丰 PDF，解析后可预览交易。</p>
        <ElUpload drag accept=".pdf" :auto-upload="false" :show-file-list="false" :disabled="busy" :on-change="processFile">
          <UploadFilled width="44" />
          <strong>{{ busy ? '正在解析…' : '拖放 PDF 到这里，或点击选择文件' }}</strong>
        </ElUpload>
      </section>
    </main>
  </div>
</template>

<style scoped>
.trade-import { --bg: #f5f8fb; --ink: #182438; --panel: white; --line: #d7e1ec; min-height: 100vh; background: var(--bg); color: var(--ink); }
.trade-import.dark { --bg: #0b111a; --ink: #edf4ff; --panel: #151f30; --line: #334359; --el-text-color-primary: var(--ink); --el-text-color-regular: #c0cee2; --el-fill-color-blank: var(--panel); --el-fill-color-light: #1b2940; --el-bg-color: var(--panel); --el-border-color: var(--line); --el-border-color-lighter: var(--line); }
header { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 18px clamp(16px, 7vw, 96px); border-bottom: 1px solid var(--line); }
header a { font-size: 26px; color: inherit; text-decoration: none; }
header :deep(.el-steps) { width: min(410px, 65%); background: var(--panel); padding-inline: 10px; }
main { width: min(900px, 92%); margin: 40px auto; }
.upload, .complete { text-align: center; }
.upload :deep(.el-upload-dragger) { margin-top: 20px; padding: 65px 18px; border-radius: 16px; border-color: var(--line); background: var(--panel); color: var(--ink); }
.upload strong { display: block; margin-top: 12px; }
.upload svg { color: #5289e8; }
.manual { max-width: 420px; margin: auto; }
.actions { display: flex; justify-content: flex-end; margin-top: 18px; }
.complete a { margin-inline-start: 16px; color: inherit; }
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
.trade-error { color: #d54359; text-align: center; }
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
</style>
