<script setup lang="ts">
import { computed, ref } from 'vue'
import { Progress, Tag, Tooltip } from 'antdv-next'
import { DownOutlined, FileTextOutlined, UpOutlined } from '@antdv-next/icons'
import type { ChunkPosition, DocCitation } from '../api/types'

const props = defineProps<{ citation: DocCitation; index: number }>()
const expanded = ref(false)

const meta = computed(() => props.citation.metadata ?? {})
const title = computed(() => meta.value.file_title || meta.value.title || '未命名文档')
const score = computed(() => Math.round(Number(meta.value.score ?? 0)))
const scoreColor = computed(() => (score.value >= 80 ? '#52c41a' : score.value >= 60 ? '#faad14' : '#bfbfbf'))
const preview = computed(() => {
  const t = props.citation.page_content ?? ''
  return t.length > 120 ? `${t.slice(0, 120)}…` : t
})
const positions = computed<ChunkPosition[]>(() => {
  const cp = meta.value.chunk_position
  if (!cp) return []
  return Array.isArray(cp) ? cp : [cp]
})
const scoreTip = computed(
  () =>
    `向量 ${fmt(meta.value.vec_score)} · 归一化 ${fmt(meta.value.normalized_score)} · 精排 ${fmt(meta.value.rerank_score)}`,
)
function fmt(v: unknown): string {
  return typeof v === 'number' ? v.toFixed(3) : '—'
}
</script>

<template>
  <div class="citation-card">
    <div class="head" @click="expanded = !expanded">
      <FileTextOutlined />
      <span class="title">[{{ index + 1 }}] {{ title }}</span>
      <Tag v-if="meta.pageIndex" color="blue">第 {{ meta.pageIndex }} 页</Tag>
      <Tooltip :title="scoreTip">
        <Progress
          :percent="score"
          :show-info="false"
          :stroke-color="scoreColor"
          size="small"
          style="width: 90px"
        />
      </Tooltip>
      <span class="score">{{ score }}</span>
      <component :is="expanded ? UpOutlined : DownOutlined" class="expand-icon" />
    </div>
    <div v-if="!expanded" class="preview">{{ preview }}</div>
    <template v-else>
      <div class="full">{{ citation.page_content }}</div>
      <div v-if="positions.length" class="positions">
        <div class="pos-title">定位信息</div>
        <div v-for="(p, i) in positions" :key="i" class="pos-item">
          第 {{ p.page }} 页 · {{ p.textType === 'line' ? '行' : '段落' }} ·
          [x {{ p.textBbox?.[0]?.toFixed(2) }}, y {{ p.textBbox?.[1]?.toFixed(2) }},
          w {{ p.textBbox?.[2]?.toFixed(2) }}, h {{ p.textBbox?.[3]?.toFixed(2) }}]
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.citation-card {
  border: 1px solid #eef1f6;
  border-radius: 8px;
  padding: 8px 12px;
  background: #fcfcfd;
  font-size: 13px;
}
.head {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
}
.title {
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.score {
  color: #666;
  min-width: 24px;
  text-align: right;
}
.expand-icon {
  color: #999;
}
.preview,
.full {
  color: #666;
  margin-top: 6px;
  white-space: pre-wrap;
  word-break: break-word;
}
.positions {
  margin-top: 8px;
  border-top: 1px dashed #eee;
  padding-top: 6px;
  color: #999;
  font-size: 12px;
}
</style>
