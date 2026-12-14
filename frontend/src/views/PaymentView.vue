<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { errorMessage, http } from '../api/http'
import { money } from '../utils/format'

const route = useRoute()
const router = useRouter()
const order = ref<any>(null)
const payment = ref<any>(null)
const error = ref('')
const loading = ref(false)
const initializing = ref(true)
const selectedChannel = ref<'ALIPAY' | 'MOCK'>(
  route.query.channel === 'MOCK' ? 'MOCK' : 'ALIPAY'
)

async function loadOrder() {
  initializing.value = true
  try {
    order.value = await http.get(`/order/v1/detail/${route.params.orderNo}`) as unknown as any
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    initializing.value = false
  }
}

async function startPayment() {
  loading.value = true
  error.value = ''
  try {
    payment.value = await http.post(
      `/order/v1/pay/${route.params.orderNo}`,
      null,
      { params: { channel: selectedChannel.value } }
    ) as unknown as any
    if (payment.value?.channel === 'ALIPAY' && payment.value?.status === 0 && payment.value?.payNo) {
      window.location.assign(`/api/payment/v1/alipay/form/${encodeURIComponent(payment.value.payNo)}`)
    }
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

onMounted(loadOrder)
</script>

<template>
  <div class="page-heading">
    <div>
      <span class="eyebrow">SECURE PAYMENT</span>
      <h1>选择支付方式</h1>
      <p>支付宝走官方页面支付；开发环境可继续使用 Mock 支付完成业务流程。</p>
    </div>
  </div>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <div v-if="initializing" class="loading">正在加载订单…</div>
  <section v-else-if="order && order.status === 1" class="panel" style="max-width:760px;margin:0 auto;text-align:center">
    <span class="eyebrow">ORDER {{ route.params.orderNo }}</span>
    <h2 style="font-size:44px;margin:20px 0">支付已完成</h2>
    <p style="color:var(--muted)">订单已支付，可前往订单详情查看发货进度。</p>
    <RouterLink :to="`/orders/${route.params.orderNo}`" class="primary-button" style="margin-top:22px">查看订单</RouterLink>
  </section>
  <section v-else-if="order && !payment" class="panel payment-choice">
    <span class="eyebrow">ORDER {{ route.params.orderNo }}</span>
    <p style="color:var(--muted)">应付金额</p>
    <h2 style="font-size:44px;margin:8px 0 24px">{{ money(order.payAmount) }}</h2>
    <label class="sku-option" :class="{ active: selectedChannel === 'ALIPAY' }">
      <input v-model="selectedChannel" type="radio" value="ALIPAY" />
      <strong>支付宝</strong>
      <small>跳转到支付宝沙箱或正式收银台，完成后由异步通知确认结果。</small>
    </label>
    <label class="sku-option" :class="{ active: selectedChannel === 'MOCK' }">
      <input v-model="selectedChannel" type="radio" value="MOCK" />
      <strong>Mock 支付</strong>
      <small>仅用于开发和演示，不产生真实扣款。</small>
    </label>
    <button class="primary-button" style="width:100%;margin-top:18px" :disabled="loading" @click="startPayment">
      {{ loading ? '正在创建支付单…' : selectedChannel === 'ALIPAY' ? '前往支付宝支付' : '使用 Mock 支付' }}
    </button>
  </section>
  <section v-else-if="payment" class="panel" style="max-width:760px;margin:0 auto;text-align:center">
    <span class="eyebrow">ORDER {{ route.params.orderNo }}</span>
    <h2 style="font-size:44px;margin:20px 0">{{ money(payment.amount) }}</h2>
    <p style="color:var(--muted)">支付渠道：{{ payment.channel === 'ALIPAY' ? '支付宝' : 'Mock 支付' }}</p>
    <template v-if="payment.status === 1">
      <p class="success-banner">支付已完成</p>
      <RouterLink :to="`/orders/${route.params.orderNo}`" class="primary-button">查看订单</RouterLink>
    </template>
    <template v-else-if="payment.mock">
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

<style scoped>
.payment-choice {
  max-width: 620px;
  margin: 0 auto;
  display: grid;
  gap: 12px;
}
</style>
