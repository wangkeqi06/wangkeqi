<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { errorMessage, http } from '../api/http'
import { useAuthStore } from '../stores/auth'
import { dateTime } from '../utils/format'

const auth = useAuthStore()
const tab = ref<'profile' | 'address' | 'security'>('profile')
const addresses = ref<any[]>([])
const wallet = ref<any>({ balance: 0, ledger: [] })
const error = ref('')
const notice = ref('')
const mockCode = ref('')
const avatarInput = ref<HTMLInputElement | null>(null)
const editingAddressId = ref<number | null>(null)
const captchaCode = ref('')
const captchaVersion = ref(Date.now())
const captchaFailed = ref(false)
const captchaLoaded = ref(false)
const profile = reactive({ name: '', slogan: '', sex: 0 })
const address = reactive({
  receiveName: '',
  phone: '',
  province: '',
  city: '',
  region: '',
  detailAddress: '',
  defaultStatus: 0
})
const password = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const email = reactive({ mail: '', code: '', password: '' })

const roleLabel = computed(() => ({
  0: '会员',
  1: '管理员',
  2: '运营 / 客服'
} as Record<number, string>)[auth.user?.role || 0])
const recentLedger = computed(() => (wallet.value.ledger || []).slice(0, 7))

function refreshCaptcha() {
  captchaCode.value = ''
  captchaFailed.value = false
  captchaLoaded.value = false
  captchaVersion.value = Date.now()
}

