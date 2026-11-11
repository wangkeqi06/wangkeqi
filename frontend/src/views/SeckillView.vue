<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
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
const now = ref(Date.now())
window.setInterval(() => now.value = Date.now(), 1000)

function state(activity: any) {
  if (now.value < new Date(activity.startTime).getTime()) return '即将开始'
  if (now.value >= new Date(activity.endTime).getTime()) return '已结束'
  return activity.availableStock > 0 ? '抢购中' : '已抢完'
}

const hasAddress = computed(() => Boolean(selectedAddress.value))

async function load() {
  try {
    const [activityData, addressData] = await Promise.all([
      http.get('/seckill/v1/activities') as unknown as Promise<any>,
      http.get('/user/v1/address/list') as unknown as Promise<any>
    ])
    activities.value = activityData || []
    addresses.value = addressData || []
    selectedAddress.value = addresses.value.find((item) => item.defaultStatus === 1)?.id || addresses.value[0]?.id || null
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function reserve(activity: any) {
  if (!hasAddress.value) return (error.value = '请先在个人中心添加收货地址')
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
}

onMounted(load)
</script>

<template>
  <div class="page-heading"><div><span class="eyebrow">FLASH SALE</span><h1>限时秒杀</h1><p>Redis 原子限购与 RabbitMQ 异步建单，只在真实库存内放行。</p></div></div>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <div v-if="activities.length" class="seckill-grid">
    <article v-for="activity in activities" :key="activity.id" class="seckill-card">
      <span class="eyebrow" style="color:#d9c99d">{{ state(activity) }}</span>
      <h2 style="font-family:'Noto Serif SC',serif">{{ activity.title }}</h2>
      <strong>{{ money(activity.seckillPrice) }}</strong>
      <p style="color:rgba(255,255,255,.68)">库存 {{ activity.availableStock }} / {{ activity.totalStock }} · 每人限 {{ activity.perUserLimit }} 件</p>
      <small>{{ dateTime(activity.startTime) }} 至 {{ dateTime(activity.endTime) }}</small>
      <button class="primary-button small" style="margin-top:auto;align-self:flex-start"
        :disabled="state(activity) !== '抢购中' || results[activity.id]?.status === 0" @click="reserve(activity)">
        {{ results[activity.id]?.status === 0 ? '正在创建订单…' : '立即抢购' }}
      </button>
      <small v-if="results[activity.id]?.errorMessage">{{ results[activity.id].errorMessage }}</small>
    </article>
  </div>
  <EmptyState v-else title="暂无秒杀活动" description="管理员创建并预热活动后会显示在这里。" />
</template>
