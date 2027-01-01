import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import App from './App.vue'
import router from './router'
import { setUnauthorizedHandler } from './api/http'
import { useUserStore } from './stores/user'
import './styles/index.css'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)
app.use(router)
app.use(ElementPlus, { locale: zhCn })

// 任意受保护接口返回 401 时：清理登录状态并跳转登录页（携带当前地址以便登录后返回）
setUnauthorizedHandler(() => {
  const userStore = useUserStore(pinia)
  userStore.clearSession()
  const current = router.currentRoute.value
  if (current.name === 'login') {
    return
  }
  const redirect = current.fullPath && current.fullPath !== '/' ? { redirect: current.fullPath } : {}
  void router.replace({ name: 'login', query: redirect })
})

app.mount('#app')
