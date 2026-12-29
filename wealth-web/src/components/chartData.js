export function signed(n, digits = 2) {
  return (n > 0 ? '+' : '') + n.toFixed(digits)
}

export function measure(a, b) {
  const [first, last] = a.date <= b.date ? [a, b] : [b, a]
  return {
    first, last,
    days: (Date.parse(last.date) - Date.parse(first.date)) / 86400000,
    change: last.value - first.value,
    rate: first.value > 0 ? (last.value / first.value - 1) * 100 : null,
  }
}

export function rangesFor(rows) {
  const last = rows.at(-1)
  function monthsAgo(months) {
    if (!last) return -1
    const date = new Date(last.date)
    const day = date.getUTCDate()
    date.setUTCMonth(date.getUTCMonth() - months + 1, 0)
    date.setUTCDate(Math.min(day, date.getUTCDate()))
    const target = date.toISOString().slice(0, 10)
    return rows.findLastIndex(row => row.date <= target)
  }
  const yearStart = last?.date.slice(0, 4) + '-01-01'
  return [
    ['1天', rows.length - 2], ['5天', rows.length - 6],
    ['1个月', monthsAgo(1)], ['3个月', monthsAgo(3)], ['6个月', monthsAgo(6)],
    ['今年开始到现在', rows.findLastIndex(row => row.date < yearStart)],
    ['1年', monthsAgo(12)], ['5年', monthsAgo(60)], ['10年', monthsAgo(120)],
    ['全部时间', 0],
  ].map(([label, start]) => ({
    label, start: Math.max(0, start),
    rate: rows[start] && rows.length > 1 ? measure(rows[start], last).rate : null,
  }))
}
export function tradesFor(rows, trades, symbol) {
  const dates = new Set(rows.map(row => row.date))
  return trades.filter(t => t.symbol === symbol && dates.has(t.date) &&
    ['BUY', 'SELL'].includes(t.side) && Number(t.price) > 0 && Number(t.quantity) > 0)
    .sort((a, b) => a.date.localeCompare(b.date))
    .map(t => ({
      time: t.date, price: Number(t.price), position: 'atPriceMiddle',
      shape: 'circle',
      color: tradeMarkerColors[t.side],
      label: t.side === 'BUY' ? '买入' : '卖出',
      size: 0.85,
    }))
}

export const tradeMarkerColors = { BUY: '#e44055', SELL: '#267be5' }

