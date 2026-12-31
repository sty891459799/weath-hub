<script setup>
import StockLogo from './StockLogo.vue'
import http from '../api/http'
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { Search, Building2 as OfficeBuilding, TrendingUp as TrendCharts, PieChart } from 'lucide-vue-next'

const props = defineProps({ groups: Object, stockOnly: Boolean })
const emit = defineEmits(['select'])
const categories = {
  股票: [OfficeBuilding, '#287dfa'],
  指数: [TrendCharts, '#fa5358'],
  基金: [PieChart, '#f63982'],
}
const category = ref('股票')
const query = ref('')
const input = ref()
defineExpose({ focus: () => input.value?.inputRef?.focus() })
const open = defineModel('open', { type: Boolean, default: false })
watch(() => props.stockOnly, (stockOnly) => {
  if (stockOnly) selectCategory('股票')
})
const searchRoot = ref(null)
function closeOnOutsidePress(event) {
  if (open.value && !event.composedPath().includes(searchRoot.value)) open.value = false
}
onMounted(() => document.addEventListener('pointerdown', closeOnOutsidePress, true))
onUnmounted(() => document.removeEventListener('pointerdown', closeOnOutsidePress, true))
const list = ref()
const remote = ref([])
const loading = ref(false)
const note = ref('')
const active = ref(0)
const composing = ref(false)
const searchDelay = 650
const term = computed(() => query.value.trim())
const rows = computed(() => {
  const q = term.value.toLowerCase()
  if (category.value === '基金') {
    return props.groups.基金.filter(([code, name]) =>
      [code, name].join(' ').toLowerCase().includes(q))
  }
  return remote.value.map(({ symbol, name, exchange, chineseName }) =>
    [symbol, chineseName || name, exchange, name, category.value === '指数' ? 'index' : 'stock'])
})
// 新输入、切换分类或关闭面板时，取消旧请求及等待中的定时器。
watch([term, category, open, composing], ([q, type, visible, composingText], _, onCleanup) => {
  note.value = ''
  remote.value = []
  loading.value = visible && type !== '基金'
  if (!loading.value) {
    remote.value = []
    return
  }
  if (composingText) return
  const controller = new AbortController()
  const timer = setTimeout(async () => {
    try {
      const params = { type: type === '指数' ? 'index' : 'stock', q }
      const result = await http.get('/market/stocks/search', { params, signal: controller.signal })
      if (controller.signal.aborted) return
      note.value = ''
      remote.value = result.items
      if (result.partial) note.value = '股票目录更新中或数据源暂不可用，稍后可重新搜索。'
    } catch (error) {
      if (!controller.signal.aborted) {
        remote.value = []
        note.value = error.message
      }
    } finally {
      if (!controller.signal.aborted) loading.value = false
    }
  }, q ? searchDelay : 0)
  onCleanup(() => { clearTimeout(timer); controller.abort() })
}, { flush: 'sync' })
watch(rows, () => { active.value = 0; list.value?.scrollTo(0, 0) })
function navigate(event) {
  if (event.isComposing || loading.value || !open.value || !rows.value.length) return
  if (event.key === 'Enter') return select(rows.value[active.value])
  if (!['ArrowDown', 'ArrowUp'].includes(event.key)) return
  event.preventDefault()
  const count = rows.value.length
  active.value = (active.value + (event.key === 'ArrowDown' ? 1 : -1) + count) % count
  list.value?.children[active.value]?.scrollIntoView({ block: 'nearest' })
}
function selectCategory(name) {
  if (category.value === name) return
  query.value = ''
  category.value = name
}
function select(row) {
  if (!row) return
  open.value = false
  query.value = ''
  input.value?.inputRef?.blur()
  emit('select', row)
}
</script>

