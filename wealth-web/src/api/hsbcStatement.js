import http from './http'

export function deleteManualTrade(sourceRef) {
  return http.delete('/trades/hsbc/manual', { params: { sourceRef } })
}

export function saveManualTrade(trade) {
  return http.post('/trades/hsbc/manual', trade)
}

export function readStatement(file) {
  const form = new FormData()
  form.append('file', file)
  return http.post('/trades/hsbc/preview', form, { timeout: 30_000 })
}

export function confirmStatements(rows) {
  return http.post('/trades/hsbc/confirm', rows)
}

export function listStatements() {
  return http.get('/trades/hsbc/trades')
}

export function listStockTrades(symbol, signal) {
  return http.get('/trades/hsbc/trades', { params: { symbol }, signal })
}

export function listStockHoldings(signal) {
  return http.get('/trades/hsbc/holdings', { signal })
}

export function pageStatements(params, signal) {
  return http.get('/trades/hsbc/trades/page', { params, signal })
}
