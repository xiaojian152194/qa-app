<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { CheckCircleFilled, LoadingOutlined } from '@antdv-next/icons'

const props = defineProps<{ stages: string[]; streaming: boolean }>()
// 刷新页面/历史消息默认收起，仅正在流式输出时展开
const expanded = ref(props.streaming)

// 流结束后自动收起
watch(
  () => props.streaming,
  v => {
    expanded.value = v
  },
)

const current = computed(() => (props.streaming ? props.stages[props.stages.length - 1] : ''))
const doneCount = computed(() => (props.streaming ? props.stages.length - 1 : props.stages.length))
</script>

<template>
  <div v-if="stages.length" class="progress-stage" @click="expanded = !expanded">
    <div class="summary">
      <LoadingOutlined v-if="streaming" spin />
      <CheckCircleFilled v-else style="color: #52c41a" />
      <span v-if="streaming">{{ current || stages[stages.length - 1] }}</span>
      <span v-else>已完成 {{ doneCount }} 个检索阶段</span>
      <span class="toggle">{{ expanded ? '收起' : '展开' }}</span>
    </div>
    <ul v-if="expanded" class="stages">
      <li
        v-for="(s, i) in stages"
        :key="i"
        :class="{ current: streaming && i === stages.length - 1 }"
      >
        {{ s }}
      </li>
    </ul>
  </div>
</template>

<style scoped>
.progress-stage {
  cursor: pointer;
  user-select: none;
  background: #f7f9fc;
  border: 1px solid #eef1f6;
  border-radius: 8px;
  padding: 8px 12px;
  margin-bottom: 8px;
  font-size: 13px;
  color: #666;
}
.summary {
  display: flex;
  align-items: center;
  gap: 8px;
}
.toggle {
  margin-left: auto;
  color: #999;
  font-size: 12px;
}
.stages {
  margin: 8px 0 0;
  padding-left: 24px;
}
.stages li.current {
  color: #1677ff;
}
</style>
