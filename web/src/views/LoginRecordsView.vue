<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import {
  App as AApp,
  Button,
  DatePicker,
  Input,
  Select,
  Table,
  Tag,
} from 'antdv-next'
import { HttpError } from '../api/http'
import { listLoginRecords } from '../api/records'
import type { LoginRecordItem } from '../api/records'

const { message } = AApp.useApp()

const loading = ref(false)
const records = ref<LoginRecordItem[]>([])
const user = ref('')
const successFilter = ref('')
// RangePicker 的 v-model 值类型是 Dayjs 元组，这里只用于清空，故不关心具体类型
const rangeDates = ref<any>(null)
const from = ref('')
const to = ref('')
const pagination = reactive({
  current: 1,
  pageSize: 10,
  total: 0,
  showSizeChanger: true,
  showTotal: (total: number) => `共 ${total} 条`,
})

const successOptions = [
  { value: '', label: '全部结果' },
  { value: 'true', label: '成功' },
  { value: 'false', label: '失败' },
]

const columns = [
  { title: '时间', dataIndex: 'loginAt', key: 'loginAt', width: 170 },
  { title: '账号', dataIndex: 'username', key: 'username', width: 200, ellipsis: true },
  { title: '结果', key: 'success', width: 90 },
  { title: 'IP', dataIndex: 'ip', key: 'ip', width: 150, ellipsis: true },
  { title: 'User-Agent', dataIndex: 'userAgent', key: 'userAgent', width: 360, ellipsis: true },
  { title: '说明', dataIndex: 'message', key: 'message', width: 240, ellipsis: true },
]

function onRangeChange(_dates: unknown, dateStrings: [string, string]): void {
  const start = dateStrings?.[0] ?? ''
  const end = dateStrings?.[1] ?? ''
  if (!start || !end) {
    from.value = ''
    to.value = ''
  } else {
    // 后端要求 yyyy-MM-dd HH:mm:ss：开始日取 00:00:00，结束日取 23:59:59
    from.value = `${start} 00:00:00`
    to.value = `${end} 23:59:59`
  }
  pagination.current = 1
  void load()
}

async function load(): Promise<void> {
  loading.value = true
  try {
    const data = await listLoginRecords({
      page: pagination.current,
      size: pagination.pageSize,
      user: user.value.trim() || undefined,
      success: successFilter.value === '' ? undefined : successFilter.value === 'true',
      from: from.value || undefined,
      to: to.value || undefined,
    })
    records.value = data.list
    pagination.total = data.total
  } catch (e) {
    message.error(e instanceof HttpError ? e.userMessage : '登录记录加载失败')
  } finally {
    loading.value = false
  }
}

function search(): void {
  pagination.current = 1
  void load()
}

function resetFilters(): void {
  user.value = ''
  successFilter.value = ''
  rangeDates.value = null
  from.value = ''
  to.value = ''
  pagination.current = 1
  void load()
}

function onTableChange(pag: { current?: number; pageSize?: number }): void {
  pagination.current = pag.current ?? 1
  pagination.pageSize = pag.pageSize ?? 10
  void load()
}

onMounted(load)
</script>

<template>
  <div class="admin-page">
    <div class="page-card">
      <div class="page-head">
        <div>
          <h2 class="page-title">登录记录</h2>
          <p class="page-desc">查看账号登录结果、来源 IP 与客户端信息</p>
        </div>
      </div>

      <div class="toolbar">
        <Input
          v-model:value="user"
          class="toolbar-number"
          placeholder="用户账号 / 姓名"
          allow-clear
          :maxlength="64"
          style="width: 200px"
          @press-enter="search"
        />
        <Select
          v-model:value="successFilter"
          class="toolbar-select"
          :options="successOptions"
        />
        <DatePicker.RangePicker
          v-model:value="rangeDates"
          format="YYYY-MM-DD"
          style="width: 260px"
          @change="onRangeChange"
        />
        <Button type="primary" @click="search">搜索</Button>
        <Button @click="resetFilters">重置</Button>
      </div>

      <Table
        :columns="columns"
        :data-source="records"
        :loading="loading"
        :pagination="pagination"
        :scroll="{ x: 1210 }"
        table-layout="fixed"
        row-key="id"
        size="middle"
        @change="onTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'success'">
            <Tag :color="record.success ? 'green' : 'red'">
              {{ record.success ? '成功' : '失败' }}
            </Tag>
          </template>
          <template v-else-if="column.key === 'username'">
            <span class="cell-ellipsis" :title="record.username || ''">{{ record.username || '—' }}</span>
          </template>
          <template v-else-if="column.key === 'ip'">
            <span class="cell-ellipsis" :title="record.ip || ''">{{ record.ip || '—' }}</span>
          </template>
          <template v-else-if="column.key === 'userAgent'">
            <span class="cell-ellipsis" :title="record.userAgent || ''">{{ record.userAgent || '—' }}</span>
          </template>
          <template v-else-if="column.key === 'message'">
            <span class="cell-ellipsis" :title="record.message || ''">{{ record.message || '—' }}</span>
          </template>
        </template>
      </Table>
    </div>
  </div>
</template>

<style scoped>
.admin-page {
  flex: 1;
  min-height: 0;
  padding: 24px;
  overflow: auto;
  background: #f7f8fc;
}

.page-card {
  padding: 20px 24px 24px;
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 4px 16px rgba(28, 32, 51, 0.05);
}

.page-head {
  display: flex;
  gap: 16px;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 18px;
}

.page-title {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  color: #1c2033;
}

.page-desc {
  margin: 6px 0 0;
  font-size: 13px;
  color: #8a8fa8;
}

.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  margin-bottom: 16px;
}

.toolbar-number {
  width: 130px;
}

.toolbar-select {
  width: 130px;
}
.cell-ellipsis {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  vertical-align: bottom;
}
@media (max-width: 768px) {
  .admin-page {
    padding: 12px;
  }
  .page-card {
    padding: 14px 12px 16px;
    border-radius: 10px;
  }
  .page-head {
    flex-direction: column;
    align-items: stretch;
    gap: 10px;
  }
  .toolbar {
    gap: 8px;
  }
  .toolbar-number,
  .toolbar-select {
    width: 100% !important;
  }
  .toolbar :deep(.ant-picker) {
    width: 100% !important;
  }
  .toolbar :deep(.ant-btn) {
    flex: 1 1 auto;
  }
}
</style>
