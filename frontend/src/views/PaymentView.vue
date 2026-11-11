<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { errorMessage, http } from '../api/http'
import { money } from '../utils/format'

const route = useRoute()
const router = useRouter()
const payment = ref<any>(null)
const error = ref('')
const loading = ref(true)

async function createPayment() {
  loading.value = true
  error.value = ''
  try {
    payment.value = await http.post(`/order/v1/pay/${route.params.orderNo}`) as unknown as any
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

async function mockPay() {
  try {
    await http.post(`/payment/v1/pay/${payment.value.payNo}`)
    router.replace({ path: '/payment-result', query: { orderNo: String(route.params.orderNo), channel: 'MOCK' } })
  } catch (e) {
    error.value = errorMessage(e)
  }
}

onMounted(createPayment)
</script>

<template>
  <div class="page-heading"><div><span class="eyebrow">SECURE PAYMENT</span><h1>完成支付</h1><p>金额以订单服务核算结果为准。</p></div></div>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <div v-if="loading" class="loading">正在创建支付单…</div>
  <section v-else-if="payment" class="panel" style="max-width:720px;margin:0 auto;text-align:center">
    <span class="eyebrow">ORDER {{ route.params.orderNo }}</span>
    <h2 style="font-size:44px;margin:20px 0">{{ money(payment.amount) }}</h2>
    <p style="color:var(--muted)">支付渠道：{{ payment.channel }}</p>
    <template v-if="payment.mock">
      <p class="mock-code">当前为开发环境 Mock 支付，不代表真实资金交易。</p>
      <button class="primary-button" style="min-width:240px" @click="mockPay">确认 Mock 支付</button>
    </template>
    <template v-else-if="payment.payHtml">
      <iframe :srcdoc="payment.payHtml" sandbox="allow-scripts allow-forms allow-top-navigation-by-user-activation"
        style="width:100%;height:560px;border:1px solid var(--line);border-radius:14px;background:white"></iframe>
    </template>
    <template v-else>
      <p class="error-banner">{{ error || '支付宝尚未返回收银台页面，请检查沙箱配置。' }}</p>
    </template>
  </section>
</template>
