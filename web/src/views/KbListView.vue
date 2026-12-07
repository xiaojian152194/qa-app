<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { App as AApp, Table, Tag } from 'antdv-next'
import { fetchKbList } from '../api/kb'
import { ApiError } from '../api/errors'
import { kbTypeText } from '../config'
import type { KbItem } from '../api/types'

const { message } = AApp.useApp()

const loading = ref(false)
const list = ref<KbItem[]>([])
const pagination = reactive({ current: 1, pageSize: 10, total: 0 })

const columns = [
  { title: '名称', dataIndex: 'name', key: 'name' },
  { title: '编码', dataIndex: 'code', key: 'code', width: 140 },
  { title: '类型', dataIndex: 'kbType', key: 'kbType', width: 120 },
  { title: '描述', dataIndex: 'description', key: 'description', ellipsis: true },
  { title: '所属项目', dataIndex: 'projectCode', key: 'projectCode', width: 140 },
  { title: '状态', dataIndex: 'disableFlag', key: 'disableFlag', width: 90 },
  { title: '更新时间', dataIndex: 'updateTime', key: 'updateTime', width: 170 },
]

async function load() {
  loading.value = true
  try {
    const data = await fetchKbList(pagination.current, pagination.pageSize)
    list.value = data.list
    pagination.total = data.total
  } catch (e) {
    message.error(e instanceof ApiError ? e.userMessage : '知识库列表加载失败')
  } finally {
    loading.value = false
  }
}

function onTableChange(pag: { current?: number; pageSize?: number }) {
  pagination.current = pag.current ?? 1
  pagination.pageSize = pag.pageSize ?? 10
  load()
}

onMounted(load)
</script>

<template>
  <div style="padding: 24px; overflow: auto; flex: 1">
    <Table
      :columns="columns"
      :data-source="list"
      :loading="loading"
      :pagination="pagination"
      row-key="id"
      @change="onTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'kbType'">{{ kbTypeText(record.kbType) }}</template>
        <template v-else-if="column.key === 'disableFlag'">
          <Tag :color="record.disableFlag === 0 ? 'green' : 'red'">
            {{ record.disableFlag === 0 ? '启用' : '禁用' }}
          </Tag>
        </template>
        <template v-else-if="column.key === 'description'">
          {{ record.description || '—' }}
        </template>
        <template v-else-if="column.key === 'projectCode'">
          {{ record.projectCode || '—' }}
        </template>
      </template>
    </Table>
  </div>
</template>
