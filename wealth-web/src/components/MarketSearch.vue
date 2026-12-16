<script setup>
import { computed, ref, watch } from 'vue'
import { ElInput, ElIcon } from 'element-plus'
import { Search, OfficeBuilding, TrendCharts, PieChart } from '@element-plus/icons-vue'

const props = defineProps({ groups: Object })
const emit = defineEmits(['select'])
const categories = {
  股票: [OfficeBuilding, '#287dfa'],
  指数: [TrendCharts, '#fa5358'],
  基金: [PieChart, '#f63982'],
}
const aliases = { NVDA: 'NVIDIA US67066G1040', AAPL: 'Apple US0378331005', MSFT: 'Microsoft', TSLA: 'Tesla', AMZN: 'Amazon' }
const category = ref('股票')
const query = ref('')
const open = ref(false)
const list = ref()
const rows = computed(() => props.groups[category.value].filter(([code, name]) =>
  [code, name, aliases[code]].join(' ').toLowerCase().includes(query.value.trim().toLowerCase())))
watch(rows, () => list.value?.scrollTo(0, 0))
function select(row) {
  if (!row) return
  emit('select', row)
  open.value = false
  query.value = ''
}
</script>

<template>
  <div class="search" :class="{ open }" @keydown.esc="open = false"
    @focusout="!$event.currentTarget.contains($event.relatedTarget) && (open = false)">
    <Transition name="shade">
      <div v-if="open" class="shade" @click="open = false"></div>
    </Transition>
    <ElInput v-model="query" clearable :prefix-icon="Search" placeholder="搜索名称、代码或 ISIN…"
      @focus="open = true" @click="open = true" @input="open = true" @keydown.enter.prevent="select(rows[0])" />
    <Transition name="results">
      <div v-if="open" class="results" @mousedown.prevent>
        <div class="types">
          <button v-for="([icon,color],name) in categories" :key="name" :style="{ '--accent': color }"
            :aria-pressed="category === name" @click="category = name">
            <ElIcon><component :is="icon" /></ElIcon>{{ name }}
          </button>
        </div>
        <div ref="list" class="list">
          <button v-for="row in rows" :key="row[0]" class="row" @click="select(row)">
            <ElIcon :style="{ color: categories[category][1] }"><component :is="categories[category][0]" /></ElIcon>
            <span>{{ row[1] }}<small>{{ row[0] }}</small></span>
          </button>
          <p v-if="!rows.length">当前分类中没有匹配结果</p>
        </div>
      </div>
    </Transition>
  </div>
</template>

<style scoped>
.search { position:absolute; left:50%; transform:translateX(-50%); width:min(40%,540px); z-index:5; }
.search.open { width:min(76%,940px); }
.shade { position:fixed; inset:0; background:#0008; }
.el-input { --el-input-text-color:var(--ink); --el-input-placeholder-color:var(--muted); }
:deep(.el-input__wrapper) { background:var(--hover); border-radius:28px; height:46px; padding:0 20px; box-shadow:none; font-size:16px; }
.results { position:absolute; top:calc(100% + 20px); width:100%; background:var(--bg); border-radius:8px; padding:10px; box-shadow:0 12px 34px #0004; }
.types { display:flex; gap:9px; padding:10px; }
button { background:none; color:var(--ink); cursor:pointer; display:flex; align-items:center; border:0; font-family:inherit; }
.types button { gap:6px; border:1px solid var(--line); border-radius:24px; padding:5px 10px 5px 5px; font-size:14px; font-weight:600; }
.types .el-icon { background:var(--accent); color:white; border-radius:50%; width:25px; height:25px; }
button[aria-pressed=true] { background:var(--accent); color:white; }
.list { max-height:calc(100dvh - 192px); overflow:auto; scrollbar-width:thin; scrollbar-color:var(--hover) transparent; }
.row { width:100%; padding:13px 16px; text-align:left; gap:15px; border-radius:18px; font-size:16px; font-weight:600; }
.row:hover,.row:focus-visible { background:var(--hover); }
.row .el-icon { width:46px; height:46px; border-radius:50%; background:var(--panel); font-size:23px; flex:none; }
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
  .search,.search.open { position:relative; transform:none; left:auto; width:100%; margin:0; order:3; }
  .list { max-height:calc(100dvh - 252px); }
  .types { gap:5px; padding:6px 0; }
}
</style>
