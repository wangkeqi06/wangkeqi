<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import EmptyState from '../components/EmptyState.vue'
import { errorMessage, http } from '../api/http'
import { dateTime, money } from '../utils/format'

const router = useRouter()
const activities = ref<any[]>([])
const addresses = ref<any[]>([])
const selectedAddress = ref<number | null>(null)
const results = ref<Record<number, any>>({})
const error = ref('')
const loading = ref(true)
const now = ref(Date.now())
const timer = window.setInterval(() => { now.value = Date.now() }, 1000)

const activeCount = computed(() =>
  activities.value.filter((activity) => stateKey(activity) === 'active').length
)
const upcomingCount = computed(() =>
  activities.value.filter((activity) => stateKey(activity) === 'upcoming').length
)

function stateKey(activity: any) {
  if (now.value < new Date(activity.startTime).getTime()) return 'upcoming'
  if (now.value >= new Date(activity.endTime).getTime()) return 'ended'
  return activity.availableStock > 0 ? 'active' : 'soldout'
}

function stateText(activity: any) {
  return ({
    upcoming: '即将开始',
    ended: '已结束',
    active: '抢购中',
    soldout: '已抢空'
  } as Record<string, string>)[stateKey(activity)]
}

function remainingPercent(activity: any) {
  const total = Number(activity.totalStock || 0)
  if (!total) return 0
  return Math.max(0, Math.min(100, Math.round(Number(activity.availableStock || 0) / total * 100)))
}

