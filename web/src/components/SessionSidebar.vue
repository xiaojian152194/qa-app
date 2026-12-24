<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { App as AApp, Button, Checkbox, Dropdown, Empty, Input, Menu, Modal } from 'antdv-next'
import type { MenuInfo, MenuItemType } from 'antdv-next'
import { DeleteOutlined, EditOutlined, MoreOutlined, PlusOutlined } from '@antdv-next/icons'
import { useChatStore } from '../stores/chat'
import { HttpError } from '../api/http'

const store = useChatStore()
const { message } = AApp.useApp()
const renamingId = ref('')
const renameText = ref('')
const renameOpen = ref(false)
const batchMode = ref(false)
const selectedIds = ref<string[]>([])

const items = computed<MenuItemType[]>(() =>
  store.sessions.map(s => ({ key: s.id, label: s.title })),
)

const allSelected = computed(
  () => store.sessions.length > 0 && selectedIds.value.length === store.sessions.length,
)
const indeterminate = computed(
  () => selectedIds.value.length > 0 && selectedIds.value.length < store.sessions.length,
)

watch(
  () => store.sessions.map(s => s.id),
  ids => {
    selectedIds.value = selectedIds.value.filter(id => ids.includes(id))
  },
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
  if (batchMode.value) {
    toggleSelect(String(info.key))
    return
  }
  store.activeId = String(info.key)
}

function toggleBatchMode(): void {
  batchMode.value = !batchMode.value
  if (!batchMode.value) selectedIds.value = []
}

function toggleSelect(id: string): void {
  if (selectedIds.value.includes(id)) {
    selectedIds.value = selectedIds.value.filter(x => x !== id)
  } else {
    selectedIds.value = [...selectedIds.value, id]
  }
}

function toggleSelectAll(checked: boolean): void {
  selectedIds.value = checked ? store.sessions.map(s => s.id) : []
}

function onSelectAllChange(event: { target: { checked: boolean } }): void {
  toggleSelectAll(event.target.checked)
}

function confirmBatchDelete(): void {
  const ids = [...selectedIds.value]
  if (!ids.length) return
  Modal.confirm({
    title: `删除选中的 ${ids.length} 个会话？`,
    content: '删除后这些会话记录将被标记为已删除，不可恢复，确定删除吗？',
    okText: '删除',
    okButtonProps: { danger: true },
    cancelText: '取消',
    onOk: async () => {
      try {
        const deleted = await store.deleteSessions(ids)
        message.success(`已删除 ${deleted} 条记录`)
        selectedIds.value = []
        batchMode.value = false
      } catch (e) {
        message.error(e instanceof HttpError ? e.userMessage : '批量删除会话失败')
        throw e
      }
    },
  })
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
    <div v-if="store.sessions.length" class="batch-bar">
      <Button type="link" size="small" @click="toggleBatchMode">
        {{ batchMode ? '取消批量' : '批量管理' }}
      </Button>
      <template v-if="batchMode">
        <Checkbox :checked="allSelected" :indeterminate="indeterminate" @change="onSelectAllChange">
          全选
        </Checkbox>
        <Button danger size="small" :disabled="!selectedIds.length" @click="confirmBatchDelete">
          删除({{ selectedIds.length }})
        </Button>
      </template>
    </div>
    <Empty v-if="!store.sessions.length" description="暂无会话" />
    <Menu v-else :selected-keys="[store.activeId]" :items="items" @click="onMenuClick">
      <template #labelRender="item">
        <span class="session-label">
          <span v-show="batchMode" class="batch-check" @click.stop>
            <Checkbox
              :checked="selectedIds.includes(String(item.key))"
              @change="toggleSelect(String(item.key))"
            />
          </span>
          <span class="title">{{ item.label }}</span>
        </span>
      </template>
      <template #extraRender="item">
        <!-- 始终返回一个元素，避免切换批量模式时 Menu 的 label/extra 结构变化导致标题消失 -->
        <span v-show="!batchMode">
          <Dropdown :menu="menuOf(item.key)" :trigger="['click']">
            <MoreOutlined class="more" @click.stop />
          </Dropdown>
        </span>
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
.batch-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin: -4px 0 8px;
}
.batch-bar :deep(.ant-btn) {
  padding-inline: 4px;
}
.session-label {
  display: flex;
  gap: 6px;
  align-items: center;
  min-width: 0;
}
.batch-check {
  flex: 0 0 auto;
}
.title {
  display: block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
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
