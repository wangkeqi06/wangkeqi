<script setup lang="ts">
import { onMounted, ref } from 'vue'
import EmptyState from '../components/EmptyState.vue'
import { errorMessage, http } from '../api/http'
import { dateTime, money } from '../utils/format'

const center = ref<any[]>([])
const mine = ref<any[]>([])
const error = ref('')
const tab = ref<'center' | 'mine'>('center')

async function load() {
  try {
    const [centerData, mineData] = await Promise.all([
      http.get('/coupon/v1/center') as unknown as Promise<any>,
      http.get('/coupon/v1/mine') as unknown as Promise<any>
    ])
    center.value = centerData || []
    mine.value = mineData || []
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function claim(id: number) {
  try {
    await http.post(`/coupon/v1/claim/${id}`)
    await load()
    tab.value = 'mine'
  } catch (e) {
    error.value = errorMessage(e)
  }
}

function value(coupon: any) {
  return coupon.type === 'DISCOUNT'
    ? `${Number(coupon.discountRate) / 10} 折`
    : coupon.discountAmount ? money(coupon.discountAmount) : '满减'
}

onMounted(load)
</script>

<template>
  <div class="page-heading"><div><span class="eyebrow">QILIN BENEFITS</span><h1>优惠券</h1><p>领取、锁定、核销与退回均由服务端幂等处理。</p></div></div>
  <div class="tabs">
    <button :class="{ active: tab === 'center' }" @click="tab = 'center'">优惠券中心</button>
    <button :class="{ active: tab === 'mine' }" @click="tab = 'mine'">我的优惠券</button>
  </div>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <template v-if="tab === 'center'">
    <div v-if="center.length" class="coupon-grid">
      <article v-for="coupon in center" :key="coupon.id" class="coupon-card">
        <span class="eyebrow">{{ coupon.type }}</span>
        <div class="coupon-value">{{ value(coupon) }}</div>
        <h3>{{ coupon.name }}</h3>
        <p>满 {{ money(coupon.thresholdAmount) }} 可用 · 每人限领 {{ coupon.perUserLimit }} 张</p>
        <p>有效期至 {{ dateTime(coupon.endTime) }}</p>
        <button class="primary-button small" @click="claim(coupon.id)">立即领取 · 剩余 {{ coupon.remaining }}</button>
      </article>
    </div>
    <EmptyState v-else title="暂无在领优惠券" description="新的优惠活动上线后会显示在这里。" />
  </template>
  <template v-else>
    <div v-if="mine.length" class="coupon-grid">
      <article v-for="coupon in mine" :key="coupon.id" class="coupon-card">
        <span class="eyebrow">{{ coupon.status === 0 ? 'AVAILABLE' : coupon.status === 1 ? 'LOCKED' : coupon.status === 2 ? 'USED' : 'RELEASED' }}</span>
        <div class="coupon-value">{{ value(coupon) }}</div>
        <h3>{{ coupon.name }}</h3>
        <p>满 {{ money(coupon.thresholdAmount) }} 可用</p>
        <p>有效期至 {{ dateTime(coupon.expireTime) }}</p>
        <RouterLink v-if="coupon.status === 0" to="/products" class="ghost-button small">去使用</RouterLink>
      </article>
    </div>
    <EmptyState v-else title="还没有优惠券" description="去优惠券中心领取本期权益。" />
  </template>
</template>
