<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import zhCN from 'antdv-next/locale/zh_CN'
import { App as AApp, ConfigProvider, Dropdown, Layout, LayoutHeader, Menu } from 'antdv-next'
import type { MenuInfo, MenuProps } from 'antdv-next'
import { DownOutlined, UserOutlined } from '@antdv-next/icons'
import { useAuthStore } from './stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const theme = { token: { colorPrimary: '#5b5bd6' } }

/** 导航 key -> 路由，admin 与 user 共用同一份映射 */
const PATH_BY_KEY: Record<string, string> = {
  chat: '/chat',
  kb: '/kb',
  'qa-records': '/qa-records',
  'login-records': '/login-records',
  users: '/users',
}

const showChrome = computed(() => auth.isLoggedIn && !route.meta.public)

const menuItems = computed<NonNullable<MenuProps['items']>>(() => {
  const items: NonNullable<MenuProps['items']> = [{ key: 'chat', label: '智能问答' }]
  if (auth.isAdmin) {
    items.push(
      { key: 'kb', label: '知识库' },
      { key: 'qa-records', label: '问答记录' },
      { key: 'login-records', label: '登录记录' },
      { key: 'users', label: '用户管理' },
    )
  }
  return items
})

const selectedKeys = computed(() => {
  // 强制改密页不属于任何菜单项
  if (route.path === '/force-password') return []
  const hit = Object.entries(PATH_BY_KEY).find(
    ([, path]) => route.path === path || route.path.startsWith(`${path}/`),
  )
  return [hit ? hit[0] : 'chat']
})

const userName = computed(() => auth.user?.displayName || auth.user?.username || '用户')

const userMenu = computed(() => ({
  items: [{ key: 'logout', label: '退出登录' }],
  onClick: onUserMenuClick,
}))

function onMenuClick(info: MenuInfo): void {
  const path = PATH_BY_KEY[String(info.key)]
  if (path && path !== route.path) void router.push(path)
}

function onUserMenuClick(info: MenuInfo): void {
  if (String(info.key) === 'logout') void auth.logout()
}

onMounted(() => {
  if (!auth.isLoggedIn) return
  // 已登录时每次挂载同步一次当前用户：被降级 / 禁用 / 重置密码 / 角色变更可即时生效
  void (async () => {
    try {
      const me = await auth.fetchMe()
      if (me.mustChangePassword && route.path !== '/force-password') {
        await router.replace('/force-password')
      }
    } catch {
      // 401 已由 http 层统一清 token 跳登录，其余错误静默，不阻塞页面
    }
  })()
})
</script>

<template>
  <ConfigProvider :locale="zhCN" :theme="theme">
    <AApp>
      <Layout v-if="showChrome" class="app-layout">
        <LayoutHeader class="app-header">
          <div class="logo">高教社智能问答平台</div>
          <Menu
            class="app-menu"
            :selected-keys="selectedKeys"
            :items="menuItems"
            theme="dark"
            mode="horizontal"
            @click="onMenuClick"
          />
          <Dropdown :menu="userMenu" placement="bottomRight">
            <button class="user-trigger" type="button">
              <UserOutlined />
              <span class="user-name">{{ userName }}</span>
              <DownOutlined class="user-arrow" />
            </button>
          </Dropdown>
        </LayoutHeader>
        <router-view />
      </Layout>
      <router-view v-else />
    </AApp>
  </ConfigProvider>
</template>

<style scoped>
.app-layout {
  height: 100vh;
}

.app-header {
  display: flex;
  gap: 24px;
  align-items: center;
  padding: 0 24px;
}

.logo {
  font-size: 18px;
  font-weight: 600;
  color: #fff;
  white-space: nowrap;
}

.app-menu {
  flex: 1;
  min-width: 0;
}

.user-trigger {
  display: flex;
  gap: 6px;
  align-items: center;
  padding: 4px 8px;
  font-size: 14px;
  color: rgba(255, 255, 255, 0.85);
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 6px;
}

.user-trigger:hover {
  color: #fff;
  background: rgba(255, 255, 255, 0.08);
}

.user-name {
  max-width: 160px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.user-arrow {
  font-size: 10px;
  opacity: 0.7;
}
</style>
