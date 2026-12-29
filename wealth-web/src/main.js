import { createApp } from 'vue'
import ui from '@nuxt/ui/vue-plugin'
import './nuxt-ui.css'
import './style.css'
import App from './App.vue'

import router from './router'

createApp(App).use(router).use(ui).mount('#app')

