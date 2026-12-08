import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import { router } from './router'
import { useAuthStore } from './stores/auth'
import 'antdv-next/dist/reset.css'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)
// 首次路由解析前恢复登录态，避免刷新后被守卫误判为未登录
useAuthStore(pinia).restore()
app.use(router)
app.mount('#app')
