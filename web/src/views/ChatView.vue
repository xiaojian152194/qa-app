<script setup lang="ts">
import { nextTick, onMounted, ref, watch } from 'vue'
import { Empty } from 'antdv-next'
import { useChatStore } from '../stores/chat'
import { useAuthStore } from '../stores/auth'
import SessionSidebar from '../components/SessionSidebar.vue'
import MessageBubble from '../components/MessageBubble.vue'
import ChatInput from '../components/ChatInput.vue'

const store = useChatStore()
const auth = useAuthStore()
const listRef = ref<HTMLElement>()

onMounted(() => {
  // 会话按登录用户隔离，切换账号后不会看到别人的历史
  store.setOwner(auth.user?.id)
  store.loadFromStorage()
})

// 登录用户变化（如刷新后 fetchMe 补全用户信息）时切换会话归属
watch(
  () => auth.user?.id,
  id => store.setOwner(id),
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
    <SessionSidebar />
    <div class="chat-main">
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
</style>
