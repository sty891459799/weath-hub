import { ref } from 'vue'
export const currencies = { USD: '美元', CNY: '人民币', HKD: '港币' }

function preference(key) {
  const saved = localStorage.getItem(key)
  const value = ref(Object.hasOwn(currencies, saved) ? saved : 'USD')
  return {
    value,
    set(code) {
      if (!Object.hasOwn(currencies, code)) return
      value.value = code
      localStorage.setItem(key, code)
    },
  }
}

export const { value: portfolioCurrency, set: setPortfolioCurrency } = preference('wealth.currency.portfolio')
export const { value: dividendCurrency, set: setDividendCurrency } = preference('wealth.currency.dividend')

export function formatCurrency(amount, currency) {
  return new Intl.NumberFormat('zh-CN', { style: 'currency', currency }).format(amount)
}
