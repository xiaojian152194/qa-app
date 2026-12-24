<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import {
  App as AApp,
  Button,
  Input,
  Modal,
  Popconfirm,
  Select,
  Table,
  Tag,
} from 'antdv-next'
import { HttpError } from '../api/http'
import { createUser, deleteUser, listUsers, resetPassword, updateUser } from '../api/users'
import type { UserItem } from '../api/users'

const { message } = AApp.useApp()

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

const loading = ref(false)
const users = ref<UserItem[]>([])
const keyword = ref('')
const pagination = reactive({
  current: 1,
  pageSize: 10,
  total: 0,
  showSizeChanger: true,
  showTotal: (total: number) => `共 ${total} 条`,
})

const columns = [
  { title: '账号', dataIndex: 'username', key: 'username', width: 220 },
  { title: '姓名', dataIndex: 'displayName', key: 'displayName', width: 140 },
  { title: '角色', key: 'role', width: 110 },
  { title: '状态', key: 'status', width: 90 },
  { title: '首次改密', key: 'mustChangePassword', width: 100 },
  { title: '创建时间', dataIndex: 'createdAt', key: 'createdAt', width: 170 },
  { title: '最后登录', key: 'lastLoginAt', width: 170 },
  { title: '操作', key: 'action', width: 230 },
]

const roleOptions = [
  { value: 'admin', label: '管理员' },
  { value: 'user', label: '普通用户' },
]

const statusOptions = [
  { value: 1, label: '启用' },
  { value: 0, label: '禁用' },
]

function roleText(role: string): string {
  return role === 'admin' ? '管理员' : '普通用户'
}

async function load(): Promise<void> {
  loading.value = true
  try {
    const data = await listUsers({
      page: pagination.current,
      size: pagination.pageSize,
      keyword: keyword.value.trim() || undefined,
    })
    users.value = data.list
    pagination.total = data.total
  } catch (e) {
    message.error(e instanceof HttpError ? e.userMessage : '用户列表加载失败')
  } finally {
    loading.value = false
  }
}

function search(): void {
  pagination.current = 1
  void load()
}

function resetSearch(): void {
  keyword.value = ''
  pagination.current = 1
  void load()
}

function onTableChange(pag: { current?: number; pageSize?: number }): void {
  pagination.current = pag.current ?? 1
  pagination.pageSize = pag.pageSize ?? 10
  void load()
}

/* ── 新建用户 ── */
const createOpen = ref(false)
const createSaving = ref(false)
const createError = ref('')
const createForm = reactive({
  username: '',
  displayName: '',
  password: '',
  role: 'user',
})

function openCreate(): void {
  createForm.username = ''
  createForm.displayName = ''
  createForm.password = ''
  createForm.role = 'user'
  createError.value = ''
  createOpen.value = true
}

function validateCreate(): string {
  const username = createForm.username.trim()
  const displayName = createForm.displayName.trim()
  if (!username) return '请输入账号（邮箱）'
  if (!EMAIL_RE.test(username)) return '账号格式不正确，应为邮箱地址'
  if (username.length > 64) return '账号长度不能超过 64 位'
  if (!displayName) return '请输入姓名'
  if (displayName.length > 64) return '姓名长度不能超过 64 位'
  if (createForm.password.length < 6) return '初始密码长度不能少于 6 位'
  if (createForm.password.length > 64) return '初始密码长度不能超过 64 位'
  return ''
}

async function submitCreate(): Promise<void> {
  if (createSaving.value) return
  const invalid = validateCreate()
  if (invalid) {
    createError.value = invalid
    return
  }
  createError.value = ''
  createSaving.value = true
  try {
    await createUser({
      username: createForm.username.trim(),
      displayName: createForm.displayName.trim(),
      password: createForm.password,
      role: createForm.role,
    })
    createOpen.value = false
    message.success('用户创建成功')
    pagination.current = 1
    await load()
  } catch (e) {
    createError.value = e instanceof HttpError ? e.userMessage : '创建失败，请稍后重试'
  } finally {
    createSaving.value = false
  }
}

/* ── 编辑用户 ── */
const editOpen = ref(false)
const editSaving = ref(false)
const editError = ref('')
const editing = ref<UserItem | null>(null)
const editForm = reactive({
  displayName: '',
  role: 'user',
  status: 1,
})

