<script setup>
import { computed, ref, onMounted, onBeforeUnmount, watch } from 'vue'
import { createChart, AreaSeries, HistogramSeries, createSeriesMarkers, CrosshairMode } from 'lightweight-charts'
import { FullScreen } from '@element-plus/icons-vue'
import { rangesFor, tradesFor, measure, signed } from './chartData'

const props = defineProps({
  rows: { type: Array, required: true },
  symbol: { type: String, required: true },
  trades: { type: Array, default: () => [] },
  light: Boolean,
})
const root = ref()
const canvas = ref()
const full = ref(false)

const selected = ref(3)
const hovered = ref()
const ranges = computed(() => rangesFor(props.rows))
const bars = computed(() => props.rows.every(r => [r.open,r.high,r.low,r.close].every(Number.isFinite)))
const priceText = new Intl.NumberFormat('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const tooltipStyle = computed(() => {
  if (!hovered.value) return {}
  const { point } = hovered.value
  const plotWidth = canvas.value.clientWidth
  const plotHeight = canvas.value.clientHeight
  const tooltipWidth = Math.min(184, plotWidth - 16)
  const left = point.x + 14 + tooltipWidth <= plotWidth - 8
    ? point.x + 14 : point.x - 14 - tooltipWidth
  return {
    width: tooltipWidth + 'px',
    left: Math.max(8, left) + 'px',
    top: Math.max(8, Math.min(point.y - 24, plotHeight - 150)) + 'px',
  }
})
const up = '#00b391'
const down = '#f44b60'
let chart, series, markers

function setRange(i) {
  clearSelection()
  selected.value = i
  chart.timeScale().setVisibleLogicalRange({ from: ranges.value[i].start - 0.5, to: props.rows.length - 0.5 })
}

function draw() {
  chart = createChart(canvas.value, {
    autoSize: true,
    layout: { background: { color: 'transparent' }, textColor: props.light ? '#465568' : '#bac3d0' },
    grid: { vertLines: { visible: false }, horzLines: { color: '#8995a51a' } },
    crosshair: { mode: CrosshairMode.Normal },
    rightPriceScale: { borderVisible: false, scaleMargins: { top: .12, bottom: bars.value ? .24 : .1 } },
    timeScale: { borderVisible: false, minBarSpacing: .01, lockVisibleTimeRangeOnResize: true },
    localization: { locale: 'zh-CN', dateFormat: 'yyyy-MM-dd' },
  })
  const priceFormat = { type: 'price', precision: bars.value ? 2 : 4, minMove: bars.value ? .01 : .0001 }
  series = chart.addSeries(AreaSeries, { priceFormat, lineColor: up, lineWidth: 2, topColor: '#00b39142', bottomColor: '#00b39102', pointMarkersVisible: props.rows.length === 1 })
  series.setData(props.rows.map(r => ({ time: r.date, value: r.value })))
  if (bars.value) {
    const volume = chart.addSeries(HistogramSeries, {
      priceScaleId: 'volume', priceFormat: { type: 'volume' }, lastValueVisible: false, priceLineVisible: false,
    })
    volume.priceScale().applyOptions({ scaleMargins: { top: .84, bottom: 0 } })
    volume.setData(props.rows.filter(r => Number.isFinite(r.volume)).map(r => ({
      time: r.date, value: r.volume, color: (r.close >= r.open ? up : down) + '66',
    })))
  }
  markers = createSeriesMarkers(series, tradesFor(props.rows, props.trades, props.symbol))
  chart.subscribeCrosshairMove(({ logical, point }) => {
    const row = props.rows[logical]
    if (!row || !point) {
      hovered.value = undefined
      return
    }
    const previous = props.rows[logical - 1]
    const close = row.close ?? row.value
    const previousClose = previous?.close ?? previous?.value
    const rate = previousClose > 0 ? (close / previousClose - 1) * 100 : null
    hovered.value = { row, point, rate }
  })
  chart.timeScale().subscribeVisibleLogicalRangeChange(range => { visibleRange.value = range })
  width.value = chart.timeScale().width()
  chart.timeScale().subscribeSizeChange(w => { width.value = w })
  setRange(selected.value)
}

