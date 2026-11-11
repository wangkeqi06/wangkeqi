<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import EmptyState from '../components/EmptyState.vue'
import { errorMessage, http } from '../api/http'
import { dateTime, money, orderStatus } from '../utils/format'

const router = useRouter()
const orders = ref<any[]>([])
const status = ref<number | ''>('')
const error = ref('')
const loading = ref(true)

async function load() {
  loading.value = true
  try {
    const data = await http.get('/order/v1/list', { params: { status: status.value || undefined, pageNum: 1, pageSize: 30 } }) as unknown as any
    orders.value = data.records || []
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

async function cancel(orderNo: string) {
  if (!confirm('确认取消该订单？库存与优惠券将自动退回。')) return
  try {
    await http.put(`/order/v1/cancel/${orderNo}`)
    await load()
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function confirmReceipt(orderNo: string) {
  try {
    await http.put(`/order/v1/confirm/${orderNo}`)
    await load()
  } catch (e) {
    error.value = errorMessage(e)
  }
}

onMounted(load)
</script>

<template>
  <div class="page-heading">
    <div><span class="eyebrow">ORDER ARCHIVE</span><h1>我的订单</h1><p>每一次状态变化都有明确记录。</p></div>
  </div>
  <div class="order-list-toolbar">
    <button v-for="item in [{v:'',l:'全部'},{v:0,l:'待支付'},{v:1,l:'待发货'},{v:4,l:'已发货'},{v:3,l:'已完成'},{v:5,l:'售后中'}]"
      :key="item.v" class="filter-chip" :class="{ active: status === item.v }" @click="status = item.v as any; load()">{{ item.l }}</button>
  </div>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <div v-if="loading" class="loading">正在读取订单…</div>
  <EmptyState v-else-if="!orders.length" title="还没有相关订单" description="选择商品并完成结算后，订单会出现在这里。">
    <RouterLink to="/products" class="primary-button small" style="margin-top:18px">去逛商品</RouterLink>
  </EmptyState>
  <section v-else class="panel">
    <article v-for="order in orders" :key="order.orderNo" class="order-card">
      <div>
        <div class="order-card-head">
          <span>订单 {{ order.orderNo }}</span>
          <span>{{ dateTime(order.createTime) }}</span>
        </div>
        <h3>{{ order.receiverName }} · {{ order.receiverAddress }}</h3>
        <p style="color:var(--muted);font-size:12px">{{ order.shippingCompany }} {{ order.trackingNo }}</p>
        <div class="table-actions">
          <RouterLink :to="`/orders/${order.orderNo}`" class="ghost-button small">订单详情</RouterLink>
          <RouterLink v-if="order.status === 0" :to="`/payment/${order.orderNo}`" class="primary-button small">去支付</RouterLink>
          <button v-if="order.status === 0" class="text-button" @click="cancel(order.orderNo)">取消</button>
          <button v-if="order.status === 4" class="secondary-button small" @click="confirmReceipt(order.orderNo)">确认收货</button>
          <RouterLink v-if="[1,4,3].includes(order.status)" to="/after-sales" class="text-button">申请售后</RouterLink>
        </div>
      </div>
      <div style="text-align:right">
        <span :class="['status-badge', { warn: order.status === 0, danger: [5,6,7].includes(order.status) }]">{{ orderStatus(order.status) }}</span>
        <strong style="display:block;font-size:20px;margin-top:14px">{{ money(order.payAmount) }}</strong>
      </div>
    </article>
  </section>
</template>
