<script setup lang="ts">
import { nextTick, onMounted, ref, watch } from 'vue'
import { Button, Empty } from 'antdv-next'
import { MenuOutlined, PlusOutlined } from '@antdv-next/icons'
import { useChatStore } from '../stores/chat'
import { useAuthStore } from '../stores/auth'
import SessionSidebar from '../components/SessionSidebar.vue'
import MessageBubble from '../components/MessageBubble.vue'
import ChatInput from '../components/ChatInput.vue'

const store = useChatStore()
const auth = useAuthStore()
const listRef = ref<HTMLElement>()
const sidebarOpen = ref(false)

function initSessions() {
  // 会话按登录用户隔离，切换账号后不会看到别人的历史
  store.setOwner(auth.user?.id)
  store.loadFromStorage()
  // 服务端历史用于手机 / 其他浏览器找回问答记录
  if (auth.isLoggedIn) void store.syncHistory()
}

onMounted(initSessions)

// 登录用户变化（如刷新后 fetchMe 补全用户信息）时切换会话归属
watch(
  () => auth.user?.id,
  id => {
    store.setOwner(id)
    store.loadFromStorage()
    if (id != null && auth.isLoggedIn) void store.syncHistory()
  },
)

// 选择或新建会话后收起移动端侧栏
watch(
  () => store.activeId,
  () => {
    sidebarOpen.value = false
  },
)

async function scrollToBottom() {
  await nextTick()
  if (listRef.value) listRef.value.scrollTop = listRef.value.scrollHeight
}

// 最后一条消息任意可见内容变化都滚到底：
// 包括正文增量、检索阶段追加、引用到达、统计行出现，避免「等答案出来才滚下去」
watch(
  () => {
    const msgs = store.activeSession?.messages ?? []
    const last = msgs[msgs.length - 1]
    return [
      msgs.length,
      last?.id,
      last?.status,
      last?.content,
      last?.stages.length ?? 0,
      last?.citations.length ?? 0,
      last?.statistics != null,
    ]
  },
  scrollToBottom,
  { deep: false },
)

function onSend(text: string) {
  store.send(text)
}

function onRetry() {
  store.retry()
}
</script>

<template>
  <div class="chat-layout">
    <div v-if="sidebarOpen" class="sidebar-backdrop" @click="sidebarOpen = false"></div>
    <div class="sidebar-shell" :class="{ open: sidebarOpen }">
      <SessionSidebar />
    </div>
    <div class="chat-main">
      <div class="mobile-chat-bar">
        <Button type="text" size="small" @click="sidebarOpen = true">
          <template #icon><MenuOutlined /></template>
          历史对话
        </Button>
        <span class="mobile-title">{{ store.activeSession?.title || '智能问答' }}</span>
        <Button type="text" size="small" @click="store.createSession()">
          <template #icon><PlusOutlined /></template>
          新对话
        </Button>
      </div>
      <div ref="listRef" class="message-list">
        <Empty
          v-if="!store.activeSession?.messages.length"
          description="向知识库提个问题吧"
          style="margin-top: 15vh"
        />
        <MessageBubble
          v-for="m in store.activeSession?.messages ?? []"
          :key="m.id"
          :message="m"
          @retry="onRetry"
        />
      </div>
      <ChatInput :streaming="store.streaming" @send="onSend" @stop="store.stop" />
    </div>
  </div>
</template>

<style scoped>
.chat-layout {
  display: flex;
  flex: 1;
  min-height: 0;
  background: #fff;
  position: relative;
  overflow: hidden;
}
.sidebar-shell {
  display: flex;
  flex: 0 0 auto;
  min-height: 0;
}
.sidebar-backdrop,
.mobile-chat-bar {
  display: none;
}
.chat-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.message-list {
  flex: 1;
  overflow-y: auto;
  padding: 24px;
}
@media (max-width: 768px) {
  .sidebar-shell {
    position: fixed;
    top: 0;
    bottom: 0;
    left: 0;
    z-index: 1200;
    width: min(82vw, 300px);
    background: #fff;
    transform: translateX(-100%);
    transition: transform 0.2s ease;
    box-shadow: 2px 0 18px rgba(0, 0, 0, 0.16);
  }
  .sidebar-shell.open {
    transform: translateX(0);
  }
  .sidebar-shell :deep(.sidebar) {
    width: 100%;
    height: 100%;
    box-sizing: border-box;
  }
  .sidebar-backdrop {
    display: block;
    position: fixed;
    inset: 0;
    z-index: 1100;
    background: rgba(0, 0, 0, 0.35);
  }
  .mobile-chat-bar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
    flex-shrink: 0;
    padding: 6px 8px;
    background: #fff;
    border-bottom: 1px solid #f0f0f0;
  }
  .mobile-title {
    flex: 1;
    min-width: 0;
    text-align: center;
    font-size: 14px;
    font-weight: 600;
    color: #1c2033;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
  .message-list {
    padding: 12px;
  }
}
</style>
