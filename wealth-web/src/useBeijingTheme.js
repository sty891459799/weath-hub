import { computed, onMounted, onUnmounted, ref } from 'vue'

const preference = ref(null)

const beijingHour = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'Asia/Shanghai',
  hour: '2-digit',
  hourCycle: 'h23',
})

export function isBeijingDark(date = new Date()) {
  const hour = Number(beijingHour.format(date))
  return hour < 8 || hour >= 19
}

export function useBeijingTheme() {
  const automaticDark = ref(isBeijingDark())
  const automatic = computed(() => preference.value !== 'dark' && preference.value !== 'light')
  const dark = computed(() => automatic.value ? automaticDark.value : preference.value === 'dark')
  const update = () => { automaticDark.value = isBeijingDark() }
  function setTheme(value) {
    preference.value = value ? 'dark' : 'light'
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
  return { dark, automatic, setTheme }
}
