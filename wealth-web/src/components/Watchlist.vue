<script setup>
import StockLogo from './StockLogo.vue'
import { stocks } from './watchlistData'

defineProps({ symbol: String })
const emit = defineEmits(['select'])

// 仅用于展示的走势，未接入行情服务。
function points(stock, range = 0) {
  if (!stock) return '0,50 100,50'
  const seed = stocks.indexOf(stock) + 1 + range * 13
  return Array.from({ length: 81 }, (_, i) => {
    const y = 50 + (40-i)*Math.sign(stock[3])*0.56 + 12*Math.sin(i/6+seed) +
      7*Math.cos(i/2+seed) + 6*Math.sin(i*seed*3.7)
    return i*1.25 + ',' + y
  }).join(' ')
}
</script>

<template>
      <aside>
        <h2>自选列表 <small>示例数据</small></h2>
        <div class="watchlist-rows">
        <button v-for="stock in stocks" :key="stock[0]" :aria-pressed="symbol === stock[0]" :class="{ active: symbol === stock[0], down: stock[3] < 0 }" @click="emit('select', stock)">
          <StockLogo :symbol="stock[0]" />
          <span>{{ stock[0] }}<small>{{ stock[1] }}</small></span>
          <svg viewBox="0 0 100 100" preserveAspectRatio="none"><polyline :points="points(stock)" vector-effect="non-scaling-stroke" /></svg>
          <span>${{ stock[2] }}<small class="rate">{{ stock[3] > 0 ? '+' : '' }}{{ stock[3].toFixed(2) }}%</small></span>
        </button>

        </div>
      </aside>
</template>

<style scoped>
aside { align-self: start; overflow: hidden; background: var(--panel); border-radius: 12px; }
h2 { display: flex; align-items: center; justify-content: space-between; padding: 20px; margin: 0; font-size: 17px; border-bottom: 1px solid var(--bg); }
button { display: grid; width: 100%; grid-template-columns: 36px minmax(0, 1fr) 22% auto; gap: 4px; align-items: center; padding: 12px 16px; text-align: left; font: inherit; font-size: 14px; font-weight: bold; color: inherit; background: transparent; border: 0; cursor: pointer; --logo-size: 29px; }
button:is(:hover, .active) { background: var(--hover); }
button span:last-child { text-align: right; }
small { display: block; font-size: 12px; font-weight: normal; color: var(--muted); overflow-wrap: anywhere; }
svg { width: 100%; height: 34px; }
polyline { fill: none; stroke: var(--trend); stroke-width: 1.3; }
.rate { color: var(--trend); }
.down { --trend: #f45d55; }
</style>
