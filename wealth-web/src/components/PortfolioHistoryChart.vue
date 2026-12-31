<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { AreaSeries, LineSeries, createChart, CrosshairMode } from 'lightweight-charts'
import http from '../api/http'

const props = defineProps({ dark: Boolean, hidden: Boolean })
const emit = defineEmits(['hover-point'])
const root = ref()
const canvas = ref()
const history = ref({ start: null, points: [], trades: [] })
const loading = ref(false)
const error = ref('')
const full = ref(false)
const range = ref(1)
const hovered = ref(null)
const pinned = ref(null)
const tradeIndex = ref(0)
const activeTrades = computed(() => trades.value.get(pinned.value?.date) ?? [])
const activeTrade = computed(() => activeTrades.value[tradeIndex.value])
const ranges = [{ label: '1周', days: 7 }, { label: '1个月', months: 1 }, { label: '3个月', months: 3 },
  { label: '6个月', months: 6 }, { label: '1年', months: 12 }, { label: '全部', months: 0 }]
const money = new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'USD' })
const request = new AbortController()
const points = computed(() => new Map(history.value.points.map(row => [row.date, row])))
const trades = computed(() => {
  const result = new Map()
  for (const trade of history.value.trades) {
    if (!result.has(trade.date)) result.set(trade.date, [])
    result.get(trade.date).push(trade)
  }
  return result
})
const info = computed(() => pinned.value?.date ?? hovered.value)
const hasValues = computed(() => history.value.points.some(row => row.marketValue != null || row.tradingPnl != null))
const missing = computed(() => history.value.points.some(row => row.marketValue == null || row.tradingPnl == null))
const tradeBadges = ref([])
let chart, market, pnl, resizeObserver, badgeFrame

function updateTradeBadges() {
  cancelAnimationFrame(badgeFrame)
  const { days, months } = ranges[range.value]
  if (!full.value || props.hidden || !(days || (months > 0 && months <= 6))) {
    if (tradeBadges.value.length) tradeBadges.value = []
    return
  }
  badgeFrame = requestAnimationFrame(() => {
    if (!chart || !market) return
    const { width, height } = chart.paneSize(0)
    tradeBadges.value = Array.from(trades.value, ([date, records]) => {
      const value = points.value.get(date)?.marketValue
      if (value == null) return null
      const x = chart.timeScale().timeToCoordinate(date)
      const y = market.priceToCoordinate(Number(value))
      if (x == null || y == null || x < 0 || x > width || y < 0 || y > height) return null
      return { date, count: records.length, x, y }
    }).filter(Boolean)
  })
}

function openTradeBadge({ date, x, y }) {
  if (pinned.value?.date === date) {
    pinned.value = null
    return
  }
  const width = canvas.value.clientWidth
  const cardWidth = Math.min(320, width - 16)
  tradeIndex.value = 0
  pinned.value = {
    date,
    left: Math.max(8, Math.min(x - cardWidth / 2, width - cardWidth - 8)),
    top: Math.max(8, Math.min(y + 14, canvas.value.clientHeight - 156)),
  }
}

async function load() {
  if (loading.value) return
  loading.value = true
  error.value = ''
  try {
    history.value = await http.get('/trades/hsbc/holdings/history', { signal: request.signal })
  } catch (failure) {
    if (!request.signal.aborted) error.value = failure.message
  } finally {
    loading.value = false
  }
}

function amount(value) {
  return value == null ? '数据不足' : money.format(value)
}

function setRange(index) {
  range.value = index
  pinned.value = hovered.value = null
  if (!chart || !history.value.points.length) return
  const rows = history.value.points
  const { days, months } = ranges[index]
  if ((!days && !months) || rows.length < 2) {
    chart.timeScale().fitContent()
    updateTradeBadges()
    return
  }
  const end = rows.at(-1).date
  const cutoff = new Date(end + 'T00:00:00Z')
  if (days) cutoff.setUTCDate(cutoff.getUTCDate() - (days - 1))
  else cutoff.setUTCMonth(cutoff.getUTCMonth() - months)
  const start = cutoff.toISOString().slice(0, 10)
  chart.timeScale().setVisibleRange({ from: start < rows[0].date ? rows[0].date : start, to: end })
  updateTradeBadges()
}

function destroyChart() {
  chart?.remove()
  resizeObserver?.disconnect()
  resizeObserver = undefined
  cancelAnimationFrame(badgeFrame)
  tradeBadges.value = []
  chart = market = pnl = undefined
  hovered.value = pinned.value = null
}

