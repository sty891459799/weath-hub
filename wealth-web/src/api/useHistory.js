import { ref, shallowRef, watch } from 'vue'
import http from './http'

export function useHistory(symbol, isIndex) {
  const history = shallowRef([])
  const status = ref('')
  const loading = ref(false)
  watch([symbol, isIndex], async ([code, index], _, onCleanup) => {
    history.value = []
    status.value = index ? '该指数的历史行情暂未接入' : ''
    loading.value = Boolean(code) && !index
    if (!loading.value) return
    const controller = new AbortController()
    onCleanup(() => controller.abort())
    status.value = '正在加载…'
    try {
      const data = await http.get('/market/history', {
        params: { symbol: code, limit: 5000 },
        signal: controller.signal,
        timeout: 18000,
      })
      if (controller.signal.aborted) return
      history.value = data
      status.value = data.length ? '截至 ' + data.at(-1).date : '暂无数据'
    } catch (error) {
      if (!controller.signal.aborted) status.value = error.message
    } finally {
      if (!controller.signal.aborted) loading.value = false
    }
  }, { immediate: true })
  return { history, status, loading }
}