<template>
  <div ref="searchRoot" class="search" :class="{ open }" @keydown.esc="open = false"
    @compositionstart.capture="composing = true" @compositionend.capture="composing = false"
    @focusout="$event.relatedTarget && !$event.currentTarget.contains($event.relatedTarget) && (open = false)">
    <Transition name="shade">
      <div v-if="open" class="shade" @click="open = false"></div>
    </Transition>
    <UInput ref="input" v-model="query" icon="i-lucide-search" class="market-input" placeholder="搜索股票代码、英文名或中文名…"
      @focus="open = true" @click="open = true" @input="open = true" maxlength="80" @keydown="navigate">
      <template v-if="query" #trailing>
        <UButton type="button" icon="i-lucide-x" color="neutral" variant="ghost" size="xs" aria-label="清除搜索" @click="query = ''; input?.inputRef?.focus()" />
      </template>
    </UInput>
    <Transition name="results">
      <div v-if="open" class="results" @mousedown.prevent>
        <div class="types">
          <button v-for="([icon,color],name) in (stockOnly ? { 股票: categories.股票 } : categories)" :key="name" :style="{ '--accent': color }"
            :aria-pressed="category === name" @click="selectCategory(name)">
            <span class="search-type-icon"><component :is="icon" :size="14" /></span>{{ name }}
          </button>
        </div>
        <div ref="list" class="list" :aria-busy="loading">
          <button v-for="(row, i) in rows" :disabled="loading" :class="{ active: active === i }" :key="row[0]" class="row" @click="select(row)">
            <StockLogo v-if="category === '股票'" :symbol="row[0]" />
            <span v-else class="search-type-icon" :style="{ color: categories[category][1] }"><component :is="categories[category][0]" :size="21" /></span>
            <span>{{ row[1] }}<small>{{ row[0] }}{{ category === '股票' && row[2] ? ' · ' + row[2] : '' }}{{ category === '股票' && row[3] && row[3] !== row[1] ? ' · ' + row[3] : '' }}</small></span>
          </button>
          <p v-if="loading && !rows.length">正在搜索…</p>
          <p v-else-if="note">{{ note }}</p>
          <p v-else-if="!rows.length">当前分类中没有匹配结果</p>
        </div>
      </div>
    </Transition>
  </div>
</template>

<style scoped>
.search { position:absolute; inset-inline:0; margin-inline:auto; width:min(40%,540px); z-index:5; }
.search.open { width:min(76%,940px); }
.shade { position:fixed; inset:0; z-index:-1; background:var(--market-search-overlay); }
.market-input { width:100%; }
.market-input :deep(input) { background:var(--hover); border-radius:28px; height:46px; padding-inline:38px; font-size:16px; }
.results { position:absolute; top:calc(100% + 20px); width:100%; height:max(0px, calc(100dvh - 99px)); display:flex; flex-direction:column; background:var(--bg); border-radius:8px; padding:10px; box-shadow:0 12px 34px #0004; }
.types { display:flex; gap:9px; padding:10px; }
button { background:none; color:var(--ink); cursor:pointer; display:flex; align-items:center; border:0; font-family:inherit; }
.types button { gap:6px; border:1px solid var(--line); border-radius:24px; padding:5px 10px 5px 5px; font-size:14px; font-weight:600; }
.search-type-icon { display:inline-grid; place-items:center; }
.types .search-type-icon { background:var(--accent); color:white; border-radius:50%; width:25px; height:25px; }
button[aria-pressed=true] { background:var(--accent); color:white; }
.list { flex:1; min-height:0; overflow:auto; scrollbar-width:thin; scrollbar-color:var(--hover) transparent; }
.row:disabled { opacity: .6; cursor: progress; }
.row { width:100%; padding:13px 16px; text-align:left; gap:15px; border-radius:18px; font-size:16px; font-weight:600; }
.row.active,.row:hover,.row:focus-visible { background:var(--hover); }
.row .search-type-icon { width:46px; height:46px; border-radius:50%; background:var(--panel); font-size:23px; flex:none; }
small,p { display:block; font-weight:400; color:var(--muted); margin-top:5px; }
p { padding:24px; text-align:center; }
@media (prefers-reduced-motion: no-preference) {
  .search { transition: width 220ms ease; }
  .shade-enter-active, .shade-leave-active { transition: opacity 180ms ease; }
  .results-enter-active, .results-leave-active {
    transition: opacity 180ms ease, transform 220ms ease;
  }
  .shade-enter-from, .shade-leave-to,
  .results-enter-from, .results-leave-to { opacity: 0; }
  .results-enter-from, .results-leave-to { transform: translateY(-8px); }
}
.shade-leave-active, .results-leave-active { pointer-events: none; }
@media(max-width:910px){
  .search,.search.open { position:relative; inset-inline:auto; width:100%; margin:0; order:3; }
  .results { height:max(0px, calc(100dvh - 156px)); }
  .types { gap:5px; padding:6px 0; }
}
</style>
