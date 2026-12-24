<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  App as AApp,
  Button,
  DatePicker,
  Drawer,
  Input,
  Modal,
  Popconfirm,
  Table,
  Tag,
} from 'antdv-next'
import {
  citationContent as citationContentOf,
  citationPage as citationPageOf,
  citationScore as citationScoreOf,
  citationTitle as citationTitleOf,
  normalizeCitations,
} from '../api/citations'
import { HttpError } from '../api/http'
import { getQaRecord, deleteQaRecord, batchDeleteQaRecords, deleteAllQaRecords, listQaRecords } from '../api/records'
import type { QaRecordItem } from '../api/records'
import type { DocCitation, DocCitationBundle } from '../api/types'
import { useIsMobile } from '../utils/viewport'

const { message } = AApp.useApp()
const isMobile = useIsMobile()

const loading = ref(false)
const records = ref<QaRecordItem[]>([])
const keyword = ref('')
const user = ref('')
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

const columns = [
  { title: '时间', dataIndex: 'createdAt', key: 'createdAt', width: 170 },
  { title: '用户', key: 'username', width: 170, ellipsis: true },
  { title: '问题', dataIndex: 'question', key: 'question', width: 360, ellipsis: true },
  { title: '状态', key: 'status', width: 100 },
  { title: '模型', key: 'model', width: 160, ellipsis: true },
  { title: '耗时(ms)', key: 'costMs', width: 110 },
  { title: '总 Token', key: 'totalTokens', width: 110 },
  { title: '操作', key: 'action', width: 150 },
]

function statusText(status: string): string {
  if (status === 'success') return '成功'
  if (status === 'error') return '失败'
  if (status === 'stopped') return '已停止'
  return status || '未知'
}

function statusColor(status: string): string {
  if (status === 'success') return 'green'
  if (status === 'error') return 'red'
  if (status === 'stopped') return 'orange'
  return 'default'
}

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
    const data = await listQaRecords({
      page: pagination.current,
      size: pagination.pageSize,
      user: user.value.trim() || undefined,
      keyword: keyword.value.trim() || undefined,
      from: from.value || undefined,
      to: to.value || undefined,
    })
    records.value = data.list
    pagination.total = data.total
  } catch (e) {
    message.error(e instanceof HttpError ? e.userMessage : '问答记录加载失败')
  } finally {
    loading.value = false
  }
}

function search(): void {
  pagination.current = 1
  void load()
}

