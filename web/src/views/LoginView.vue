<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Button, Input } from 'antdv-next'
import { HttpError } from '../api/http'
import { useAuthStore } from '../stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const username = ref('')
const password = ref('')
const error = ref('')
const submitting = ref(false)
const composing = ref(false)

/** 登录成功后只接受站内地址，避免 redirect 参数被用作开放重定向 */
function safeRedirect(target: string): string {
  if (!target.startsWith('/') || target.startsWith('//')) return '/chat'
  try {
    const base = typeof window === 'undefined' ? 'http://localhost' : window.location.origin
    // 精确比较 pathname，避免 /login-records 这类前缀相同的路由被误判
    if (new URL(target, base).pathname === '/login') return '/chat'
    return target
  } catch {
    return '/chat'
  }
}

function currentRedirect(): string {
  const raw = route.query.redirect
  return typeof raw === 'string' ? raw : ''
}

async function submit(): Promise<void> {
  if (submitting.value) return
  const name = username.value.trim()
  const pwd = password.value
  if (!name) {
    error.value = '请输入登录名'
    return
  }
  if (!pwd) {
    error.value = '请输入密码'
    return
  }

  error.value = ''
  submitting.value = true
  try {
    await auth.login(name, pwd)
    if (auth.mustChangePassword) await router.replace('/force-password')
    else await router.replace(safeRedirect(currentRedirect()))
  } catch (e) {
    error.value = e instanceof HttpError ? e.userMessage : '登录失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}

function onEnter(event: KeyboardEvent): void {
  if (event.key !== 'Enter') return
  // 输入法候选词确认时的 Enter 不应触发登录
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
</script>

<template>
  <div class="login-page">
    <section class="login-visual">
      <!-- 模糊铺底：用同一视频放大模糊填充黑边，避免上下留白 -->
      <video
        class="login-video-bg"
        src="/login.mp4"
        autoplay
        muted
        loop
        playsinline
        preload="metadata"
        aria-hidden="true"
      ></video>
      <video
        class="login-video"
        src="/login.mp4"
        autoplay
        muted
        loop
        playsinline
        preload="auto"
        aria-hidden="true"
      ></video>
      <div class="visual-mask"></div>
      <div class="visual-caption">
        <span class="visual-kicker">HEP · KNOWLEDGE PLATFORM</span>
        <p class="visual-slogan">让每一次提问，都有据可依</p>
      </div>
    </section>

    <section class="login-panel">
      <div class="login-form">
        <h1 class="login-title">欢迎登录</h1>
        <p class="login-subtitle">高教社智能问答平台</p>

        <label class="field">
          <span class="field-label">登录名</span>
          <Input
            v-model:value="username"
            size="large"
            placeholder="请输入登录名"
            :maxlength="64"
            autocomplete="username"
            @keydown="onEnter"
            @compositionstart="onCompositionStart"
            @compositionend="onCompositionEnd"
          />
        </label>

        <label class="field">
          <span class="field-label">密码</span>
          <Input.Password
            v-model:value="password"
            size="large"
            placeholder="请输入密码"
            :maxlength="128"
            autocomplete="current-password"
            @keydown="onEnter"
            @compositionstart="onCompositionStart"
            @compositionend="onCompositionEnd"
          />
        </label>

        <p class="login-error" role="alert">{{ error }}</p>

        <Button
          class="login-submit"
          type="primary"
          size="large"
          block
          :loading="submitting"
          @click="submit"
        >
          登 录
        </Button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.login-page {
  display: flex;
  width: 100%;
  max-width: 100vw;
  height: 100vh;
  min-height: 100vh;
  overflow: hidden;
  background: #fff;
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Hiragino Sans GB',
    'Microsoft YaHei', sans-serif;
}

/* 左侧：约 62% 视频视觉区（视频完整居中显示） */
.login-visual {
  position: relative;
  flex: 1 1 62%;
  min-width: 0;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  background: radial-gradient(circle at 50% 40%, #1a1f42 0%, #0b1020 62%);
}

.login-video-bg {
  position: absolute;
  inset: 0;
  z-index: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  filter: blur(46px) saturate(1.15) brightness(0.5);
  transform: scale(1.12);
  pointer-events: none;
}

.login-video {
  position: relative;
  z-index: 1;
  display: block;
  width: 100%;
  height: 100%;
  object-fit: contain;
  object-position: center center;
}

.visual-mask {
  position: absolute;
  inset: 0;
  z-index: 2;
  background: linear-gradient(
      110deg,
      rgba(9, 12, 32, 0.78) 0%,
      rgba(20, 18, 58, 0.45) 45%,
      rgba(9, 12, 32, 0.82) 100%
    ),
    radial-gradient(circle at 24% 20%, rgba(91, 91, 214, 0.35), transparent 56%);
  pointer-events: none;
}

.visual-caption {
  position: absolute;
  left: 56px;
  bottom: 56px;
  z-index: 3;
  max-width: 520px;
  color: #fff;
}

.visual-kicker {
  display: inline-block;
  font-size: 12px;
  letter-spacing: 3px;
  opacity: 0.72;
  margin-bottom: 12px;
}

.visual-slogan {
  margin: 0;
  font-size: clamp(22px, 2.4vw, 34px);
  font-weight: 600;
  letter-spacing: 1px;
  line-height: 1.4;
  text-shadow: 0 2px 18px rgba(0, 0, 0, 0.35);
}

/* 右侧：白底表单区 */
.login-panel {
  display: flex;
  flex: 0 0 38%;
  align-items: center;
  justify-content: center;
  min-width: 420px;
  padding: 48px 40px;
  background: #fff;
}

.login-form {
  width: 100%;
  max-width: 420px;
}

.login-title {
  margin: 0 0 10px;
  font-size: 34px;
  font-weight: 700;
  letter-spacing: 1px;
  color: #1c2033;
  line-height: 1.3;
}

.login-subtitle {
  margin: 0 0 36px;
  font-size: 15px;
  line-height: 1.6;
  color: #7c819b;
}

.field {
  display: block;
  margin-bottom: 20px;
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

.login-error {
  min-height: 20px;
  margin: 0 0 12px;
  font-size: 13px;
  line-height: 20px;
  color: #d4380d;
}

.login-submit {
  height: 46px;
  border-radius: 10px;
  font-size: 16px;
  font-weight: 600;
  letter-spacing: 2px;
  box-shadow: 0 10px 24px rgba(91, 91, 214, 0.28);
}

.login-submit:hover {
  box-shadow: 0 12px 28px rgba(91, 91, 214, 0.36);
}

/* 窄屏：上下堆叠，视频区 40vh */
@media (max-width: 900px) {
  .login-page {
    flex-direction: column;
    height: auto;
    overflow: visible;
  }

  .login-visual {
    flex: 0 0 40vh;
    width: 100%;
    height: 40vh;
  }

  .visual-caption {
    left: 24px;
    right: 24px;
    bottom: 24px;
  }

  .visual-kicker {
    margin-bottom: 6px;
    font-size: 11px;
    letter-spacing: 2px;
  }

  .login-panel {
    flex: 1 0 auto;
    width: 100%;
    min-width: 0;
    box-sizing: border-box;
    padding: 36px 24px 48px;
  }

  .login-title {
    font-size: 28px;
  }

  .login-subtitle {
    margin-bottom: 28px;
  }
}
</style>