function colors() {
  return {
    background: { color: 'transparent' },
    textColor: props.dark ? '#a7b5c8' : '#49586b',
    panes: { separatorColor: props.dark ? '#253247' : '#dce5ef', enableResize: false },
  }
}

function render() {
  if (!canvas.value || !hasValues.value) {
    destroyChart()
    return
  }
  if (!chart) {
    chart = createChart(canvas.value, {
      autoSize: true,
      handleScroll: { mouseWheel: full.value },
      handleScale: { mouseWheel: full.value },
      layout: colors(),
      grid: { vertLines: { visible: false }, horzLines: { color: '#8995a51a' } },
      crosshair: { mode: CrosshairMode.Normal },
      rightPriceScale: { visible: !props.hidden, borderVisible: false, minimumWidth: 78 },
      timeScale: { borderVisible: false, minBarSpacing: 0.015, lockVisibleTimeRangeOnResize: true },
      localization: { locale: 'zh-CN', priceFormatter: value => money.format(value) },
    })
    market = chart.addSeries(AreaSeries, {
      lineColor: '#3b82f6', topColor: '#3b82f650', bottomColor: '#3b82f604',
      lineWidth: 2, priceLineVisible: false, lastValueVisible: false,
    }, 0)
    pnl = chart.addSeries(LineSeries, {
      color: '#db4567', lineWidth: 2, priceLineVisible: false, lastValueVisible: false,
      autoscaleInfoProvider: original => {
        const info = original()
        if (!info?.priceRange) return info
        return { ...info, priceRange: { minValue: Math.min(0, info.priceRange.minValue),
          maxValue: Math.max(0, info.priceRange.maxValue) } }
      },
    }, 1)
    pnl.createPriceLine({ price: 0, color: '#8995a5', axisLabelVisible: false, lineWidth: 1 })
    chart.subscribeCrosshairMove(({ time, point }) => {
      hovered.value = time && point && points.value.has(time) ? time : null
    })
    chart.timeScale().subscribeVisibleLogicalRangeChange(updateTradeBadges)
    resizeObserver = new ResizeObserver(updateTradeBadges)
    resizeObserver.observe(canvas.value)
  }
  chart.applyOptions({ layout: colors() })
  const series = key => history.value.points.map(row =>
    row[key] == null ? { time: row.date } : { time: row.date, value: Number(row[key]) })
  market.setData(series('marketValue'))
  pnl.setData(series('tradingPnl'))
  updateTradeBadges()
  setRange(range.value)
}

function syncFull() {
  full.value = document.fullscreenElement === root.value
  if (!full.value) pinned.value = null
  chart?.applyOptions({
    handleScroll: { mouseWheel: full.value },
    handleScale: { mouseWheel: full.value },
  })
  updateTradeBadges()
}

async function toggleFull() {
  if (full.value) await document.exitFullscreen()
  else {
    try { await root.value.requestFullscreen() }
    catch { /* Fullscreen may be disabled by the browser. */ }
  }
}

watch(history, () => nextTick(render))
watch(() => props.hidden, hidden => {
  pinned.value = hovered.value = null
  chart?.applyOptions({ rightPriceScale: { visible: !hidden } })
  updateTradeBadges()
})
watch(() => points.value.get(hovered.value) ?? null, point => emit('hover-point', point))
watch(() => props.dark, () => chart?.applyOptions({ layout: colors() }))
onMounted(() => {
  load()
  document.addEventListener('fullscreenchange', syncFull)
})
onBeforeUnmount(() => {
  emit('hover-point', null)
  request.abort()
  document.removeEventListener('fullscreenchange', syncFull)
  destroyChart()
})
</script>

