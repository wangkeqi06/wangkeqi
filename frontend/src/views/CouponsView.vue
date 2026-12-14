<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import EmptyState from '../components/EmptyState.vue'
import { errorMessage, http } from '../api/http'
import { dateTime, money } from '../utils/format'

const center = ref<any[]>([])
const mine = ref<any[]>([])
const error = ref('')
const tab = ref<'center' | 'mine'>('center')
const loading = ref(true)
const claimingId = ref<number | null>(null)

const availableCount = computed(() => mine.value.filter((coupon) => coupon.status === 0).length)
const centerCount = computed(() => center.value.length)

function discountText(coupon: any) {
  if (coupon.type === 'DISCOUNT') {
    return `${Number(coupon.discountRate) / 10}折`
  }
  return coupon.discountAmount ? money(coupon.discountAmount).replace('.00', '') : '满减'
}

function scopeText(coupon: any) {
  if (coupon.scopeType === 'CATEGORY') return '指定分类可用'
  if (coupon.scopeType === 'PRODUCT') return '指定商品可用'
  return '全场商品可用'
}

function typeText(type: string) {
  return type === 'DISCOUNT' ? '折扣券' : '满减券'
}

function mineStatus(status: number) {
  return ({
    0: { text: '可使用', tone: 'active' },
    1: { text: '已锁定', tone: 'locked' },
    2: { text: '已使用', tone: 'muted' },
    3: { text: '已退回', tone: 'muted' }
  } as Record<number, { text: string; tone: string }>)[status] || { text: '未知', tone: 'muted' }
}