const shiftHeld = ref(false)
const visibleRange = ref(null)
const anchor = ref(null)
const end = ref(null)
const width = ref(0)
const selection = computed(() => anchor.value === null ? null : measure(props.rows[anchor.value], props.rows[end.value]))
const band = computed(() => {
  if (!selection.value || !width.value || !visibleRange.value) return {}
  const scale = chart.timeScale()
  const x = scale.logicalToCoordinate(anchor.value)
  const y = scale.logicalToCoordinate(end.value)
  return { left: Math.min(x,y) + 'px', width: Math.max(2,Math.abs(x-y)) + 'px' }
})
function clearSelection() {
  anchor.value = end.value = null
}
function locate(e) {
  const x = e.clientX - e.currentTarget.getBoundingClientRect().left
  const i = Math.round(chart.timeScale().coordinateToLogical(x))
  return Math.min(props.rows.length - 1, Math.max(0, i))
}
function begin(e) {
  if (!e.shiftKey || !e.isPrimary || e.button !== 0) return
  e.currentTarget.setPointerCapture(e.pointerId)
  anchor.value = end.value = locate(e)
}
function move(e) {
  if (shiftHeld.value && anchor.value !== null && e.currentTarget.hasPointerCapture(e.pointerId)) end.value = locate(e)
}
function releaseShift() { shiftHeld.value = false }
function keyup(e) {
  if (e.key === 'Shift') releaseShift()
}
watch(full, () => {
  releaseShift()
  clearSelection()
})
function syncFull() { full.value = document.fullscreenElement === root.value }
async function toggleFull() {
  if (document.fullscreenElement === root.value) return document.exitFullscreen()
  if (full.value) full.value = false
  else {
    try { await root.value.requestFullscreen() }
    catch { full.value = true }
  }
}
function keydown(e) {
  if (full.value && e.key === 'Shift') shiftHeld.value = true
  if (e.key === 'Escape' && !document.fullscreenElement) full.value = false
}
onMounted(() => {
  draw()
  document.addEventListener('fullscreenchange', syncFull)
  document.addEventListener('keydown', keydown)
  document.addEventListener('keyup', keyup)
  window.addEventListener('blur', releaseShift)
})
watch([() => props.light, () => props.rows], () => {
  hovered.value = undefined
  markers = undefined
  chart.remove()
  draw()
})
watch(() => props.trades, () => markers?.setMarkers(tradesFor(props.rows, props.trades, props.symbol)), { deep: true })
onBeforeUnmount(() => {
  document.removeEventListener('fullscreenchange', syncFull)
  document.removeEventListener('keydown', keydown)
  document.removeEventListener('keyup', keyup)
  window.removeEventListener('blur', releaseShift)
  chart.remove()
})
</script>

<template>
  <div ref="root" class="market-chart" :class="{ full }">
    <div class="tools">
      <strong v-if="full">{{ symbol }}</strong>
      <template v-if="full">
        <small>Shift + 拖动测量</small>
        <button v-if="selection" @click="clearSelection">清除</button>
      </template>
      <button class="expand" @click="toggleFull"><FullScreen width="16" />{{ full ? '退出全屏' : '完整图表' }}</button>
    </div>
    <div v-if="full && (shiftHeld || selection)" class="reading" role="status">
      <template v-if="selection">
        {{ selection.first.date }} ({{ selection.first.value }}) → {{ selection.last.date }} ({{ selection.last.value }})
        <b :class="{ loss: selection.change < 0 }">{{ signed(selection.change, bars ? 2 : 4) }}
          {{ selection.rate === null ? '—' : signed(selection.rate) + '%' }}</b>
        相隔 {{ selection.days }} 天 · {{ Math.abs(end - anchor) }} 个交易间隔
      </template>
      <template v-else>在图上按住并拖动，比较两日收盘价</template>
    </div>
    <div class="plot" @pointerleave="hovered = undefined">
      <div ref="canvas" class="canvas"></div>
      <div v-if="hovered && !shiftHeld" class="chart-tooltip" :style="tooltipStyle">
        <strong>{{ hovered.row.date }}</strong>
        <dl>
          <dt>涨跌幅</dt>
          <dd :class="{ gain: hovered.rate > 0, loss: hovered.rate < 0 }">
            {{ hovered.rate === null ? '—' : signed(hovered.rate, 2) + '%' }}
          </dd>
          <template v-if="bars">
            <dt>最高</dt><dd>{{ priceText.format(hovered.row.high) }}</dd>
            <dt>最低</dt><dd>{{ priceText.format(hovered.row.low) }}</dd>
            <dt>收盘</dt><dd>{{ priceText.format(hovered.row.close) }}</dd>
          </template>
          <template v-else>
            <dt>数值</dt><dd>{{ hovered.row.value }}</dd>
          </template>
        </dl>
      </div>
      <div v-if="full" class="overlay" :class="{ active: shiftHeld }" :style="{ width: width + 'px' }"
        @pointerdown="begin" @pointermove="move" @pointerup="move">
        <div v-if="selection" class="band" :class="{ loss: selection.change < 0 }" :style="band"></div>
      </div>
    </div>
    <div v-if="selected === ranges.length - 1" class="legend">可用历史 {{ rows[0].date }} 至 {{ rows.at(-1).date }}</div>
    <nav aria-label="区间涨跌幅">
      <button v-for="(r,i) in ranges" :key="r.label" :aria-pressed="selected === i" @click="setRange(i)">
        {{ r.label }}
        <span :style="{ color: r.rate === null ? 'var(--muted)' : r.rate < 0 ? down : 'var(--trend)' }">
          {{ r.rate === null ? '—' : (r.rate > 0 ? '+' : '') + r.rate.toFixed(2) + '%' }}
        </span>
      </button>
    </nav>
    <a href="https://www.tradingview.com/" target="_blank" rel="noopener">Lightweight Charts™ © 2026 TradingView, Inc.</a>
  </div>
