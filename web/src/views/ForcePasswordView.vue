<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { App as AApp, Button, Input } from 'antdv-next'
import { LockOutlined } from '@antdv-next/icons'
import { HttpError } from '../api/http'
import { useAuthStore } from '../stores/auth'

const { message } = AApp.useApp()
const router = useRouter()
const auth = useAuthStore()
const isForced = computed(() => auth.mustChangePassword)

const oldPassword = ref('')
const newPassword = ref('')
const confirmPassword = ref('')
const error = ref('')
const submitting = ref(false)
const composing = ref(false)

function validate(): string {
  if (!oldPassword.value) return '请输入当前密码'
  if (newPassword.value.length < 6) return '新密码长度不能少于 6 位'
  if (newPassword.value === oldPassword.value) return '新密码不能与当前密码相同'
  if (confirmPassword.value !== newPassword.value) return '两次输入的新密码不一致'
  return ''
}

async function submit(): Promise<void> {
  if (submitting.value) return
  const invalid = validate()
  if (invalid) {
    error.value = invalid
    return
  }

  error.value = ''
  submitting.value = true
  try {
    await auth.changePassword(oldPassword.value, newPassword.value)
    message.success('密码修改成功')
    await router.replace('/chat')
  } catch (e) {
    // 后端错误（原密码错误 / 长度不足等）原样展示
    error.value = e instanceof HttpError ? e.userMessage : '修改失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}

function onEnter(event: KeyboardEvent): void {
  if (event.key !== 'Enter') return
  if (event.isComposing || composing.value) return
  event.preventDefault()
  void submit()
}

function onCompositionStart(): void {
  composing.value = true
}

function onCompositionEnd(): void {
  composing.value = false
}

function goChat(): void {
  void router.replace('/chat')
}
</script>

<template>
  <div class="force-page">
    <div class="force-card">
      <div class="force-icon">
        <LockOutlined />
      </div>
      <h2 class="force-title">{{ isForced ? '首次登录需修改密码' : '修改密码' }}</h2>
      <p class="force-tip">
        <span class="force-tip-line">
          {{
            isForced
              ? '为了账号安全，请先修改初始密码后再继续使用平台。'
              : '定期修改密码有助于保障账号安全，请输入当前密码并设置新密码。'
          }}
        </span>
        <span v-if="auth.user?.displayName" class="force-tip-line force-account">
          当前账号：{{ auth.user.displayName }}
        </span>
      </p>

      <label class="field">
        <span class="field-label">当前密码</span>
        <Input.Password
          v-model:value="oldPassword"
          size="large"
          placeholder="请输入当前密码"
          :maxlength="128"
          autocomplete="current-password"
          @keydown="onEnter"
          @compositionstart="onCompositionStart"
          @compositionend="onCompositionEnd"
        />
      </label>

      <label class="field">
        <span class="field-label">新密码</span>
        <Input.Password
          v-model:value="newPassword"
          size="large"
          placeholder="至少 6 位"
          :maxlength="128"
          autocomplete="new-password"
          @keydown="onEnter"
          @compositionstart="onCompositionStart"
          @compositionend="onCompositionEnd"
        />
      </label>

      <label class="field">
        <span class="field-label">确认新密码</span>
        <Input.Password
          v-model:value="confirmPassword"
          size="large"
          placeholder="请再次输入新密码"
          :maxlength="128"
          autocomplete="new-password"
          @keydown="onEnter"
          @compositionstart="onCompositionStart"
          @compositionend="onCompositionEnd"
        />
      </label>

      <p class="force-error" role="alert">{{ error }}</p>

      <Button
        class="force-submit"
        type="primary"
        size="large"
        block
        :loading="submitting"
        @click="submit"
      >
        确认修改
      </Button>

      <Button v-if="!auth.mustChangePassword" class="force-back" type="link" block @click="goChat">
        返回智能问答
      </Button>
    </div>
  </div>
</template>

<style scoped>
.force-page {
  display: flex;
  flex: 1;
  align-items: center;
  justify-content: center;
  min-height: 0;
  padding: 40px 16px;
  overflow: auto;
  background: linear-gradient(160deg, #eef0ff 0%, #f7f8fc 55%, #fff 100%);
}

.force-card {
  width: 460px;
  max-width: 100%;
  padding: 36px 36px 24px;
  background: #fff;
  border-radius: 18px;
  box-shadow: 0 18px 48px rgba(28, 32, 51, 0.12);
}

.force-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 52px;
  height: 52px;
  margin-bottom: 20px;
  font-size: 24px;
  color: #5b5bd6;
  background: rgba(91, 91, 214, 0.12);
  border-radius: 14px;
}

.force-title {
  margin: 0 0 8px;
  font-size: 22px;
  font-weight: 700;
  color: #1c2033;
}

.force-tip {
  margin: 0 0 24px;
  font-size: 14px;
  line-height: 1.7;
  color: #7c819b;
}

.force-tip-line {
  display: block;
}

.force-account {
  margin-top: 4px;
  color: #9a9fb5;
}

.field {
  display: block;
  margin-bottom: 18px;
}

.field-label {
  display: block;
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 500;
  color: #4a4f68;
}

.field :deep(.ant-input),
.field :deep(.ant-input-affix-wrapper) {
  border-radius: 10px;
}

.field :deep(.ant-input-affix-wrapper .ant-input) {
  border-radius: 0;
}

.force-error {
  min-height: 20px;
  margin: 0 0 12px;
  font-size: 13px;
  line-height: 20px;
  color: #d4380d;
}

.force-submit {
  height: 44px;
  border-radius: 10px;
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 1px;
}

.force-back {
  margin-top: 8px;
}
@media (max-width: 480px) {
  .force-page {
    align-items: flex-start;
    padding: 20px 12px;
  }
  .force-card {
    padding: 24px 18px 18px;
    border-radius: 14px;
  }
  .force-title {
    font-size: 20px;
  }
}
</style>
