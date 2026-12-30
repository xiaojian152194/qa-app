import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import ChatView from '../views/ChatView.vue'
import ForcePasswordView from '../views/ForcePasswordView.vue'
import LoginRecordsView from '../views/LoginRecordsView.vue'
import LoginView from '../views/LoginView.vue'
import OAuthCallbackView from '../views/OAuthCallbackView.vue'
import QaRecordsView from '../views/QaRecordsView.vue'
import UsersView from '../views/UsersView.vue'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/chat' },
    { path: '/login', name: 'login', component: LoginView, meta: { public: true } },
    { path: '/oauth/callback', name: 'oauth-callback', component: OAuthCallbackView },
    { path: '/force-password', name: 'force-password', component: ForcePasswordView },
    { path: '/chat', name: 'chat', component: ChatView },
    {
      path: '/users',
      name: 'users',
      component: UsersView,
      meta: { admin: true, title: '用户管理' },
    },
    {
      path: '/qa-records',
      name: 'qa-records',
      component: QaRecordsView,
      meta: { admin: true, title: '问答记录' },
    },
    {
      path: '/login-records',
      name: 'login-records',
      component: LoginRecordsView,
      meta: { admin: true, title: '登录记录' },
    },
  ],
})

router.beforeEach(async to => {
  const auth = useAuthStore()

  // 统一认证回调页负责加载用户信息，期间不做必须改密/角色判断
  if (to.path === '/oauth/callback') return true

  // 公开页（登录）：已登录直接进问答，未登录放行
  if (to.meta.public) {
    return auth.isLoggedIn ? '/chat' : true
  }

  // 其余页面必须登录，并记住原目标以便登录后回跳
  if (!auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  // 新标签页只有会话 Cookie、没有用户缓存：先向后端补齐用户信息再判断角色/改密
  if (!auth.user) {
    try {
      await auth.fetchMe()
    } catch {
      // token 失效时 http 层已清理登录态，下面统一回登录页
    }
    if (!auth.isLoggedIn) {
      return { path: '/login', query: { redirect: to.fullPath } }
    }
  }

  // 首登强制改密（/force-password 本身需要已登录）
  if (auth.mustChangePassword && to.path !== '/force-password') {
    return '/force-password'
  }

  // 管理页面仅 admin 可进
  if (to.meta.admin && !auth.isAdmin) {
    return '/chat'
  }

  return true
})