function dateOnly(value: any) {
  if (!value) return '--'
  return dateTime(value).split(' ')[0]
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [centerData, mineData] = await Promise.all([
      http.get('/coupon/v1/center') as unknown as Promise<any>,
      http.get('/coupon/v1/mine') as unknown as Promise<any>
    ])
    center.value = centerData || []
    mine.value = mineData || []
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

async function claim(id: number) {
  claimingId.value = id
  error.value = ''
  try {
    await http.post(`/coupon/v1/claim/${id}`)
    await load()
    tab.value = 'mine'
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    claimingId.value = null
  }
}

onMounted(load)
</script>

<template>
  <div class="page-heading benefits-heading">
    <div>
      <span class="eyebrow">QILIN BENEFITS</span>
      <h1>优惠券</h1>
      <p>领取、锁定、核销与退回均由服务端做防重复处理，退款后权益状态同步恢复。</p>
    </div>
    <div class="benefit-summary">
      <div><strong>{{ availableCount }}</strong><span>张可使用</span></div>
      <div><strong>{{ centerCount }}</strong><span>项正在领取</span></div>
    </div>
  </div>

  <div class="benefit-tabs">
    <button :class="{ active: tab === 'center' }" @click="tab = 'center'">
      优惠券中心
      <span>{{ centerCount }}</span>
    </button>
    <button :class="{ active: tab === 'mine' }" @click="tab = 'mine'">
      我的优惠券
      <span>{{ mine.length }}</span>
    </button>
  </div>

  <p v-if="error" class="error-banner">{{ error }}</p>
  <div v-if="loading" class="loading">正在读取优惠券…</div>

  <template v-else-if="tab === 'center'">
    <div v-if="center.length" class="coupon-grid">
      <article v-for="coupon in center" :key="coupon.id" class="coupon-card">
        <div class="coupon-stub">
          <span class="coupon-kind">{{ typeText(coupon.type) }}</span>
          <div class="coupon-value">{{ discountText(coupon) }}</div>
          <span class="coupon-threshold">满 {{ money(coupon.thresholdAmount) }} 可用</span>
        </div>
        <div class="coupon-body">
          <div class="coupon-topline">
            <span>{{ scopeText(coupon) }}</span>
            <span>剩 {{ coupon.remaining }} 张</span>
          </div>
          <h3>{{ coupon.name }}</h3>
          <p>每人限领 {{ coupon.perUserLimit }} 张</p>
          <div class="coupon-footer">
            <span>有效期至 {{ dateOnly(coupon.endTime) }}</span>
            <button class="primary-button small" :disabled="claimingId === coupon.id" @click="claim(coupon.id)">
              {{ claimingId === coupon.id ? '领取中…' : `立即领取 · 剩余 ${coupon.remaining}` }}
            </button>
          </div>
        </div>
      </article>
    </div>
    <EmptyState v-else title="暂无可领优惠券" description="新的优惠活动上线后会显示在这里。" />
  </template>

  <template v-else>
    <div v-if="mine.length" class="coupon-grid">
      <article
        v-for="coupon in mine"
        :key="coupon.id"
        class="coupon-card mine-coupon"
        :class="{ unavailable: coupon.status !== 0 }"
      >
        <div class="coupon-stub">
          <span class="coupon-kind">{{ typeText(coupon.type) }}</span>
          <div class="coupon-value">{{ discountText(coupon) }}</div>
          <span class="coupon-threshold">满 {{ money(coupon.thresholdAmount) }} 可用</span>
        </div>
        <div class="coupon-body">
          <div class="coupon-topline">
            <span>{{ scopeText(coupon) }}</span>
            <span class="coupon-state" :class="mineStatus(coupon.status).tone">{{ mineStatus(coupon.status).text }}</span>
          </div>
          <h3>{{ coupon.name }}</h3>
          <p>有效期至 {{ dateOnly(coupon.expireTime) }}</p>
          <div class="coupon-footer">
            <span>{{ coupon.status === 0 ? '结算时可直接抵扣' : '此券暂不可使用' }}</span>
            <RouterLink v-if="coupon.status === 0" to="/products" class="ghost-button small">去使用</RouterLink>
          </div>
        </div>
      </article>
    </div>
    <EmptyState v-else title="还没有优惠券" description="去优惠券中心领取本期权益。">
      <button class="primary-button small" style="margin-top: 18px" @click="tab = 'center'">去领券</button>
    </EmptyState>
  </template>
</template>

<style scoped>
.benefits-heading { align-items: center; }
.benefit-summary {
  display: flex;
  gap: 28px;
  padding: 18px 22px;
  border: 1px solid var(--line);
  border-radius: 16px;
  background: rgba(251, 250, 247, .72);
}
.benefit-summary div { display: grid; gap: 2px; }
.benefit-summary strong {
  font-family: var(--display-font);
  font-size: 28px;
  font-weight: 550;
  line-height: 1;
  color: var(--accent-deep);
}
.benefit-summary span { color: var(--muted); font-size: 11px; }

.benefit-tabs {
  width: fit-content;
  display: flex;
  gap: 4px;
  padding: 5px;
  margin: 0 0 24px;
  border: 1px solid var(--line);
  border-radius: 13px;
  background: rgba(251, 250, 247, .62);
}
.benefit-tabs button {
  min-height: 38px;
  border: 0;
  border-radius: 9px;
  padding: 0 16px;
  background: transparent;
  color: var(--muted);
  font-size: 13px;
}
.benefit-tabs button span {
  display: inline-grid;
  place-items: center;
  min-width: 20px;
  height: 20px;
  margin-left: 7px;
  border-radius: 999px;
  background: var(--paper-deep);
  font-size: 10px;
}
.benefit-tabs button.active {
  background: var(--accent-deep);
  color: #fff;
  box-shadow: 0 5px 14px rgba(47,70,62,.12);
}
.benefit-tabs button.active span { background: rgba(255,255,255,.16); }

.coupon-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; }
.coupon-card {
  display: grid;
  grid-template-columns: 154px minmax(0, 1fr);
  min-height: 190px;
  padding: 0;
  border-radius: 16px;
  box-shadow: var(--shadow-soft);
  transition: transform .18s ease, box-shadow .18s ease, border-color .18s ease;
}
.coupon-card:hover {
  transform: translateY(-2px);
  border-color: var(--line-strong);
  box-shadow: var(--shadow-lift);
}
.coupon-card::after {
  display: none;
}
.coupon-stub {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 22px 20px;
  background: linear-gradient(145deg, #edf0e9, #e4e9df);
  border-right: 1px dashed #cbc6ba;
  overflow: hidden;
}
.coupon-stub::before,
.coupon-stub::after {
  content: "";
  position: absolute;
  right: -9px;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--card);
  border: 1px solid var(--line);
}
.coupon-stub::before { top: -10px; }
.coupon-stub::after { bottom: -10px; }
.coupon-kind { color: var(--gold); font-size: 10px; letter-spacing: .12em; }
.coupon-value {
  margin: 12px 0 4px;
  font-size: clamp(30px, 4vw, 42px);
  line-height: 1;
}
.coupon-threshold { font-size: 11px; color: var(--muted); }
.coupon-body {
  min-width: 0;
  display: flex;
  flex-direction: column;
  padding: 21px 22px;
}
.coupon-topline {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  color: var(--muted);
  font-size: 10px;
}
.coupon-body h3 {
  margin: 13px 0 7px;
  font-size: 18px;
  line-height: 1.45;
}
.coupon-body p { margin: 0; color: var(--muted); font-size: 12px; }
.coupon-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  margin-top: auto;
  padding-top: 19px;
}
.coupon-footer > span { color: var(--muted); font-size: 10px; line-height: 1.5; }
.coupon-state {
  padding: 4px 8px;
  border-radius: 999px;
  background: #edf1eb;
  color: var(--accent-deep);
}
.coupon-state.locked { background: #f3ead8; color: #80653a; }
.coupon-state.muted { background: var(--paper-deep); color: var(--muted); }
.unavailable .coupon-stub { filter: grayscale(.65); background: #ece9e2; }
.unavailable .coupon-body { opacity: .76; }

@media (max-width: 900px) {
  .coupon-grid { grid-template-columns: 1fr; }
}
@media (max-width: 620px) {
  .benefits-heading { align-items: flex-start; }
  .benefit-summary { width: 100%; justify-content: space-between; }
  .coupon-card { grid-template-columns: 122px minmax(0, 1fr); min-height: 176px; }
  .coupon-stub { padding: 18px 15px; }
  .coupon-body { padding: 17px 16px; }
  .coupon-body h3 { font-size: 16px; }
  .coupon-footer { align-items: flex-start; flex-direction: column; }
}
</style>