function resetFilters(): void {
  keyword.value = ''
  user.value = ''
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

/* ── 详情抽屉 ── */
const detailOpen = ref(false)
const detailLoading = ref(false)
const detail = ref<QaRecordItem | null>(null)

interface CitationView {
  list: DocCitation[]
  raw: string
}

const citationView = computed<CitationView>(() => {
  const raw = (detail.value?.citationsJson ?? '').trim()
  if (!raw) return { list: [], raw: '' }
  try {
    const parsed: unknown = JSON.parse(raw)
    if (Array.isArray(parsed)) {
      const list = normalizeCitations(parsed as Array<DocCitation | DocCitationBundle>)
      // 解析成功但无有效文档时，退回原文展示，便于排查
      return { list, raw: list.length ? '' : raw }
    }
  } catch {
    // 解析失败时按原文展示
  }
  return { list: [], raw }
})

function citationTitle(citation: DocCitation): string {
  return citationTitleOf(citation) || '未知文档'
}

function citationPage(citation: DocCitation): number | undefined {
  return citationPageOf(citation)
}

function citationScore(citation: DocCitation): string {
  return String(citationScoreOf(citation))
}

function citationContent(citation: DocCitation): string {
  return citationContentOf(citation) || '（无引用内容）'
}

async function openDetail(record: QaRecordItem): Promise<void> {
  detailOpen.value = true
  detail.value = null
  detailLoading.value = true
  try {
    detail.value = await getQaRecord(record.id)
  } catch (e) {
    message.error(e instanceof HttpError ? e.userMessage : '问答详情加载失败')
    detailOpen.value = false
  } finally {
    detailLoading.value = false
  }
}

async function removeRecord(record: QaRecordItem): Promise<void> {
  try {
    await deleteQaRecord(record.id)
    message.success('已删除')
    // 删除当前页最后一条时回退一页，避免出现空页
    if (records.value.length === 1 && pagination.current > 1) pagination.current -= 1
    await load()
  } catch (e) {
    message.error(e instanceof HttpError ? e.userMessage : '删除失败')
  }
}

const selectedRowKeys = ref<number[]>([])

function onSelectChange(keys: (string | number)[]): void {
  selectedRowKeys.value = keys.map(Number)
}

function confirmBatchDelete(): void {
  const count = selectedRowKeys.value.length
  if (!count) return
  Modal.confirm({
    title: `删除选中的 ${count} 条记录？`,
    content: '删除后不可恢复。',
    okText: '删除',
    okButtonProps: { danger: true },
    cancelText: '取消',
    onOk: async () => {
      try {
        const deleted = await batchDeleteQaRecords(selectedRowKeys.value)
        message.success(`已删除 ${deleted} 条`)
        selectedRowKeys.value = []
        // 当前页可能被删空，回退一页
        if (deleted >= records.value.length && pagination.current > 1) pagination.current -= 1
        await load()
      } catch (e) {
        message.error(e instanceof HttpError ? e.userMessage : '批量删除失败')
      }
    },
  })
}

function confirmDeleteAll(): void {
  Modal.confirm({
    title: '删除全部问答记录？',
    content: '将清空所有用户的问答记录，操作不可恢复，请确认。',
    okText: '全部删除',
    okButtonProps: { danger: true },
    cancelText: '取消',
    onOk: async () => {
      try {
        const deleted = await deleteAllQaRecords()
        message.success(`已删除全部 ${deleted} 条记录`)
        selectedRowKeys.value = []
        pagination.current = 1
        await load()
      } catch (e) {
        message.error(e instanceof HttpError ? e.userMessage : '删除失败')
      }
    },
  })
}

onMounted(load)
</script>

<template>
  <div class="admin-page">
    <div class="page-card">
      <div class="page-head">
        <div>
          <h2 class="page-title">问答记录</h2>
          <p class="page-desc">查看用户提问、回答与引用来源</p>
        </div>
      </div>

      <div class="toolbar">
        <Input
          v-model:value="keyword"
          class="toolbar-search"
          placeholder="搜索问题 / 答案"
          allow-clear
          :maxlength="100"
          @press-enter="search"
        />
        <Input
          v-model:value="user"
          class="toolbar-number"
          placeholder="用户账号 / 姓名"
          allow-clear
          :maxlength="64"
          style="width: 200px"
          @press-enter="search"
        />
        <DatePicker.RangePicker
          v-model:value="rangeDates"
          format="YYYY-MM-DD"
          style="width: 260px"
          @change="onRangeChange"
        />
        <Button type="primary" @click="search">搜索</Button>
        <Button @click="resetFilters">重置</Button>
        <span class="toolbar-spacer"></span>
        <Button danger :disabled="selectedRowKeys.length === 0" @click="confirmBatchDelete">
          批量删除{{ selectedRowKeys.length ? `（${selectedRowKeys.length}）` : '' }}
        </Button>
        <Button danger type="primary" ghost :disabled="pagination.total === 0" @click="confirmDeleteAll">
          全部删除
        </Button>
      </div>

      <Table
        :columns="columns"
        :data-source="records"
        :loading="loading"
        :pagination="pagination"
        :scroll="{ x: 1330 }"
        :row-selection="{ selectedRowKeys, onChange: onSelectChange }"
        table-layout="fixed"
        row-key="id"
        size="middle"
        @change="onTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'username'">
            <span class="cell-ellipsis" :title="record.username || ''">{{ record.username || '—' }}</span>
          </template>
          <template v-else-if="column.key === 'status'">
            <Tag :color="statusColor(record.status)">{{ statusText(record.status) }}</Tag>
          </template>
          <template v-else-if="column.key === 'model'">
            <span class="cell-ellipsis" :title="record.model || ''">{{ record.model || '—' }}</span>
          </template>
          <template v-else-if="column.key === 'costMs'">
            {{ record.costMs ?? '—' }}
          </template>
          <template v-else-if="column.key === 'totalTokens'">
            {{ record.totalTokens ?? '—' }}
          </template>
          <template v-else-if="column.key === 'action'">
            <Button type="link" size="small" @click="openDetail(record)">查看</Button>
            <Popconfirm
              title="删除该条问答记录？"
              description="删除后不可恢复"
              ok-text="删除"
              cancel-text="取消"
              :ok-button-props="{ danger: true }"
              @confirm="removeRecord(record)"
            >
              <Button type="link" size="small" danger>删除</Button>
            </Popconfirm>
          </template>
        </template>
      </Table>
    </div>

    <Drawer v-model:open="detailOpen" title="问答详情" :width="isMobile ? '100%' : 720" placement="right">
      <div v-if="detailLoading" class="detail-loading">加载中…</div>
      <div v-else-if="detail" class="detail-body">
        <div class="detail-meta">
          <span>用户：{{ detail.username || '—' }}</span>
          <span>时间：{{ detail.createdAt }}</span>
          <span>
            状态：
            <Tag :color="statusColor(detail.status)">{{ statusText(detail.status) }}</Tag>
          </span>
          <span>模型：{{ detail.model || '—' }}</span>
          <span>耗时：{{ detail.costMs ?? '—' }} ms</span>
          <span>总 Token：{{ detail.totalTokens ?? '—' }}</span>
        </div>

        <section class="detail-section">
          <h4 class="detail-title">问题</h4>
          <div class="detail-question">{{ detail.question || '—' }}</div>
        </section>

        <section class="detail-section">
          <h4 class="detail-title">答案</h4>
          <div class="detail-answer">{{ detail.answer || '（无答案）' }}</div>
        </section>

        <section v-if="detail.errorMsg" class="detail-section">
          <h4 class="detail-title">错误信息</h4>
          <div class="detail-error">{{ detail.errorMsg }}</div>
        </section>

        <section class="detail-section">
          <h4 class="detail-title">引用（{{ citationView.list.length }}）</h4>
          <div v-if="citationView.list.length" class="citation-list">
            <div
              v-for="(citation, index) in citationView.list"
              :key="index"
              class="citation-item"
            >
              <div class="citation-head">
                <span class="citation-title">[{{ index + 1 }}] {{ citationTitle(citation) }}</span>
                <Tag v-if="citationPage(citation)" color="blue">
                  第 {{ citationPage(citation) }} 页
                </Tag>
                <span class="citation-score">score {{ citationScore(citation) }}</span>
              </div>
              <div class="citation-content">
                {{ citationContent(citation) }}
              </div>
            </div>
          </div>
          <pre v-else-if="citationView.raw" class="citation-raw">{{ citationView.raw }}</pre>
          <p v-else class="detail-empty">无引用</p>
        </section>
      </div>
    </Drawer>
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

.toolbar-search {
  width: 260px;
}

.toolbar-number {
  width: 130px;
}

.toolbar-spacer {
  flex: 1 1 auto;
}

.detail-loading {
  padding: 40px 0;
  font-size: 14px;
  color: #8a8fa8;
  text-align: center;
}

.detail-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 20px;
  padding-bottom: 16px;
  margin-bottom: 8px;
  font-size: 13px;
  color: #4a4f68;
  border-bottom: 1px solid #f0f1f5;
}