<template>
  <section ref="root" class="portfolio-chart" aria-label="投资组合走势" @keydown.esc="pinned = null">
    <div class="portfolio-chart-tools">
      <div class="portfolio-chart-key">
        <span><i class="market-key"></i> 持仓市值</span>
        <span><i class="pnl-key"></i> 累计交易盈亏</span>
      </div>
      <div v-if="hasValues" class="portfolio-chart-meta">
        <p class="portfolio-chart-note">起算日 {{ history.start }} · USD · 股票市值不含现金 · 盈亏不含股息</p>
      </div>
      <div class="portfolio-chart-actions">
        <UButton color="neutral" variant="ghost" size="xs" icon="i-lucide-refresh-cw"
          aria-label="重新读取组合走势" :loading="loading" @click="load" />
        <UButton v-if="!hidden && hasValues" color="neutral" variant="ghost" size="xs"
          :icon="full ? 'i-lucide-minimize' : 'i-lucide-maximize'"
          :aria-label="full ? '退出全屏' : '组合图表全屏'" @click="toggleFull" />
      </div>
    </div>
    <p v-if="error" class="portfolio-chart-empty" role="status">{{ error }}</p>
    <p v-else-if="!history.points.length" class="portfolio-chart-empty" role="status">
      {{ loading ? '正在加载组合走势…' : history.start ? '已找到首笔买入，等待后台生成历史快照。' : '导入第一笔买入后即可查看组合走势。' }}
    </p>
    <p v-else-if="!hasValues" class="portfolio-chart-empty" role="status">
      已生成日期记录，正在等待行情或拆股资料。起算日 {{ history.start }}。
    </p>
    <template v-else>
      <div class="portfolio-chart-readout" :class="{ 'readout-hidden': hidden }" :aria-hidden="hidden">
        <template v-if="!hidden && info">
          <time class="chart-readout-date" :datetime="info">{{ info }}</time>
          <span v-if="trades.has(info)">{{ trades.get(info).length }} 笔交易</span>
        </template>
      </div>
      <div class="portfolio-chart-stage" @pointermove="updateTradeBadges" @wheel.passive="updateTradeBadges">
        <div ref="canvas" class="portfolio-chart-canvas" :class="{ 'portfolio-chart-canvas--obscured': hidden }" :inert="hidden" :aria-hidden="hidden" @pointerdown="pinned = null" @mouseleave="hovered = null"></div>
        <button v-for="badge in tradeBadges" v-show="full && !hidden" :key="badge.date" type="button" class="trade-badge"
          :style="{ left: badge.x + 'px', top: badge.y + 'px' }"
          :aria-label="badge.date + '，' + badge.count + ' 笔交易'"
          :aria-expanded="pinned?.date === badge.date" @pointerdown.stop @click.stop="openTradeBadge(badge)">
          {{ badge.count }}
        </button>
        <section v-if="!hidden && activeTrade" class="trade-popover" aria-label="当日交易详情"
          :style="{ left: pinned.left + 'px', top: pinned.top + 'px' }">
          <div class="trade-popover-heading">
            <UIcon :name="activeTrade.side === 'BUY' ? 'i-lucide-arrow-up-right' : 'i-lucide-arrow-down-right'"
              :class="activeTrade.side === 'BUY' ? 'trade-buy' : 'trade-sell'" aria-hidden="true" />
            <strong>{{ activeTrade.symbol }} · {{ activeTrade.side === 'BUY' ? '买入' : '卖出' }} {{ activeTrade.quantity }} 股</strong>
            <UButton color="neutral" variant="ghost" size="xs" aria-label="关闭交易详情"
              icon="i-lucide-x" @click="pinned = null" />
          </div>
          <div class="trade-popover-meta">
            <time :datetime="pinned.date">{{ pinned.date }}</time>
            <span>成交价 <strong>{{ amount(activeTrade.price) }}/股</strong></span>
          </div>
          <div class="trade-popover-meta">
            <span>总计</span>
            <strong>{{ amount(Number(activeTrade.price) * activeTrade.quantity) }}</strong>
          </div>
          <div v-if="activeTrades.length > 1" class="trade-popover-pages">
            <UButton color="neutral" variant="ghost" size="xs" icon="i-lucide-chevron-left"
              aria-label="上一笔交易" :disabled="tradeIndex === 0" @click="tradeIndex--" />
            <span aria-live="polite">{{ tradeIndex + 1 }} / {{ activeTrades.length }}</span>
            <UButton color="neutral" variant="ghost" size="xs" icon="i-lucide-chevron-right"
              aria-label="下一笔交易" :disabled="tradeIndex === activeTrades.length - 1" @click="tradeIndex++" />
          </div>
        </section>
        <div v-if="hidden" class="portfolio-chart-glass" aria-hidden="true"></div>
        <span v-if="hidden" class="sr-only">图表金额已隐藏</span>
      </div>
      <div class="portfolio-chart-ranges" aria-label="组合历史范围">
        <UButton v-for="(item, index) in ranges" :key="item.label" type="button" size="xs"
          :variant="range === index ? 'solid' : 'ghost'" :color="range === index ? 'primary' : 'neutral'"
          class="range-tag" :aria-pressed="range === index" @click="setRange(index)">
          {{ item.label }}
        </UButton>
      </div>
      <p v-if="missing" class="portfolio-chart-note">部分日期缺行情、拆股资料或交易成本，相关数值留空。</p>
    </template>
  </section>
</template>