function countdown(activity: any) {
  const start = new Date(activity.startTime).getTime()
  const end = new Date(activity.endTime).getTime()
  const key = stateKey(activity)
  if (key === 'ended') return '本场活动已结束'
  if (key === 'soldout') return '库存已全部释放'
  const target = key === 'upcoming' ? start : end
  const seconds = Math.max(0, Math.floor((target - now.value) / 1000))
  const days = Math.floor(seconds / 86400)
  const hours = Math.floor(seconds % 86400 / 3600)
  const minutes = Math.floor(seconds % 3600 / 60)
  const rest = seconds % 60
  const clock = [hours, minutes, rest].map((value) => String(value).padStart(2, '0')).join(':')
  return `${key === 'upcoming' ? '距开始' : '距结束'} ${days > 0 ? `${days}天 ` : ''}${clock}`
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [activityData, addressData] = await Promise.all([
      http.get('/seckill/v1/activities') as unknown as Promise<any>,
      http.get('/user/v1/address/list') as unknown as Promise<any>
    ])
    activities.value = activityData || []
    addresses.value = addressData || []
    selectedAddress.value = addresses.value.find((item) => item.defaultStatus === 1)?.id
      || addresses.value[0]?.id || null
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

async function reserve(activity: any) {
  if (!selectedAddress.value) return (error.value = '请先在个人中心添加收货地址')
  error.value = ''
  try {
    results.value[activity.id] = await http.post(`/seckill/v1/activities/${activity.id}/reserve`, {
      requestId: crypto.randomUUID(),
      addressId: selectedAddress.value
    }) as unknown as any
    poll(activity.id, results.value[activity.id].requestId)
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function poll(activityId: number, requestId: string) {
  try {
    for (let i = 0; i < 20; i++) {
      await new Promise((resolve) => setTimeout(resolve, 1200))
      const data = await http.get(`/seckill/v1/requests/${requestId}`) as unknown as any
      results.value[activityId] = { ...results.value[activityId], ...data }
      if (data.status === 1 && data.orderNo) {
        router.push(`/payment/${data.orderNo}`)
        return
      }
      if (data.status !== 0) return
    }
  } catch (e) {
    error.value = errorMessage(e)
  }
}

onMounted(load)
onUnmounted(() => window.clearInterval(timer))
</script>

<template>
  <div class="page-heading seckill-heading">
    <div>
      <span class="eyebrow">FLASH SALE</span>
      <h1>限时秒杀</h1>
      <p>Redis 原子扣减与按用户限购控制入场，RabbitMQ 在后台异步创建订单。</p>
    </div>
    <div class="seckill-overview">
      <span><strong>{{ activeCount }}</strong> 场进行中</span>
      <span><strong>{{ upcomingCount }}</strong> 场即将开始</span>
      <button class="ghost-button small" @click="load">刷新</button>
    </div>
  </div>

  <p v-if="error" class="error-banner">{{ error }}</p>
  <section class="seckill-address-bar">
    <div>
      <span class="eyebrow">DELIVERY</span>
      <strong>选择收货地址</strong>
    </div>
    <select v-if="addresses.length" v-model="selectedAddress" aria-label="秒杀收货地址">
      <option v-for="address in addresses" :key="address.id" :value="address.id">
        {{ address.receiveName }} · {{ address.phone }} · {{ address.province }}{{ address.city }}{{ address.detailAddress }}
      </option>
    </select>
    <RouterLink v-else to="/profile" class="text-button">先去添加地址 →</RouterLink>
  </section>

  <div v-if="loading" class="loading">正在同步秒杀场次…</div>
  <div v-else-if="activities.length" class="seckill-grid" :class="{ 'single-activity': activities.length === 1 }">
    <article
      v-for="activity in activities"
      :key="activity.id"
      class="seckill-card"
      :class="[`state-${stateKey(activity)}`]"
    >
      <div class="seckill-card-top">
        <span class="seckill-state">{{ stateText(activity) }}</span>
        <span>限购 {{ activity.perUserLimit }} 件</span>
      </div>
      <div class="seckill-title">
        <span class="eyebrow">QILIN FLASH</span>
        <h2>{{ activity.title }}</h2>
      </div>
      <div class="seckill-price-row">
        <strong>{{ money(activity.seckillPrice) }}</strong>
        <span>{{ countdown(activity) }}</span>
      </div>
      <div class="stock-progress">
        <div><span>剩余库存</span><strong>{{ activity.availableStock }} / {{ activity.totalStock }}</strong></div>
        <div class="stock-track"><i :style="{ width: `${remainingPercent(activity)}%` }"></i></div>
      </div>
      <div class="seckill-meta">
        <span>{{ dateTime(activity.startTime) }}</span>
        <span>至 {{ dateTime(activity.endTime) }}</span>
      </div>
      <div class="seckill-action">
        <button
          class="primary-button"
          :disabled="stateKey(activity) !== 'active' || results[activity.id]?.status === 0 || !selectedAddress"
          @click="reserve(activity)"
        >
          {{
            results[activity.id]?.status === 0
              ? '正在创建订单…'
              : stateKey(activity) === 'upcoming'
                ? '等待开始'
                : stateKey(activity) === 'soldout'
                  ? '已抢空'
                  : stateKey(activity) === 'ended'
                    ? '活动结束'
                    : '立即抢购'
          }}
        </button>
        <span v-if="results[activity.id]?.errorMessage" class="seckill-error">
          {{ results[activity.id].errorMessage }}
        </span>
      </div>
    </article>
  </div>
  <EmptyState v-else title="暂无秒杀活动" description="管理员创建并预热活动后会显示在这里。" />
</template>

<style scoped>
.seckill-heading { align-items: center; }
.seckill-overview {
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 13px 16px;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: rgba(251,250,247,.7);
  color: var(--muted);
  font-size: 11px;
  white-space: nowrap;
}
.seckill-overview strong {
  margin-right: 4px;
  color: var(--ink);
  font-size: 18px;
}
.seckill-address-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 22px;
  padding: 17px 20px;
  margin-bottom: 20px;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: rgba(251,250,247,.64);
}
.seckill-address-bar > div { display: grid; gap: 3px; }
.seckill-address-bar strong { font-size: 13px; }
.seckill-address-bar select { width: min(620px, 66%); }
.seckill-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; }
.seckill-grid.single-activity {
  grid-template-columns: minmax(0, 680px);
  justify-content: center;
}
.seckill-card {
  min-height: 330px;
  padding: 24px;
  border-radius: 18px;
  border: 1px solid rgba(49,69,60,.18);
  background:
    radial-gradient(circle at 94% 8%, rgba(219,204,165,.16), transparent 28%),
    linear-gradient(145deg, #263b34 0%, #3f584e 68%, #5b6f64 100%);
  box-shadow: 0 14px 34px rgba(37,52,46,.12);
  overflow: hidden;
  position: relative;
}
.seckill-card::after {
  content: "";
  position: absolute;
  width: 190px;
  height: 190px;
  border: 1px solid rgba(255,255,255,.09);
  border-radius: 50%;
  right: -72px;
  bottom: -92px;
}
.seckill-card.state-upcoming {
  background:
    radial-gradient(circle at 92% 10%, rgba(194,170,127,.14), transparent 30%),
    linear-gradient(145deg, #44524b, #69786f);
}
.seckill-card.state-ended,
.seckill-card.state-soldout {
  background: linear-gradient(145deg, #6f746f, #999d97);
  box-shadow: none;
}
.seckill-card-top,
.seckill-price-row,
.stock-progress > div,
.seckill-meta,
.seckill-action {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.seckill-card-top { color: rgba(255,255,255,.58); font-size: 10px; }
.seckill-state {
  padding: 5px 9px;
  border: 1px solid rgba(255,255,255,.16);
  border-radius: 999px;
  color: #eadfc5;
}
.seckill-title { margin: 34px 0 24px; }
.seckill-title .eyebrow { color: rgba(231,216,184,.7); }
.seckill-title h2 {
  margin: 8px 0 0;
  color: #fff;
  font-size: clamp(24px, 3vw, 32px);
  line-height: 1.35;
  font-weight: 500;
}
.seckill-price-row { align-items: baseline; }
.seckill-price-row strong {
  color: #fff;
  font-family: var(--display-font);
  font-size: 38px;
  font-weight: 500;
}
.seckill-price-row span { color: rgba(255,255,255,.68); font-size: 11px; font-variant-numeric: tabular-nums; }
.stock-progress { margin-top: 24px; }
.stock-progress > div { color: rgba(255,255,255,.58); font-size: 10px; }
.stock-progress strong { color: rgba(255,255,255,.85); font-weight: 500; }
.stock-track {
  height: 4px !important;
  margin-top: 9px;
  border-radius: 999px;
  background: rgba(255,255,255,.12);
  overflow: hidden;
}
.stock-track i {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: #d9c89d;
}
.seckill-meta {
  align-items: flex-start;
  margin-top: 15px;
  color: rgba(255,255,255,.48);
  font-size: 9px;
}
.seckill-meta span:last-child { text-align: right; }
.seckill-action {
  position: relative;
  z-index: 1;
  margin-top: 24px;
}
.seckill-action .primary-button {
  min-width: 150px;
  background: #f4f0e7;
  color: var(--accent-deep);
  box-shadow: none;
}
.seckill-action .primary-button:hover { background: #fff; }
.seckill-action .primary-button:disabled {
  background: rgba(255,255,255,.12);
  color: rgba(255,255,255,.46);
}
.seckill-error { color: #f1d8d3; font-size: 10px; text-align: right; }

@media (max-width: 900px) {
  .seckill-grid { grid-template-columns: 1fr; }
  .seckill-heading { align-items: flex-start; }
}
@media (max-width: 620px) {
  .seckill-overview { width: 100%; justify-content: space-between; }
  .seckill-address-bar { align-items: flex-start; flex-direction: column; }
  .seckill-address-bar select { width: 100%; }
  .seckill-card { min-height: 310px; padding: 20px; }
  .seckill-price-row { align-items: flex-start; flex-direction: column; gap: 5px; }
  .seckill-action { align-items: flex-start; flex-direction: column; }
}
</style>