.detail-section {
  margin-top: 20px;
}

.detail-title {
  margin: 0 0 10px;
  font-size: 14px;
  font-weight: 600;
  color: #1c2033;
}

.detail-question {
  font-size: 14px;
  line-height: 1.7;
  color: #1c2033;
  word-break: break-word;
}

.detail-answer {
  padding: 14px 16px;
  font-size: 14px;
  line-height: 1.8;
  color: #33384d;
  word-break: break-word;
  white-space: pre-wrap;
  background: #fafbfe;
  border: 1px solid #f0f1f5;
  border-radius: 8px;
}

.detail-error {
  font-size: 13px;
  line-height: 1.7;
  color: #d4380d;
  word-break: break-word;
}

.detail-empty {
  margin: 0;
  font-size: 13px;
  color: #9a9fb5;
}

.citation-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.citation-item {
  padding: 10px 12px;
  background: #fcfcfd;
  border: 1px solid #eef1f6;
  border-radius: 8px;
}

.citation-head {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  font-size: 13px;
}

.citation-title {
  font-weight: 600;
  color: #1c2033;
  word-break: break-word;
}

.citation-score {
  margin-left: auto;
  font-size: 12px;
  color: #9a9fb5;
}

.citation-content {
  margin-top: 6px;
  font-size: 13px;
  line-height: 1.7;
  color: #666b80;
  white-space: pre-wrap;
  word-break: break-word;
}

.citation-raw {
  max-height: 360px;
  padding: 12px;
  overflow: auto;
  font-family: Consolas, 'Courier New', monospace;
  font-size: 12px;
  line-height: 1.6;
  color: #4a4f68;
  white-space: pre-wrap;
  word-break: break-all;
  background: #fafbfe;
  border: 1px solid #f0f1f5;
  border-radius: 8px;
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
  .toolbar-search,
  .toolbar-number {
    width: 100% !important;
  }
  .toolbar :deep(.ant-picker),
  .toolbar :deep(.ant-select) {
    width: 100% !important;
  }
  .toolbar :deep(.ant-btn) {
    flex: 1 1 auto;
  }
  .toolbar-spacer {
    display: none;
  }
  .detail-meta {
    flex-direction: column;
    gap: 6px;
  }
  .citation-head {
    align-items: flex-start;
  }
}
</style>
