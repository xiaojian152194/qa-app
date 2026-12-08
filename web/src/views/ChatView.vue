<script setup lang="ts">
import { nextTick, onMounted, ref, watch } from 'vue'
import { Empty } from 'antdv-next'
import { useChatStore } from '../stores/chat'
import SessionSidebar from '../components/SessionSidebar.vue'
import MessageBubble from '../components/MessageBubble.vue'
import ChatInput from '../components/ChatInput.vue'

const store = useChatStore()
const listRef = ref<HTMLElement>()

onMounted(() => {
  store.loadFromStorage()
})

async function scrollToBottom() {
  await nextTick()
  if (listRef.value) listRef.value.scrollTop = listRef.value.scrollHeight
}

// 消息数量或最后一条内容变化时滚到底
watch(
  () => {
    const msgs = store.activeSession?.messages ?? []
    return [msgs.length, msgs[msgs.length - 1]?.content, msgs[msgs.length - 1]?.status]
  },
  scrollToBottom,
  { deep: false },
)

function onSend(text: string) {
  store.send(text)
}

function onRetry() {
  const msgs = store.activeSession?.messages ?? []
  const lastUser = [...msgs].reverse().find(m => m.role === 'user')
  if (lastUser) store.send(lastUser.content)
}
</script>

<template>
  <div class="chat-layout">
    <SessionSidebar />
    <div class="chat-main">
      <div ref="listRef" class="message-list">
        <Empty
          v-if="!store.activeSession?.messages.length"
          description="向高教社知识库提个问题吧"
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