async function load() {
  error.value = ''
  try {
    await auth.fetchInfo()
    Object.assign(profile, {
      name: auth.user?.name || '',
      slogan: auth.user?.slogan || '',
      sex: Number((auth.user as any)?.sex ?? 0)
    })
    const [addressData, walletData] = await Promise.all([
      http.get('/user/v1/address/list') as unknown as Promise<any[]>,
      http.get('/user/v1/points') as unknown as Promise<any>
    ])
    addresses.value = addressData || []
    wallet.value = walletData || { balance: 0, ledger: [] }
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
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function uploadAvatar(event: Event) {
  const file = (event.target as HTMLInputElement).files?.[0]
  if (!file) return
  const formData = new FormData()
  formData.append('file', file)
  try {
    await http.post('/user/v1/avatar', formData, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
    notice.value = '头像已更新'
    await auth.fetchInfo()
  } catch (e) {
    error.value = errorMessage(e)
  }
}

function resetAddressForm() {
  editingAddressId.value = null
  Object.assign(address, {
    receiveName: '',
    phone: '',
    province: '',
    city: '',
    region: '',
    detailAddress: '',
    defaultStatus: 0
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
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function removeAddress(id: number) {
  if (!confirm('确认删除该地址？历史订单快照不会受影响。')) return
  try {
    await http.delete('/user/v1/address/delete', { params: { idList: id } })
    addresses.value = await http.get('/user/v1/address/list') as unknown as any[]
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function changePassword() {
  error.value = ''
  if (password.newPassword !== password.confirmPassword) {
    return (error.value = '两次新密码不一致')
  }
  try {
    await http.post('/user/v1/password/change', password)
    auth.clear()
    notice.value = '密码已修改，请重新登录'
  } catch (e) {
    error.value = errorMessage(e)
  }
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
  } catch (e) {
    error.value = errorMessage(e)
  }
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
  } catch (e) {
    error.value = errorMessage(e)
  }
}

onMounted(load)
</script>

<template>
  <div class="page-heading profile-heading">
    <div>
      <span class="eyebrow">MEMBER PROFILE</span>
      <h1>个人中心</h1>
      <p>管理个人资料、收货地址、账户安全与积分权益。</p>
    </div>
  </div>

  <section class="member-hero">
    <div class="member-identity">
      <div class="avatar-uploader">
        <img :src="auth.user?.headImg || '/qilin-avatar.svg'" alt="用户头像" />
        <div>
          <span class="member-role">{{ roleLabel }}</span>
          <h2>{{ auth.user?.name || '麒麟会员' }}</h2>
          <p>{{ auth.user?.mail }}</p>
          <input
            ref="avatarInput"
            type="file"
            accept="image/jpeg,image/png,image/webp"
            hidden
            @change="uploadAvatar"
          />
          <button class="ghost-button small" @click="avatarInput?.click()">更换头像</button>
        </div>
      </div>
    </div>
    <div class="member-stats">
      <div>
        <span>可用积分</span>
        <strong>{{ wallet.balance || 0 }}</strong>
        <small>100 积分抵 1 元</small>
      </div>
      <div>
        <span>收货地址</span>
        <strong>{{ addresses.length }}</strong>
        <small>已保存地址</small>
      </div>
      <div>
        <span>账户状态</span>
        <strong class="member-status">{{ auth.user?.status === 0 ? '停用' : '正常' }}</strong>
        <small>加入于 {{ dateTime(auth.user?.createTime).split(' ')[0] }}</small>
      </div>
    </div>
  </section>

  <p v-if="error" class="error-banner">{{ error }}</p>
  <p v-if="notice" class="success-banner">{{ notice }}</p>
  <p v-if="mockCode" class="mock-code">Mock 邮箱验证码：{{ mockCode }}</p>

  <div class="profile-navigation">
    <div class="profile-tabs">
      <button :class="{ active: tab === 'profile' }" @click="tab = 'profile'">个人资料</button>
      <button :class="{ active: tab === 'address' }" @click="tab = 'address'">收货地址</button>
      <button :class="{ active: tab === 'security' }" @click="tab = 'security'">账户安全</button>
    </div>
    <div class="profile-shortcuts">
      <RouterLink to="/favorites">我的收藏</RouterLink>
      <RouterLink to="/history">浏览历史</RouterLink>
      <RouterLink to="/notifications">通知中心</RouterLink>
      <RouterLink to="/orders">我的订单</RouterLink>
    </div>
  </div>

  <section v-if="tab === 'profile'" class="profile-layout">
    <div class="panel profile-form-panel">
      <div class="panel-title">
        <div>
          <span class="eyebrow">PROFILE</span>
          <h2>基本资料</h2>
        </div>
        <span>用于订单与评价展示</span>
      </div>
      <form class="form-grid profile-form" @submit.prevent="saveProfile">
        <label class="field"><span>昵称</span><input v-model="profile.name" minlength="2" maxlength="32" required /></label>
        <label class="field"><span>性别</span><select v-model.number="profile.sex"><option :value="0">保密 / 女</option><option :value="1">男</option></select></label>
        <label class="field full"><span>个性签名</span><textarea v-model="profile.slogan" maxlength="255" rows="4" placeholder="写一句简短介绍"></textarea></label>
        <button class="primary-button">保存资料</button>
      </form>
    </div>

    <aside class="panel points-panel">
      <div class="panel-title compact">
        <div>
          <span class="eyebrow">POINTS</span>
          <h2>积分权益</h2>
        </div>
        <strong>{{ wallet.balance || 0 }}</strong>
      </div>
      <p class="points-rule">支付成功每实付 1 元奖励 1 积分，全额退款会返还抵扣积分并冲正奖励。</p>
      <div class="ledger-list">
        <div v-for="item in recentLedger" :key="`${item.type}-${item.referenceNo}`" class="ledger-row">
          <div>
            <strong>{{ item.description || item.type }}</strong>
            <span>{{ dateTime(item.createTime) }}</span>
          </div>
          <b :class="{ minus: item.changeAmount < 0 }">{{ item.changeAmount > 0 ? '+' : '' }}{{ item.changeAmount }}</b>
        </div>
        <p v-if="!recentLedger.length" class="ledger-empty">暂无积分流水。</p>
      </div>
    </aside>
  </section>

  <section v-else-if="tab === 'address'" class="profile-layout">
    <div class="panel addresses-panel">
      <div class="panel-title">
        <div>
          <span class="eyebrow">DELIVERY</span>
          <h2>收货地址</h2>
        </div>
        <span>{{ addresses.length }} 个地址</span>
      </div>
      <div v-if="addresses.length" class="address-list">
        <article v-for="item in addresses" :key="item.id" class="address-card">
          <div class="address-index">{{ item.receiveName?.slice(0, 1) || '收' }}</div>
          <div class="address-copy">
            <div>
              <strong>{{ item.receiveName }}</strong>
              <span>{{ item.phone }}</span>
              <span v-if="item.defaultStatus" class="status-badge">默认</span>
            </div>
            <p>{{ item.province }}{{ item.city }}{{ item.region }}{{ item.detailAddress }}</p>
          </div>
          <div class="address-actions">
            <button class="text-button" @click="editAddress(item)">编辑</button>
            <button class="text-button danger-text" @click="removeAddress(item.id)">删除</button>
          </div>
        </article>
      </div>
      <p v-else class="address-empty">暂无收货地址，请在右侧添加。</p>
    </div>

    <aside class="panel address-form-panel">
      <div class="panel-title compact">
        <div>
          <span class="eyebrow">{{ editingAddressId ? 'EDIT' : 'NEW' }}</span>
          <h2>{{ editingAddressId ? '编辑地址' : '新增地址' }}</h2>
        </div>
      </div>
      <form class="form-grid" @submit.prevent="saveAddress">
        <label class="field"><span>收货人</span><input v-model="address.receiveName" required /></label>
        <label class="field"><span>手机号</span><input v-model="address.phone" pattern="1[3-9][0-9]{9}" required /></label>
        <label class="field"><span>省份</span><input v-model="address.province" required /></label>
        <label class="field"><span>城市</span><input v-model="address.city" required /></label>
        <label class="field"><span>区县</span><input v-model="address.region" required /></label>
        <label class="field"><span>默认地址</span><select v-model.number="address.defaultStatus"><option :value="0">否</option><option :value="1">是</option></select></label>
        <label class="field full"><span>详细地址</span><textarea v-model="address.detailAddress" minlength="5" maxlength="200" rows="3" required></textarea></label>
        <button class="primary-button full">{{ editingAddressId ? '保存修改' : '保存地址' }}</button>
        <button v-if="editingAddressId" type="button" class="ghost-button full" @click="resetAddressForm">取消编辑</button>
      </form>
    </aside>
  </section>

  <section v-else class="security-grid">
    <form class="panel security-card" @submit.prevent="changePassword">
      <div class="security-icon">密</div>
      <div class="panel-title compact">
        <div>
          <span class="eyebrow">PASSWORD</span>
          <h2>修改密码</h2>
        </div>
      </div>
      <p class="security-copy">修改后所有旧 Token 会失效，需要重新登录。</p>
      <div class="field"><label>原密码</label><input v-model="password.oldPassword" aria-label="原密码" type="password" required /></div>
      <div class="field"><label>新密码</label><input v-model="password.newPassword" aria-label="新密码" type="password" minlength="8" required /></div>
      <div class="field"><label>确认新密码</label><input v-model="password.confirmPassword" aria-label="确认新密码" type="password" minlength="8" required /></div>
      <button class="primary-button">修改密码</button>
    </form>

    <form class="panel security-card" @submit.prevent="bindEmail">
      <div class="security-icon">邮</div>
      <div class="panel-title compact">
        <div>
          <span class="eyebrow">EMAIL</span>
          <h2>更换邮箱</h2>
        </div>
      </div>
      <p class="security-copy">新邮箱验证成功后将成为新的登录账号。</p>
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
        <small class="field-hint">点击图片可刷新；获取邮箱验证码后需要重新获取图形验证码。</small>
      </div>
      <div class="field">
        <label>邮箱验证码</label>
        <div class="inline-field">
          <input v-model="email.code" aria-label="更换邮箱验证码" maxlength="6" required />
          <button type="button" class="ghost-button small" @click="requestEmailCode">获取</button>
        </div>
      </div>
      <div class="field"><label>当前密码</label><input v-model="email.password" aria-label="当前密码" type="password" required /></div>
      <button class="primary-button">确认更换</button>
    </form>
  </section>
</template>

<style scoped>
.profile-heading { margin-bottom: 24px; }
.member-hero {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(360px, .85fr);
  gap: 30px;
  align-items: stretch;
  padding: 28px 30px;
  margin-bottom: 24px;
  border: 1px solid var(--line);
  border-radius: 19px;
  background:
    radial-gradient(circle at 16% 10%, rgba(255,255,255,.85), transparent 34%),
    linear-gradient(135deg, #eeebe4, #e5e9e1);
  box-shadow: var(--shadow-soft);
}
.member-identity { display: flex; align-items: center; }
.avatar-uploader { gap: 20px; }
.avatar-uploader img {
  width: 84px;
  height: 84px;
  border: 3px solid rgba(255,255,255,.85);
  box-shadow: 0 8px 22px rgba(39,50,44,.1);
}
.member-role {
  display: inline-flex;
  margin-bottom: 7px;
  padding: 4px 8px;
  border-radius: 999px;
  background: rgba(47,70,62,.08);
  color: var(--accent-deep);
  font-size: 9px;
  letter-spacing: .08em;
}
.avatar-uploader h2 { margin: 0 0 2px; font-size: 27px; font-weight: 550; }
.avatar-uploader p { margin: 0 0 10px; color: var(--muted); font-size: 12px; }
.member-stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  align-items: center;
  gap: 1px;
  background: rgba(212,206,195,.55);
  border: 1px solid rgba(212,206,195,.62);
  border-radius: 14px;
  overflow: hidden;
}
.member-stats > div {
  height: 100%;
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 20px;
  background: rgba(251,250,247,.65);
}
.member-stats span { color: var(--muted); font-size: 10px; }
.member-stats strong {
  margin: 6px 0 2px;
  font-family: var(--display-font);
  font-size: 27px;
  line-height: 1;
  font-weight: 550;
}
.member-stats small { color: var(--muted); font-size: 9px; }
.member-stats .member-status { font-size: 20px; }

.profile-navigation {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 22px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--line);
}
.profile-tabs,
.profile-shortcuts { display: flex; align-items: center; gap: 7px; }
.profile-tabs button {
  min-height: 38px;
  padding: 0 14px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--muted);
  font-size: 12px;
}
.profile-tabs button.active {
  background: var(--accent-deep);
  color: #fff;
}
.profile-shortcuts a {
  padding: 6px 8px;
  color: var(--muted);
  font-size: 11px;
}
.profile-shortcuts a:hover { color: var(--ink); }
.profile-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 370px;
  gap: 20px;
  align-items: start;
}
.panel-title {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 24px;
}
.panel-title.compact { margin-bottom: 16px; }
.panel-title h2 { margin: 5px 0 0; font-size: 24px; }
.panel-title > span { color: var(--muted); font-size: 10px; }
.profile-form-panel,
.points-panel { min-height: 420px; }
.profile-form { margin-top: 8px; }
.profile-form .primary-button { width: max-content; }
.points-panel {
  background: linear-gradient(155deg, #fbfaf7, #f1eee7);
}
.points-panel .panel-title > strong {
  font-family: var(--display-font);
  font-size: 34px;
  font-weight: 550;
  color: var(--accent-deep);
}
.points-rule {
  padding: 11px 12px;
  border-radius: 10px;
  background: rgba(212,206,195,.3);
  color: var(--muted);
  font-size: 10px;
  line-height: 1.65;
}
.ledger-list { margin-top: 18px; }
.ledger-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 0;
  border-bottom: 1px solid var(--line);
}
.ledger-row:last-child { border-bottom: 0; }
.ledger-row div { min-width: 0; display: grid; gap: 2px; }
.ledger-row strong { font-size: 11px; font-weight: 500; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.ledger-row span { color: var(--muted); font-size: 9px; }
.ledger-row b { color: var(--accent-deep); font-size: 13px; }
.ledger-row b.minus { color: var(--danger); }
.ledger-empty { padding: 34px 0; color: var(--muted); text-align: center; font-size: 11px; }
.addresses-panel,
.address-form-panel { min-height: 480px; }
.address-list { display: grid; gap: 10px; }
.address-card {
  display: grid;
  grid-template-columns: 42px minmax(0, 1fr) auto;
  align-items: center;
  gap: 13px;
  padding: 16px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: rgba(255,255,255,.34);
}
.address-index {
  display: grid;
  place-items: center;
  width: 42px;
  height: 42px;
  border-radius: 12px;
  background: #eceee8;
  color: var(--accent-deep);
  font-family: var(--display-font);
  font-size: 17px;
}
.address-copy > div { display: flex; align-items: center; gap: 9px; flex-wrap: wrap; }
.address-copy strong { font-size: 13px; }
.address-copy span { color: var(--muted); font-size: 11px; }
.address-copy p { margin: 5px 0 0; color: var(--muted); font-size: 11px; line-height: 1.6; }
.address-actions { display: flex; }
.danger-text { color: var(--danger); }
.address-empty { padding: 60px 10px; color: var(--muted); text-align: center; }
.address-form-panel .form-grid { gap: 13px; }
.security-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 20px;
}
.security-card { min-height: 500px; }
.security-icon {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  margin-bottom: 32px;
  border-radius: 12px;
  background: #eceee8;
  color: var(--accent-deep);
  font-family: var(--display-font);
}
.security-copy { margin-top: -6px; color: var(--muted); font-size: 11px; line-height: 1.7; }
.security-card > .field { margin-top: 15px; }
.security-card > .primary-button { margin-top: 20px; }
.inline-field { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 8px; }

@media (max-width: 1040px) {
  .member-hero { grid-template-columns: 1fr; }
  .profile-layout { grid-template-columns: 1fr; }
  .profile-form-panel,
  .points-panel,
  .addresses-panel,
  .address-form-panel,
  .security-card { min-height: auto; }
}
@media (max-width: 760px) {
  .member-hero { padding: 22px; }
  .member-stats { grid-template-columns: 1fr; }
  .member-stats > div { padding: 14px 17px; }
  .profile-navigation { align-items: flex-start; flex-direction: column; }
  .profile-shortcuts { width: 100%; overflow-x: auto; padding-bottom: 4px; }
  .profile-shortcuts a { flex: 0 0 auto; }
  .security-grid { grid-template-columns: 1fr; }
  .address-card { grid-template-columns: 38px minmax(0, 1fr); }
  .address-actions { grid-column: 2; }
}
@media (max-width: 520px) {
  .profile-tabs { width: 100%; overflow-x: auto; }
  .profile-tabs button { flex: 0 0 auto; }
  .avatar-uploader { align-items: flex-start; }
  .avatar-uploader img { width: 70px; height: 70px; }
  .avatar-uploader h2 { font-size: 23px; }
}
</style>