<style scoped>
.portfolio-chart { min-width: 0; margin-block: 24px; padding: 16px; border: 1px solid var(--line); border-radius: 14px; background: var(--bg); color: var(--ink); }
.portfolio-chart:fullscreen { display: flex; flex-direction: column; overflow: auto; margin: 0; padding: clamp(14px, 3vw, 40px); padding-bottom: max(8px, env(safe-area-inset-bottom)); }
.portfolio-chart-tools, .portfolio-chart-actions, .portfolio-chart-key, .portfolio-chart-ranges { display: flex; align-items: center; gap: 12px; }
.portfolio-chart-tools { justify-content: space-between; flex-wrap: wrap; gap: 8px; }
.portfolio-chart-meta { margin-inline-start: auto; text-align: end; }
.portfolio-chart-meta .portfolio-chart-note { margin: 0; }
.portfolio-chart-key, .portfolio-chart-ranges { flex-wrap: wrap; }
.portfolio-chart-key span { display: inline-flex; align-items: center; gap: 5px; font-size: 13px; }
.portfolio-chart-key i { display: inline-block; width: 8px; height: 8px; border-radius: 50%; }
.market-key { background: #3b82f6; }
.pnl-key { background: #db4567; }
.portfolio-chart-canvas { position: relative; z-index: 0; height: clamp(240px, 36vh, 380px); min-height: 220px; }
.portfolio-chart-stage { position: relative; isolation: isolate; min-width: 0; }
.portfolio-chart:fullscreen .portfolio-chart-stage { flex: 1; display: flex; flex-direction: column; }
.portfolio-chart:fullscreen .portfolio-chart-canvas { flex: 1; }
.portfolio-chart-readout { display: flex; flex-wrap: wrap; align-items: center; gap: 6px 14px; min-height: 42px; font-size: 13px; font-variant-numeric: tabular-nums; color: var(--muted); }
.chart-readout-date { color: var(--ink); font-size: 17px; font-weight: 700; }
.readout-hidden { visibility: hidden; }
.portfolio-chart-canvas--obscured { filter: blur(3px); }
.portfolio-chart-glass { position: absolute; z-index: 3; inset: 0; border: 1px solid color-mix(in srgb, var(--line) 45%, transparent); border-radius: 12px; background: linear-gradient(145deg, color-mix(in srgb, var(--bg) 12%, transparent), color-mix(in srgb, var(--bg) 5%, transparent)); backdrop-filter: blur(2px) saturate(1.1); }
.portfolio-chart-ranges { justify-content: center; gap: 6px; margin-top: 12px; }
.range-tag { justify-content: center; min-width: 58px; min-height: 34px; padding-inline: 14px; border-radius: 999px; font-size: 13px; }
.range-tag[aria-pressed=false] { color: var(--muted); }
.range-tag[aria-pressed=true] { background: #2563eb; color: #fff; }
.range-tag[aria-pressed=true]:hover { background: #1d4ed8; }
.trade-badge { position: absolute; z-index: 1; transform: translate(-50%, -100%); display: grid; place-items: center; width: 16px; height: 16px; padding: 0; cursor: pointer; border: 1px solid #596475; border-radius: 50%; background: #10151e; color: #fff; font-size: 10px; font-weight: 700; line-height: 1; }
.trade-badge:hover, .trade-badge:focus-visible, .trade-badge[aria-expanded=true] { background: #2c3748; box-shadow: 0 0 0 3px rgb(100 116 139 / 30%); }
.trade-popover { position: absolute; z-index: 2; width: min(320px, calc(100% - 16px)); padding: 10px 12px; border: 1px solid var(--line); border-radius: 14px; background: var(--panel); color: var(--ink); box-shadow: 0 8px 24px rgb(0 0 0 / 14%); }
.trade-popover-heading, .trade-popover-meta, .trade-popover-pages { display: flex; align-items: center; gap: 8px; }
.trade-popover-heading strong { flex: 1; }
.trade-buy { color: var(--trend); }
.trade-sell { color: #db4567; }
.trade-popover-meta { justify-content: space-between; flex-wrap: wrap; margin: 7px 0 3px; color: var(--muted); font-size: 13px; }
.trade-popover-meta strong { color: var(--ink); }
.trade-popover-pages { justify-content: space-between; margin-top: 9px; padding: 2px 4px; border-radius: 8px; background: var(--hover); color: var(--muted); font-size: 13px; }
.portfolio-chart-empty { display: grid; place-items: center; min-height: 200px; margin: 0; color: var(--muted); text-align: center; }
.portfolio-chart-note { display: block; margin: 6px 0 0; font-size: 12px; color: var(--muted); }
</style>
