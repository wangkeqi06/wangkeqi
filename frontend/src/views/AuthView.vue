<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { errorMessage, http } from '../api/http'
import { useAuthStore } from '../stores/auth'

const props = defineProps<{ mode: 'login' | 'register' | 'forgot' }>()
const auth = useAuthStore()
const router = useRouter()
const route = useRoute()
const mail = ref('')
const pwd = ref('')
const pwd2 = ref('')
const name = ref('')
const code = ref('')
const captchaCode = ref('')
const captchaVersion = ref(Date.now())
const captchaFailed = ref(false)
const captchaLoaded = ref(false)
const newPassword = ref('')
const mockCode = ref('')
const error = ref('')
const notice = ref('')
const submitting = ref(false)
const cooldown = ref(0)
let timer: number | undefined

const title = computed(() => props.mode === 'login' ? '欢迎回来' : props.mode === 'register' ? '创建麒麟账户' : '找回密码')
const action = computed(() => props.mode === 'login' ? '登录' : props.mode === 'register' ? '注册' : '重置密码')
const captchaSrc = computed(() => `/api/user/v1/captcha?v=${captchaVersion.value}`)

function refreshCaptcha() {
  captchaCode.value = ''
  captchaFailed.value = false
  captchaLoaded.value = false
  captchaVersion.value = Date.now()
}

function captchaLoadedSuccessfully() {
  captchaLoaded.value = true
  captchaFailed.value = false
}

function captchaLoadFailed() {
  captchaLoaded.value = false
  if (!captchaFailed.value) {
    captchaFailed.value = true
    error.value = '图形验证码加载失败，请点击图片重试'
  }
}

async function requestCode() {
  error.value = ''
  try {
    if (!/^\d{4}$/.test(captchaCode.value)) throw new Error('请输入 4 位图形验证码')
    const scene = props.mode === 'register' ? 'REGISTER' : 'RESET_PASSWORD'
    const data = await http.post('/user/v1/email-code', {
      mail: mail.value,
      scene,
      captchaCode: captchaCode.value
    }) as unknown as any
    mockCode.value = data?.mockCode || ''
    notice.value = data?.notice || '验证码已发送，请检查 QQ 邮箱'
    cooldown.value = data?.cooldown || 60
    refreshCaptcha()
    window.clearInterval(timer)
    timer = window.setInterval(() => {
      cooldown.value--
      if (cooldown.value <= 0) window.clearInterval(timer)
    }, 1000)
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function submit() {
  error.value = ''
  submitting.value = true
  try {
    if (props.mode === 'login') {
      await auth.login(mail.value, pwd.value)
      router.push(String(route.query.redirect || '/'))
    } else if (props.mode === 'register') {
      if (pwd.value !== pwd2.value) throw new Error('两次密码输入不一致')
      await http.post('/user/v1/register', {
        mail: mail.value, pwd: pwd.value, name: name.value, verificationCode: code.value
      })
      notice.value = '注册成功，正在前往登录'
      router.push('/login')
    } else {
      await http.post('/user/v1/password/reset', {
        mail: mail.value, code: code.value, newPassword: newPassword.value
      })
      notice.value = '密码已重置，请重新登录'
      router.push('/login')
    }
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    submitting.value = false
  }
}

onBeforeUnmount(() => window.clearInterval(timer))
</script>

<template>
  <section class="auth-page">
    <div class="auth-art">
      <span class="eyebrow">QILIN SHOP ACCOUNT</span>
      <h2>把每一次购买，<br />变成清楚的记录。</h2>
      <p>订单、地址、优惠券与收藏均与账户隔离。你的验证码只用于本次安全验证。</p>
    </div>
    <div class="panel auth-panel">
      <span class="eyebrow">{{ mode === 'forgot' ? 'ACCOUNT RECOVERY' : 'MEMBER ACCESS' }}</span>
      <h1>{{ title }}</h1>
      <p style="color: var(--muted)">麒麟商城 QiLin Shop</p>
      <p v-if="error" class="error-banner">{{ error }}</p>
      <p v-if="notice" class="success-banner">{{ notice }}</p>
      <p v-if="mockCode" class="mock-code">本地 Mock 邮件验证码：<strong>{{ mockCode }}</strong></p>
      <form @submit.prevent="submit">
        <label v-if="mode === 'register'" class="field">
          <span>昵称</span>
          <input v-model="name" maxlength="32" placeholder="2-32 个字符" />
        </label>
        <label class="field">
          <span>QQ 邮箱</span>
          <input v-model="mail" type="email" required autocomplete="email" placeholder="name@qq.com" />
        </label>
        <div v-if="mode !== 'login'" class="field">
          <span>图形验证码</span>
          <div class="captcha-control">
            <input
              v-model="captchaCode"
              aria-label="图形验证码"
              inputmode="numeric"
              maxlength="4"
              autocomplete="off"
              placeholder="输入右侧 4 位数字"
            />
            <button
              type="button"
              class="captcha-image"
              aria-label="刷新图形验证码"
              :aria-busy="!captchaLoaded"
              @click="refreshCaptcha"
            >
              <img :src="captchaSrc" alt="图形验证码" @load="captchaLoadedSuccessfully" @error="captchaLoadFailed" />
            </button>
          </div>
          <small class="field-hint">点击图片可刷新；发送邮箱验证码后原图形验证码会失效。</small>
        </div>
        <label v-if="mode === 'login'" class="field">
          <span>密码</span>
          <input v-model="pwd" type="password" required autocomplete="current-password" />
        </label>
        <template v-else>
          <div class="field">
            <span>邮箱验证码</span>
            <div style="display: flex; gap: 8px">
              <input v-model="code" aria-label="邮箱验证码" inputmode="numeric" maxlength="6" required style="flex:1" />
              <button type="button" class="ghost-button small" :disabled="cooldown > 0" @click="requestCode">
                {{ cooldown > 0 ? `${cooldown}s` : '获取验证码' }}
              </button>
            </div>
          </div>
          <label v-if="mode === 'register'" class="field">
            <span>密码</span>
            <input v-model="pwd" type="password" minlength="8" required autocomplete="new-password" />
          </label>
          <label v-if="mode === 'register'" class="field">
            <span>确认密码</span>
            <input v-model="pwd2" type="password" minlength="8" required autocomplete="new-password" />
          </label>
          <label v-if="mode === 'forgot'" class="field">
            <span>新密码</span>
            <input v-model="newPassword" type="password" minlength="8" required autocomplete="new-password" />
          </label>
        </template>
        <button class="primary-button" :disabled="submitting">{{ submitting ? '处理中…' : action }}</button>
      </form>
      <div class="auth-links">
        <RouterLink v-if="mode !== 'login'" to="/login">返回登录</RouterLink>
        <RouterLink v-if="mode === 'login'" to="/register">创建账户</RouterLink>
        <RouterLink v-if="mode === 'login'" to="/forgot">忘记密码</RouterLink>
      </div>
    </div>
  </section>
</template>
