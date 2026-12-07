<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import zhCN from 'antdv-next/locale/zh_CN'
import { App as AApp, ConfigProvider, Layout, LayoutHeader, Menu } from 'antdv-next'
import type { MenuInfo } from 'antdv-next'

const route = useRoute()
const router = useRouter()
const selectedKeys = computed(() => [route.path.startsWith('/kb') ? 'kb' : 'chat'])

function onMenuClick({ key }: MenuInfo) {
  router.push(key === 'kb' ? '/kb' : '/chat')
}
</script>

<template>
  <ConfigProvider :locale="zhCN">
    <AApp>
      <Layout style="height: 100vh">
        <LayoutHeader style="display: flex; align-items: center; gap: 24px">
          <div class="logo">高教社智能问答</div>
          <Menu
            :selected-keys="selectedKeys"
            theme="dark"
            mode="horizontal"
            :items="[
              { key: 'chat', label: '智能问答' },
              { key: 'kb', label: '知识库' },
            ]"
            @click="onMenuClick"
            style="flex: 1; min-width: 0"
          />
        </LayoutHeader>
        <router-view />
      </Layout>
    </AApp>
  </ConfigProvider>
</template>

<style scoped>
.logo {
  color: #fff;
  font-size: 18px;
  font-weight: 600;
  white-space: nowrap;
}
</style>