function openEdit(user: UserItem): void {
  editing.value = user
  editForm.displayName = user.displayName
  editForm.role = user.role
  editForm.status = user.status
  editError.value = ''
  editOpen.value = true
}

async function submitEdit(): Promise<void> {
  if (editSaving.value || !editing.value) return
  const displayName = editForm.displayName.trim()
  if (!displayName) {
    editError.value = '请输入姓名'
    return
  }
  if (displayName.length > 64) {
    editError.value = '姓名长度不能超过 64 位'
    return
  }
  editError.value = ''
  editSaving.value = true
  try {
    await updateUser(editing.value.id, {
      displayName,
      role: editForm.role,
      status: editForm.status,
    })
    editOpen.value = false
    message.success('用户信息已更新')
    await load()
  } catch (e) {
    editError.value = e instanceof HttpError ? e.userMessage : '保存失败，请稍后重试'
  } finally {
    editSaving.value = false
  }
}

/* ── 重置密码 ── */
const resetOpen = ref(false)
const resetSaving = ref(false)
const resetError = ref('')
const resetting = ref<UserItem | null>(null)
const resetForm = reactive({ newPassword: '' })

function openReset(user: UserItem): void {
  resetting.value = user
  resetForm.newPassword = ''
  resetError.value = ''
  resetOpen.value = true
}

async function submitReset(): Promise<void> {
  if (resetSaving.value || !resetting.value) return
  if (resetForm.newPassword.length < 6) {
    resetError.value = '新密码长度不能少于 6 位'
    return
  }
  if (resetForm.newPassword.length > 64) {
    resetError.value = '新密码长度不能超过 64 位'
    return
  }
  resetError.value = ''
  resetSaving.value = true
  try {
    await resetPassword(resetting.value.id, resetForm.newPassword)
    resetOpen.value = false
    message.success('密码已重置，该用户下次登录需修改密码')
  } catch (e) {
    resetError.value = e instanceof HttpError ? e.userMessage : '重置失败，请稍后重试'
  } finally {
    resetSaving.value = false
  }
}

/* ── 删除用户 ── */
async function onDelete(user: UserItem): Promise<void> {
  try {
    await deleteUser(user.id)
    message.success('用户已删除')
    // 当前页已空时回退一页，避免停在空白页
    if (users.value.length === 1 && pagination.current > 1) pagination.current -= 1
    await load()
  } catch (e) {
    message.error(e instanceof HttpError ? e.userMessage : '删除失败，请稍后重试')
  }
}

onMounted(load)
</script>

