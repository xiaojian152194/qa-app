<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Alert, Avatar, Button } from 'antdv-next'
import { RobotOutlined, UserOutlined } from '@antdv-next/icons'
import ProgressStage from './ProgressStage.vue'
import CitationCard from './CitationCard.vue'
import { renderMarkdown } from '../utils/markdown'
import type { ChatMessage } from '../stores/chat'

const props = defineProps<{ message: ChatMessage }>()
const emit = defineEmits<{ retry: [] }>()

const isUser = computed(() => props.message.role === 'user')
const html = computed(() => renderMarkdown(props.message.content))
// 参考来源区域：刷新历史消息默认收起，流式结束后也收起
const citationsExpanded = ref(props.message.status === 'streaming')
watch(
  () => props.message.status,
  status => {
    citationsExpanded.value = status === 'streaming'
  },
)
const showEmptyHint = computed(
  () =>
    !isUser.value &&
    props.message.status === 'done' &&
    !!props.message.content &&
    props.message.citations.length === 0,
)
const statsLine = computed(() => {
  const s = props.message.statistics
  if (!s) return ''
  return `首 Token ${s.firstTokenRt}ms · ${s.tokensPerSec} tokens/s · 共 ${s.totalTokens} tokens · 总耗时 ${(s.responseTime / 1000).toFixed(1)}s`
})
</script>

<template>
  <div class="row" :class="{ user: isUser }">
    <Avatar v-if="!isUser" style="background: #1677ff; flex-shrink: 0">
      <template #icon><RobotOutlined /></template>
    </Avatar>
    <div class="bubble-wrap">
      <div class="bubble" :class="{ user: isUser }">
        <template v-if="isUser">{{ message.content }}</template>
        <template v-else>
          <ProgressStage :stages="message.stages" :streaming="message.status === 'streaming'" />
          <!-- eslint-disable-next-line vue/no-v-html -->
          <div v-if="html" class="markdown" v-html="html" />
          <div v-else-if="message.status === 'streaming'" class="pending">正在生成…</div>
          <div v-if="message.citations.length" class="citations">
            <div class="cit-title" @click="citationsExpanded = !citationsExpanded">
              参考来源（{{ message.citations.length }}）
              <span class="cit-toggle">{{ citationsExpanded ? '收起' : '展开' }}</span>
            </div>
            <template v-if="citationsExpanded">
              <CitationCard
                v-for="(c, i) in message.citations"
                :key="i"
                :citation="c"
                :index="i"
              />
            </template>
          </div>
          <div v-if="showEmptyHint" class="empty-hint">未检索到引用来源，可换个问法试试</div>
          <Alert
            v-if="message.status === 'error' && message.error"
            type="error"
            :title="message.error"
            show-icon
            style="margin-top: 8px"
          >
            <template #action>
              <Button size="small" @click="emit('retry')">重试</Button>
            </template>
          </Alert>
          <div v-if="statsLine" class="stats">{{ statsLine }}</div>
        </template>
      </div>
    </div>
    <Avatar v-if="isUser" style="background: #87d068; flex-shrink: 0">
      <template #icon><UserOutlined /></template>
    </Avatar>
  </div>
</template>

<style scoped>
.row {
  display: flex;
  gap: 12px;
  margin-bottom: 20px;
}
.row.user {
  flex-direction: row;
  justify-content: flex-end;
}
.bubble-wrap {
  max-width: 78%;
}
.bubble {
  background: #f5f5f5;
  border-radius: 10px;
  padding: 12px 16px;
  line-height: 1.7;
  word-break: break-word;
}
.bubble.user {
  background: #e6f4ff;
  white-space: pre-wrap;
}
.citations {
  margin-top: 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.cit-title {
  font-size: 13px;
  color: #999;
  cursor: pointer;
  user-select: none;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.cit-toggle {
  font-size: 12px;
  color: #b0b0b0;
}
.stats {
  margin-top: 8px;
  font-size: 12px;
  color: #bbb;
}
.empty-hint {
  margin-top: 8px;
  font-size: 12px;
  color: #faad14;
}
.pending {
  color: #999;
}

/* markdown 基础排版 */
.markdown :deep(p) {
  margin: 0 0 8px;
}
.markdown :deep(pre) {
  background: #0d1117;
  color: #e6edf3;
  padding: 12px;
  border-radius: 6px;
  overflow-x: auto;
}
.markdown :deep(code) {
  background: rgba(0, 0, 0, 0.06);
  border-radius: 4px;
  padding: 1px 5px;
}
.markdown :deep(pre code) {
  background: transparent;
  padding: 0;
}
.markdown :deep(ul),
.markdown :deep(ol) {
  padding-left: 22px;
  margin: 0 0 8px;
}
.markdown :deep(table) {
  border-collapse: collapse;
}
.markdown :deep(th),
.markdown :deep(td) {
  border: 1px solid #ddd;
  padding: 4px 10px;
}
@media (max-width: 768px) {
  .row {
    gap: 8px;
    margin-bottom: 14px;
  }
  .row :deep(.ant-avatar) {
    width: 28px;
    height: 28px;
    line-height: 28px;
    font-size: 14px;
  }
  .bubble-wrap {
    max-width: calc(100% - 38px);
  }
  .bubble {
    padding: 10px 12px;
    font-size: 14px;
  }
  .stats {
    font-size: 11px;
    line-height: 1.5;
  }
  .markdown :deep(table) {
    display: block;
    max-width: 100%;
    overflow-x: auto;
  }
  .markdown :deep(img) {
    max-width: 100%;
  }
}
</style>
