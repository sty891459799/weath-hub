import { computed, onMounted, onUnmounted, ref } from 'vue'

const storageKey = 'wealth.theme.preference'
const preference = ref(null)
const beijingDate = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Shanghai',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
})

const beijingHour = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'Asia/Shanghai',
  hour: '2-digit',
  hourCycle: 'h23',
})

export function isBeijingDark(date = new Date()) {
  const hour = Number(beijingHour.format(date))
  return hour < 8 || hour >= 19
}

function themePeriod(now) {
  const theme = isBeijingDark(now) ? 'dark' : 'light'
  const day = beijingDate.format(new Date(now.getTime() - 8 * 60 * 60 * 1000))
  return { theme, period: day + '/' + theme }
}

function saveTheme(value) {
  preference.value = value
  localStorage.setItem(storageKey, JSON.stringify(value))
}

function update() {
  const current = themePeriod(new Date())
  if (preference.value?.period === current.period) return
  try {
    const saved = JSON.parse(localStorage.getItem(storageKey))
    if (saved?.period === current.period && ['dark', 'light'].includes(saved.theme)) {
      preference.value = saved
      return
    }
  } catch {
    // Ignore an invalid stored preference.
  }
  saveTheme(current)
}

export function useBeijingTheme() {
  update()
  const dark = computed(() => preference.value.theme === 'dark')
  function setTheme(value) {
    saveTheme({ ...themePeriod(new Date()), theme: value ? 'dark' : 'light' })
  }
  let timer
  onMounted(() => {
    timer = window.setInterval(update, 1000)
    document.addEventListener('visibilitychange', update)
  })
  onUnmounted(() => {
    window.clearInterval(timer)
    document.removeEventListener('visibilitychange', update)
  })
  return { dark, setTheme }
}
