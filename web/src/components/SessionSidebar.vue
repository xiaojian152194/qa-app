<script setup lang="ts">
import { computed, ref } from 'vue'
import { App as AApp, Button, Dropdown, Empty, Input, Menu, Modal } from 'antdv-next'
import type { MenuInfo, MenuItemType } from 'antdv-next'
import { DeleteOutlined, EditOutlined, MoreOutlined, PlusOutlined } from '@antdv-next/icons'
import { useChatStore } from '../stores/chat'
import { HttpError } from '../api/http'

const store = useChatStore()
const { message } = AApp.useApp()
const renamingId = ref('')
const renameText = ref('')
const renameOpen = ref(false)

const items = computed<MenuItemType[]>(() =>
  store.sessions.map(s => ({ key: s.id, label: s.title })),
)

function openRename(id: string) {
  const s = store.sessions.find(x => x.id === id)
  if (!s) return
  renamingId.value = id
  renameText.value = s.title
  renameOpen.value = true
}

function confirmRename() {
  store.renameSession(renamingId.value, renameText.value)
  renameOpen.value = false
}

function confirmDelete(id: string) {
  Modal.confirm({
    title: '删除会话',
    content: '删除后该会话记录将被标记为已删除，不可恢复，确定删除吗？',
    okText: '删除',
    okButtonProps: { danger: true },
    cancelText: '取消',
    onOk: async () => {
      try {
        await store.deleteSession(id)
      } catch (e) {
        message.error(e instanceof HttpError ? e.userMessage : '删除会话失败')
        throw e
      }
    },
  })
}

function onMenuClick(info: MenuInfo) {
  store.activeId = String(info.key)
}

const actionItems: MenuItemType[] = [
  { key: 'rename', label: '重命名', icon: EditOutlined },
  { key: 'delete', label: '删除', icon: DeleteOutlined, danger: true },
]

function onAction(info: MenuInfo, sessionId: string) {
  const key = String(info.key)
  if (key === 'rename') openRename(sessionId)
  else if (key === 'delete') confirmDelete(sessionId)
}

function menuOf(sessionId: string | number) {
  return {
    items: actionItems,
    onClick: (info: MenuInfo) => onAction(info, String(sessionId)),
  }
}
</script>

<template>
  <div class="sidebar">
    <Button block style="margin: 12px 0" @click="store.createSession()">
      <template #icon><PlusOutlined /></template>
      新建对话
    </Button>
    <Empty v-if="!store.sessions.length" description="暂无会话" />
    <Menu v-else :selected-keys="[store.activeId]" :items="items" @click="onMenuClick">
      <template #labelRender="item">
        <span class="title">{{ item.label }}</span>
      </template>
      <template #extraRender="item">
        <Dropdown :menu="menuOf(item.key)" :trigger="['click']">
          <MoreOutlined class="more" @click.stop />
        </Dropdown>
      </template>
    </Menu>
    <Modal v-model:open="renameOpen" title="重命名会话" ok-text="确定" cancel-text="取消" @ok="confirmRename">
      <Input v-model:value="renameText" :maxlength="20" show-count @press-enter="confirmRename" />
    </Modal>
  </div>
</template>

<style scoped>
.sidebar {
  width: 260px;
  padding: 0 12px;
  background: #fff;
  border-right: 1px solid #f0f0f0;
  overflow-y: auto;
}
.sidebar :deep(.ant-menu) {
  border-inline-end: none;
}
.sidebar :deep(.ant-menu-item) {
  overflow: hidden;
}
.title {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  vertical-align: bottom;
}
.more {
  visibility: hidden;
}
.sidebar :deep(.ant-menu-item:hover .more) {
  visibility: visible;
}
@media (max-width: 768px) {
  .more {
    visibility: visible;
  }
  .sidebar {
    padding: 0 10px;
  }
}
</style>
