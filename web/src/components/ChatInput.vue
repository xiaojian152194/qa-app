<script setup lang="ts">
import { computed, ref } from 'vue'
import { Button, TextArea, Tooltip } from 'antdv-next'
import { SendOutlined, StopOutlined } from '@antdv-next/icons'
import { MAX_INPUT_LENGTH } from '../config'
import { useIsMobile } from '../utils/viewport'

const props = defineProps<{ streaming: boolean }>()
const emit = defineEmits<{ send: [text: string]; stop: [] }>()

const text = ref('')
const isMobile = useIsMobile()
const autoSize = computed(() => ({
  minRows: isMobile.value ? 3 : 5,
  maxRows: isMobile.value ? 3 : 5,
}))
const placeholder = computed(() =>
  isMobile.value ? '请输入问题，点击发送按钮提交' : '请输入问题，Enter 发送，Shift+Enter 换行',
)

function doSend() {
  const v = text.value.trim()
  if (!v || props.streaming) return
  emit('send', v)
  text.value = ''
}

function onKeydown(e: KeyboardEvent) {
  // 手机软键盘上 Enter 保持换行，发送由按钮触发
  if (isMobile.value) return
  if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
    e.preventDefault()
    doSend()
  }
}
</script>

<template>
  <div class="chat-input">
    <TextArea
      v-model:value="text"
      :maxlength="MAX_INPUT_LENGTH"
      :auto-size="autoSize"
      :placeholder="placeholder"
      :disabled="streaming"
      @keydown="onKeydown"
    />
    <Tooltip :title="streaming ? '停止生成' : '发送'">
      <Button v-if="!streaming" type="primary" :disabled="!text.trim()" @click="doSend">
        <template #icon><SendOutlined /></template>
      </Button>
      <Button v-else danger @click="emit('stop')">
        <template #icon><StopOutlined /></template>
      </Button>
    </Tooltip>
    <span class="counter">{{ text.length }}/{{ MAX_INPUT_LENGTH }}</span>
  </div>
</template>

<style scoped>
.chat-input {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  padding: 12px 24px 16px;
  background: #fff;
  border-top: 1px solid #f0f0f0;
}
.chat-input :deep(.ant-textarea) {
  flex: 1;
}
.counter {
  font-size: 12px;
  color: #999;
  padding-bottom: 8px;
}
@media (max-width: 768px) {
  .chat-input {
    gap: 6px;
    padding: 8px 10px calc(8px + env(safe-area-inset-bottom, 0px));
  }
  .chat-input :deep(textarea) {
    font-size: 16px;
  }
  .chat-input :deep(.ant-btn) {
    flex-shrink: 0;
    width: 40px;
    height: 40px;
  }
  .counter {
    display: none;
  }
}
</style>