</template>

<style scoped>
.market-chart { background: var(--bg); color: var(--ink); margin: 24px 0; min-width: 0; }
.full { position: fixed; inset: 0; z-index: 4000; margin: 0; display: flex; flex-direction: column; padding: 2vw; overflow: auto; }
.tools, .expand { display: flex; align-items: center; gap: 6px; }
button { background: transparent; color: inherit; border: 0; border-radius: 9px; padding: 9px 14px; cursor: pointer; font: inherit; }
button:hover, [aria-pressed=true] { background: var(--panel); }
.expand { margin-left: auto; border: 1px solid var(--line); font-size: 14px; }
.legend, a { color: var(--muted); font-size: 13px; font-variant-numeric: tabular-nums; }
.legend { margin: 14px 0; line-height: 1.7; }
.chart-tooltip { position: absolute; z-index: 4; pointer-events: none; box-sizing: border-box; padding: 10px 12px; border: 1px solid var(--line); border-radius: 9px; background: var(--panel); color: var(--ink); font-size: 13px; font-variant-numeric: tabular-nums; }
.chart-tooltip dl { display: grid; grid-template-columns: auto 1fr; gap: 4px 8px; margin: 6px 0 0; }
.chart-tooltip dt { color: var(--muted); }
.chart-tooltip dd { margin: 0; text-align: right; }
.chart-tooltip .gain { color: var(--trend); }
.chart-tooltip .loss { color: #e34558; }
.plot { position: relative; height: clamp(290px, 43vh, 550px); }
.full .plot { flex: 1; min-height: 170px; }
nav { display: grid; grid-template-columns: repeat(10, minmax(0, 1fr)); margin: 16px 0; }
nav button { padding: 11px 0; font-size: clamp(11px, 2vw, 16px); }
span { display: block; margin-top: 5px; font-weight: 600; }
a { font-size: 11px; text-decoration: none; }
.canvas, .overlay { position: absolute; inset: 0; }
.overlay { pointer-events: none; z-index: 5; cursor: crosshair; touch-action: none; overflow: hidden; }
.overlay.active { pointer-events: auto; }
.band { position: absolute; inset-block: 0 26px; border-inline: 1px dashed; color: var(--trend); background: color-mix(in srgb, currentColor 16%, transparent); pointer-events: none; }
.reading { padding: 10px; background: var(--panel); font-size: 14px; }
.reading b { margin-inline: 10px; color: var(--trend); }
.band.loss, .reading b.loss { color: #f44b60; }
.market-chart { container-type: inline-size; }
.tools { flex-wrap: wrap; }
nav button { font-size: 14px; }
nav button[aria-pressed=true] { background: color-mix(in srgb, var(--ink) 12%, var(--bg)); }
@container (max-width: 990px) { nav { grid-template-columns: repeat(5, 1fr); } }
@container (max-width: 520px) { nav button { font-size: 11px; } }
</style>