<template>
  <div class="admin-page">
    <div class="page-card">
      <div class="page-head">
        <div>
          <h2 class="page-title">用户管理</h2>
          <p class="page-desc">管理系统账号、角色与启用状态</p>
        </div>
        <Button type="primary" @click="openCreate">新建用户</Button>
      </div>

      <div class="toolbar">
        <Input
          v-model:value="keyword"
          class="toolbar-search"
          placeholder="搜索账号 / 姓名"
          allow-clear
          :maxlength="64"
          @press-enter="search"
        />
        <Button type="primary" @click="search">搜索</Button>
        <Button @click="resetSearch">重置</Button>
      </div>

      <Table
        :columns="columns"
        :data-source="users"
        :loading="loading"
        :pagination="pagination"
        :scroll="{ x: 'max-content' }"
        row-key="id"
        size="middle"
        @change="onTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'role'">
            <Tag :color="record.role === 'admin' ? 'blue' : 'default'">
              {{ roleText(record.role) }}
            </Tag>
          </template>
          <template v-else-if="column.key === 'status'">
            <Tag :color="record.status === 1 ? 'green' : 'red'">
              {{ record.status === 1 ? '启用' : '禁用' }}
            </Tag>
          </template>
          <template v-else-if="column.key === 'mustChangePassword'">
            <Tag :color="record.mustChangePassword ? 'orange' : 'default'">
              {{ record.mustChangePassword ? '是' : '否' }}
            </Tag>
          </template>
          <template v-else-if="column.key === 'lastLoginAt'">
            {{ record.lastLoginAt || '—' }}
          </template>
          <template v-else-if="column.key === 'action'">
            <div class="row-actions">
              <Button type="link" size="small" @click="openEdit(record)">编辑</Button>
              <Button type="link" size="small" @click="openReset(record)">重置密码</Button>
              <Popconfirm
                title="确定删除该用户？"
                description="删除后不可恢复。"
                ok-text="删除"
                cancel-text="取消"
                :ok-button-props="{ danger: true }"
                @confirm="onDelete(record)"
              >
                <Button type="link" size="small" danger>删除</Button>
              </Popconfirm>
            </div>
          </template>
        </template>
      </Table>
    </div>

    <Modal
      v-model:open="createOpen"
      title="新建用户"
      :confirm-loading="createSaving"
      :mask-closable="false"
      ok-text="创建"
      cancel-text="取消"
      @ok="submitCreate"
    >
      <div class="form-item">
        <label class="form-label">账号（邮箱）</label>
        <Input
          v-model:value="createForm.username"
          placeholder="name@example.com"
          :maxlength="64"
          autocomplete="off"
        />
      </div>
      <div class="form-item">
        <label class="form-label">姓名</label>
        <Input v-model:value="createForm.displayName" placeholder="请输入姓名" :maxlength="64" />
      </div>
      <div class="form-item">
        <label class="form-label">初始密码</label>
        <Input.Password
          v-model:value="createForm.password"
          placeholder="至少 6 位"
          :maxlength="64"
          autocomplete="new-password"
        />
        <p class="form-hint">用户首次登录后需修改初始密码</p>
      </div>
      <div class="form-item">
        <label class="form-label">角色</label>
        <Select v-model:value="createForm.role" :options="roleOptions" style="width: 100%" />
      </div>
      <p v-if="createError" class="form-error">{{ createError }}</p>
    </Modal>

    <Modal
      v-model:open="editOpen"
      title="编辑用户"
      :confirm-loading="editSaving"
      :mask-closable="false"
      ok-text="保存"
      cancel-text="取消"
      @ok="submitEdit"
    >
      <div class="form-item">
        <label class="form-label">账号</label>
        <div class="form-static">{{ editing?.username }}</div>
      </div>
      <div class="form-item">
        <label class="form-label">姓名</label>
        <Input v-model:value="editForm.displayName" placeholder="请输入姓名" :maxlength="64" />
      </div>
      <div class="form-item">
        <label class="form-label">角色</label>
        <Select v-model:value="editForm.role" :options="roleOptions" style="width: 100%" />
      </div>
      <div class="form-item">
        <label class="form-label">状态</label>
        <Select v-model:value="editForm.status" :options="statusOptions" style="width: 100%" />
      </div>
      <p v-if="editError" class="form-error">{{ editError }}</p>
    </Modal>

    <Modal
      v-model:open="resetOpen"
      title="重置密码"
      :confirm-loading="resetSaving"
      :mask-closable="false"
      ok-text="重置"
      cancel-text="取消"
      @ok="submitReset"
    >
      <p class="dialog-tip">
        将为账号 <strong>{{ resetting?.username }}</strong> 设置新密码，重置后该用户下次登录需修改密码。
      </p>
      <div class="form-item">
        <label class="form-label">新密码</label>
        <Input.Password
          v-model:value="resetForm.newPassword"
          placeholder="至少 6 位"
          :maxlength="64"
          autocomplete="new-password"
        />
      </div>
      <p v-if="resetError" class="form-error">{{ resetError }}</p>
    </Modal>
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
  width: 280px;
}

.row-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
  align-items: center;
}

.form-item {
  margin-bottom: 16px;
}

.form-label {
  display: block;
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 500;
  color: #4a4f68;
}

.form-static {
  font-size: 14px;
  line-height: 32px;
  color: #1c2033;
  word-break: break-all;
}

.form-hint {
  margin: 6px 0 0;
  font-size: 12px;
  color: #9a9fb5;
}

.form-error {
  min-height: 20px;
  margin: 4px 0 0;
  font-size: 13px;
  line-height: 20px;
  color: #d4380d;
}

.dialog-tip {
  margin: 0 0 16px;
  font-size: 13px;
  line-height: 1.7;
  color: #7c819b;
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
  .toolbar-search {
    width: 100% !important;
  }
  .toolbar :deep(.ant-btn) {
    flex: 1 1 auto;
  }
  .row-actions {
    flex-wrap: nowrap;
  }
}
</style>
