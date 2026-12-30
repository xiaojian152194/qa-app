<script setup lang="ts">
import { onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

function safeTarget(raw: unknown): string {
  if (typeof raw !== 'string') return '/chat'
  const target = raw.trim()
  if (!target.startsWith('/') || target.startsWith('//')) return '/chat'
  if (target.startsWith('/login') || target.startsWith('/oauth/callback')) return '/chat'
  return target
}

onMounted(async () => {
  try {
    // 后端回调已写入会话 Cookie，这里补齐当前用户信息并覆盖旧缓存
    await auth.fetchMe()
    if (auth.mustChangePassword) {
      await router.replace('/force-password')
      return
    }
    await router.replace(safeTarget(route.query.redirect))
  } catch {
    await router.replace({
      path: '/login',
      query: { oauth_error: '统一认证登录已失效，请重新登录' },
    })
  }
})
</script>

<template>
  <div class="oauth-callback">
    <div class="oauth-callback-card">
      <div class="oauth-callback-spinner"></div>
      <p>正在登录，请稍候…</p>
    </div>
  </div>
</template>

<style scoped>
.oauth-callback {
  display: flex;
  flex: 1;
  align-items: center;
  justify-content: center;
  min-height: 0;
  background: #f7f8fc;
}
.oauth-callback-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
  padding: 36px 48px;
  font-size: 14px;
  color: #4a4f68;
  background: #fff;
  border-radius: 14px;
  box-shadow: 0 10px 32px rgba(28, 32, 51, 0.08);
}
.oauth-callback-spinner {
  width: 32px;
  height: 32px;
  border: 3px solid #e6e8f5;
  border-top-color: #5b5bd6;
  border-radius: 50%;
  animation: oauth-spin 0.8s linear infinite;
}
@keyframes oauth-spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
