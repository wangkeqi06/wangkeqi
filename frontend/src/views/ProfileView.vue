<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { errorMessage, http } from '../api/http'
import { useAuthStore } from '../stores/auth'
import { dateTime } from '../utils/format'

const auth = useAuthStore()
const tab = ref<'profile' | 'address' | 'security'>('profile')
const addresses = ref<any[]>([])
const error = ref('')
const notice = ref('')
const mockCode = ref('')
const avatarInput = ref<HTMLInputElement | null>(null)
const profile = reactive({ name: '', slogan: '', sex: 0 })
const address = reactive({
  receiveName: '', phone: '', province: '', city: '', region: '', detailAddress: '', defaultStatus: 0
})
const password = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const email = reactive({ mail: '', code: '', password: '' })
const editingAddressId = ref<number | null>(null)
const captchaCode = ref('')
const captchaVersion = ref(Date.now())
const captchaFailed = ref(false)
const captchaLoaded = ref(false)

function refreshCaptcha() {
  captchaCode.value = ''
  captchaFailed.value = false
  captchaLoaded.value = false
  captchaVersion.value = Date.now()
}

async function load() {
  try {
    await auth.fetchInfo()
    Object.assign(profile, { name: auth.user?.name || '', slogan: auth.user?.slogan || '', sex: 0 })
    addresses.value = await http.get('/user/v1/address/list') as unknown as any[]
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function saveProfile() {
  error.value = ''
  try {
    await http.put('/user/v1/profile', profile)
    notice.value = '个人资料已更新'
    await auth.fetchInfo()
  } catch (e) { error.value = errorMessage(e) }
}

async function uploadAvatar(event: Event) {
  const file = (event.target as HTMLInputElement).files?.[0]
  if (!file) return
  const formData = new FormData()
  formData.append('file', file)
  try {
    await http.post('/user/v1/avatar', formData, { headers: { 'Content-Type': 'multipart/form-data' } })
    notice.value = '头像已更新'
    await auth.fetchInfo()
  } catch (e) { error.value = errorMessage(e) }
}

function resetAddressForm() {
  editingAddressId.value = null
  Object.assign(address, {
    receiveName: '', phone: '', province: '', city: '', region: '', detailAddress: '', defaultStatus: 0
  })
}

function editAddress(item: any) {
  editingAddressId.value = item.id
  Object.assign(address, {
    receiveName: item.receiveName,
    phone: item.phone,
    province: item.province,
    city: item.city,
    region: item.region,
    detailAddress: item.detailAddress,
    defaultStatus: item.defaultStatus ?? 0
  })
}

async function saveAddress() {
  error.value = ''
  try {
    if (editingAddressId.value) {
      await http.put('/user/v1/address/update', { ...address, id: editingAddressId.value })
      notice.value = '收货地址已更新'
    } else {
      await http.post('/user/v1/address/add', address)
      notice.value = '收货地址已新增'
    }
    resetAddressForm()
    addresses.value = await http.get('/user/v1/address/list') as unknown as any[]
  } catch (e) { error.value = errorMessage(e) }
}

async function removeAddress(id: number) {
  if (!confirm('确认删除该地址？历史订单快照不会受影响。')) return
  await http.delete('/user/v1/address/delete', { params: { idList: id } })
  addresses.value = await http.get('/user/v1/address/list') as unknown as any[]
}

async function changePassword() {
  error.value = ''
  if (password.newPassword !== password.confirmPassword) return (error.value = '两次新密码不一致')
  try {
    await http.post('/user/v1/password/change', password)
    auth.clear()
    notice.value = '密码已修改，请重新登录'
  } catch (e) { error.value = errorMessage(e) }
}

async function requestEmailCode() {
  error.value = ''
  try {
    if (!/^\d{4}$/.test(captchaCode.value)) throw new Error('请输入 4 位图形验证码')
    const data = await http.post('/user/v1/email-code', {
      mail: email.mail,
      scene: 'BIND_EMAIL',
      captchaCode: captchaCode.value
    }) as unknown as any
    mockCode.value = data?.mockCode || ''
    notice.value = data?.notice || '验证码已发送'
    refreshCaptcha()
  } catch (e) { error.value = errorMessage(e) }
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

async function bindEmail() {
  try {
    await http.post('/user/v1/email/bind', email)
    auth.clear()
    notice.value = '邮箱已更新，请重新登录'
  } catch (e) { error.value = errorMessage(e) }
}

onMounted(load)
</script>

<template>
  <div class="page-heading"><div><span class="eyebrow">MEMBER PROFILE</span><h1>个人中心</h1><p>资料、地址与账户安全均按当前用户隔离。</p></div></div>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <p v-if="notice" class="success-banner">{{ notice }}</p>
  <p v-if="mockCode" class="mock-code">Mock 邮箱验证码：{{ mockCode }}</p>
  <div class="tabs">
    <button :class="{ active: tab === 'profile' }" @click="tab = 'profile'">个人资料</button>
    <button :class="{ active: tab === 'address' }" @click="tab = 'address'">收货地址</button>
    <button :class="{ active: tab === 'security' }" @click="tab = 'security'">账户安全</button>
    <RouterLink to="/favorites">我的收藏</RouterLink>
    <RouterLink to="/history">浏览历史</RouterLink>
    <RouterLink to="/notifications">通知中心</RouterLink>
  </div>
  <section v-if="tab === 'profile'" class="split-layout">
    <div class="panel">
      <div class="avatar-uploader">
        <img :src="auth.user?.headImg || '/qilin-avatar.svg'" alt="用户头像" />
        <div>
          <h2>{{ auth.user?.name }}</h2>
          <p>{{ auth.user?.mail }}</p>
          <input ref="avatarInput" type="file" accept="image/jpeg,image/png,image/webp" hidden @change="uploadAvatar" />
          <button class="ghost-button small" @click="avatarInput?.click()">更换头像</button>
        </div>
      </div>
      <form class="form-grid" style="margin-top:30px" @submit.prevent="saveProfile">
        <label class="field"><span>昵称</span><input v-model="profile.name" minlength="2" maxlength="32" required /></label>
        <label class="field"><span>性别</span><select v-model="profile.sex"><option :value="0">保密/女</option><option :value="1">男</option></select></label>
        <label class="field full"><span>个性签名</span><textarea v-model="profile.slogan" maxlength="255" rows="3"></textarea></label>
        <button class="primary-button">保存资料</button>
      </form>
    </div>
    <aside class="panel">
      <span class="eyebrow">ACCOUNT</span>
      <h2>账户摘要</h2>
      <div class="summary-row"><span>角色</span><span>{{ auth.user?.role === 1 ? '管理员' : '会员' }}</span></div>
      <div class="summary-row"><span>状态</span><span>{{ auth.user?.status === 0 ? '已禁用' : '正常' }}</span></div>
      <div class="summary-row"><span>注册时间</span><span>{{ dateTime(auth.user?.createTime) }}</span></div>
    </aside>
  </section>
  <section v-else-if="tab === 'address'" class="split-layout">
    <div class="panel">
      <h2>地址列表</h2>
      <article v-for="item in addresses" :key="item.id" class="notification-card">
        <span class="notification-dot"></span>
        <div style="flex:1"><strong>{{ item.receiveName }} · {{ item.phone }}</strong><p>{{ item.province }}{{ item.city }}{{ item.region }}{{ item.detailAddress }}</p></div>
        <span v-if="item.defaultStatus" class="status-badge">默认</span>
        <button class="text-button" @click="editAddress(item)">编辑</button>
        <button class="text-button" @click="removeAddress(item.id)">删除</button>
      </article>
      <p v-if="!addresses.length" style="color:var(--muted)">暂无收货地址。</p>
    </div>
    <aside class="panel sticky-panel">
      <h2>{{ editingAddressId ? '编辑地址' : '新增地址' }}</h2>
      <form class="form-grid" @submit.prevent="saveAddress">
        <label class="field"><span>收货人</span><input v-model="address.receiveName" required /></label>
        <label class="field"><span>手机号</span><input v-model="address.phone" pattern="1[3-9][0-9]{9}" required /></label>
        <label class="field"><span>省份</span><input v-model="address.province" required /></label>
        <label class="field"><span>城市</span><input v-model="address.city" required /></label>
        <label class="field"><span>区县</span><input v-model="address.region" required /></label>
        <label class="field"><span>默认地址</span><select v-model="address.defaultStatus"><option :value="0">否</option><option :value="1">是</option></select></label>
        <label class="field full"><span>详细地址</span><textarea v-model="address.detailAddress" minlength="5" maxlength="200" required></textarea></label>
        <button class="primary-button full">{{ editingAddressId ? '保存修改' : '保存地址' }}</button>
        <button v-if="editingAddressId" type="button" class="ghost-button full" @click="resetAddressForm">取消编辑</button>
      </form>
    </aside>
  </section>
  <section v-else class="admin-forms">
    <form class="panel" @submit.prevent="changePassword">
      <h2>修改密码</h2>
      <div class="field"><label>原密码</label><input v-model="password.oldPassword" aria-label="原密码" type="password" required /></div>
      <div class="field"><label>新密码</label><input v-model="password.newPassword" aria-label="新密码" type="password" minlength="8" required /></div>
      <div class="field"><label>确认新密码</label><input v-model="password.confirmPassword" aria-label="确认新密码" type="password" minlength="8" required /></div>
      <button class="primary-button" style="margin-top:16px">修改密码</button>
    </form>
    <form class="panel" @submit.prevent="bindEmail">
      <h2>更换邮箱</h2>
      <div class="field"><label>新 QQ 邮箱</label><input v-model="email.mail" aria-label="新 QQ 邮箱" type="email" required /></div>
      <div class="field">
        <label>图形验证码</label>
        <div class="captcha-control">
          <input
            v-model="captchaCode"
            aria-label="更换邮箱图形验证码"
            inputmode="numeric"
            maxlength="4"
            autocomplete="off"
            placeholder="输入右侧 4 位数字"
          />
          <button
            type="button"
            class="captcha-image"
            aria-label="刷新更换邮箱图形验证码"
            :aria-busy="!captchaLoaded"
            @click="refreshCaptcha"
          >
            <img
              :src="`/api/user/v1/captcha?v=${captchaVersion}`"
              alt="更换邮箱图形验证码"
              @load="captchaLoadedSuccessfully"
              @error="captchaLoadFailed"
            />
          </button>
        </div>
        <small class="field-hint">点击图片可刷新；获取邮箱验证码后需重新获取图形验证码。</small>
      </div>
      <div class="field"><label>验证码</label><div style="display:flex;gap:8px"><input v-model="email.code" aria-label="更换邮箱验证码" maxlength="6" required style="flex:1" /><button type="button" class="ghost-button small" @click="requestEmailCode">获取</button></div></div>
      <div class="field"><label>当前密码</label><input v-model="email.password" aria-label="当前密码" type="password" required /></div>
      <button class="primary-button" style="margin-top:16px">确认更换</button>
    </form>
  </section>
</template>
