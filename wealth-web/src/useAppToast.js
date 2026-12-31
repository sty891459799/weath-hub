import { useToast } from '@nuxt/ui/composables'

const statusIcons = {
  error: 'i-lucide-circle-alert',
  success: 'i-lucide-circle-check',
}

export function useAppToast() {
  const toast = useToast()
  return {
    add(options) {
      return toast.add({
        icon: statusIcons[options.color],
        ...options,
        ui: {
          root: 'justify-center',
          wrapper: 'flex-initial text-center',
          ...options.ui,
        },
        close: false,
      })
    },
  }
}
