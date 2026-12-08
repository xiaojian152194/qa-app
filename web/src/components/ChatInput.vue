<script setup lang="ts">
import { ref } from 'vue'
import { Button, TextArea, Tooltip } from 'antdv-next'
import { SendOutlined, StopOutlined } from '@antdv-next/icons'
import { MAX_INPUT_LENGTH } from '../config'

const props = defineProps<{ streaming: boolean }>()
const emit = defineEmits<{ send: [text: string]; stop: [] }>()

const text = ref('')

function doSend() {
  const v = text.value.trim()
  if (!v || props.streaming) return
  emit('send', v)
  text.value = ''
}

function onKeydown(e: KeyboardEvent) {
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
      :auto-size="{ minRows: 1, maxRows: 8 }"
      placeholder="请输入问题，Enter 发送，Shift+Enter 换行"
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
</style>
