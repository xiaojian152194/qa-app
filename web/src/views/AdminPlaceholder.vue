<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { Tag } from 'antdv-next'

const route = useRoute()
const title = computed(() => (typeof route.meta.title === 'string' ? route.meta.title : '管理页面'))
</script>

<template>
  <div class="admin-placeholder">
    <div class="placeholder-card">
      <Tag color="processing">建设中</Tag>
      <h2 class="placeholder-title">{{ title }}</h2>
      <p class="placeholder-tip">该功能将在后续任务中上线，敬请期待。</p>
    </div>
  </div>
</template>

<style scoped>
.admin-placeholder {
  display: flex;
  flex: 1;
  align-items: center;
  justify-content: center;
  min-height: 0;
  padding: 40px 16px;
  overflow: auto;
  background: #f7f8fc;
}

.placeholder-card {
  width: 420px;
  max-width: 100%;
  padding: 40px 32px;
  text-align: center;
  background: #fff;
  border-radius: 16px;
  box-shadow: 0 12px 32px rgba(28, 32, 51, 0.08);
}

.placeholder-title {
  margin: 16px 0 8px;
  font-size: 22px;
  font-weight: 700;
  color: #1c2033;
}

.placeholder-tip {
  margin: 0;
  font-size: 14px;
  color: #7c819b;
}
</style>
