<script setup>
import { computed } from 'vue'
import { DollarSign } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Button } from '@/components/ui/button'
import SiteHeader from '../components/SiteHeader.vue'
import { useBeijingTheme } from '../useBeijingTheme'
import { currencies, portfolioCurrency, dividendCurrency, setPortfolioCurrency, setDividendCurrency } from '../currencyPreferences'

const route = useRoute()
const router = useRouter()
const { dark, setTheme } = useBeijingTheme()
const flags = { USD: '🇺🇸', CNY: '🇨🇳', HKD: '🇭🇰' }
const sections = computed(() => [
  { title: '投资组合', value: portfolioCurrency.value, update: setPortfolioCurrency },
  { title: '股息', value: dividendCurrency.value, update: setDividendCurrency },
])
const isCurrency = computed(() => route.name === 'currency-settings')
</script>

<template>
  <div class="settings-page" :class="{ light: !dark }">
    <SiteHeader :dark="dark" @theme-change="setTheme" @brand-click="router.push({ name: 'home' })" />
    <main>
      <RouterLink class="back" :aria-label="isCurrency ? '返回设置' : '返回投资组合'" :to="{ name: isCurrency ? 'settings' : 'home' }">
        <svg width="18" height="18" viewBox="0 0 18 18" fill="none" aria-hidden="true">
          <path d="M16 9H2M9 2L2 9L9 16" stroke="currentColor" stroke-width="1.8" />
        </svg>
      </RouterLink>
      <h1>{{ isCurrency ? '货币与投资组合' : '设置' }}</h1>
      <h2 v-if="!isCurrency">通用</h2>
      <Button v-if="!isCurrency" as-child variant="outline" class="setting-link">
        <RouterLink :to="{ name: 'currency-settings' }">
          <span class="setting-icon" aria-hidden="true"><DollarSign class="setting-currency-symbol" :size="28" /></span>
          <span class="setting-copy"><strong>货币与投资组合</strong><small>投资组合、股息</small></span>
          <span aria-hidden="true">›</span>
        </RouterLink>
      </Button>
      <section v-else class="currency-panel">
        <div v-for="section in sections" :key="section.title" class="currency-section">
          <h2>{{ section.title }}</h2>
          <Select :model-value="section.value" @update:model-value="section.update">
            <SelectTrigger class="currency-trigger" :aria-label="section.title + '货币'">
              <SelectValue>{{ section.value }}</SelectValue>
            </SelectTrigger>
            <SelectContent class="currency-menu">
              <div class="currency-menu-heading">显示货币</div>
              <SelectItem v-for="(name, code) in currencies" :key="code" :value="code" :text-value="code" class="currency-option">
                <span class="currency-flag" aria-hidden="true">{{ flags[code] }}</span>
                <span><strong>{{ code }}</strong><small>{{ name }}</small></span>
              </SelectItem>
            </SelectContent>
          </Select>
        </div>
      </section>
    </main>
  </div>
</template>

<style scoped>
.settings-page { --bg:#030507; --panel:#111927; --hover:#202c3e; --ink:#f6f8fb; --muted:#98a6bb; --line:#243041; color-scheme:dark; background:var(--bg); color:var(--ink); min-height:100dvh; }
.light { --bg:#fff; --panel:#f2f6fa; --hover:#e2eaf2; --ink:#101824; --muted:#566579; --line:#dbe3eb; color-scheme:light; }
main { width:min(900px, 92%); margin:auto; padding:22px 0 56px; }
.back { display:grid; place-items:center; margin-left:auto; width:38px; height:38px; border-radius:50%; background:var(--panel); color:var(--ink); text-decoration:none; font-size:23px; }
.back:hover, .setting-link:hover { background:var(--hover); }
h1 { margin:6px 0 30px; }
h2 { font-size:18px; margin:0 0 16px; }
.setting-link { display:flex; align-items:center; gap:14px; padding:14px 12px; width:100%; height:auto; border:0; box-shadow:none; border-radius:12px; color:inherit; text-decoration:none; }
.setting-icon, .currency-flag { display:grid; place-items:center; width:36px; height:36px; border-radius:50%; background:var(--panel); flex:none; }
.setting-icon { width:60px; height:60px; }
.setting-icon .setting-currency-symbol { width:28px; height:28px; }
.setting-copy { flex:1; }
small { display:block; margin-top:4px; color:var(--muted); }
.currency-panel { display:grid; gap:36px; }
.currency-trigger svg { display:block; flex:none; color:var(--muted); }
.currency-trigger { display:inline-flex; align-items:center; justify-content:space-between; line-height:1; min-width:92px; gap:12px; padding:10px 14px; background:var(--bg); color:var(--ink); border:1px solid var(--line); border-radius:10px; box-shadow:none; cursor:pointer; }
.currency-menu { width:min(320px, calc(100vw - 32px)); padding:0 8px 8px; background:var(--bg); color:var(--ink); border:1px solid var(--line); border-radius:12px; box-shadow:none; z-index:20; }
.currency-option { display:flex; align-items:center; gap:14px; min-height:72px; padding:10px 12px; border-radius:8px; outline:none; cursor:pointer; }

.currency-option :deep([data-selected-icon]) { margin-left:auto; color:#00866d; }
.currency-menu-heading { padding:14px 12px 10px; margin-bottom:4px; border-bottom:1px solid var(--line); font-size:13px; color:var(--muted); }
.currency-option strong { font-size:16px; }
.currency-option small { font-size:13px; }
.currency-option[data-state="checked"] { color:var(--ink); }
.currency-option[data-highlighted] { background:var(--hover); }
.currency-option .currency-flag { font-size:22px; }
</style>