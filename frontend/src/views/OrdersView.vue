<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import EmptyState from '../components/EmptyState.vue'
import { errorMessage, http } from '../api/http'
import { dateTime, money, orderStatus } from '../utils/format'

const orders = ref<any[]>([])
const status = ref<number | ''>('')
const error = ref('')
const loading = ref(true)

const filters = [
  { value: '', label: '全部订单' },
  { value: 0, label: '待支付' },
  { value: 1, label: '待发货' },
  { value: 4, label: '已发货' },
  { value: 3, label: '已完成' },
  { value: 5, label: '售后中' },
  { value: 7, label: '已退款' }
] as const

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await http.get('/order/v1/list', {
      params: {
        status: status.value === '' ? undefined : status.value,
        pageNum: 1,
        pageSize: 30
      }
    }) as unknown as any
    orders.value = data.records || []
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

function chooseStatus(value: number | '') {
  status.value = value
  load()
}

function statusClass(value: number) {
  if (value === 0) return 'pending'
  if ([4, 8].includes(value)) return 'shipping'
  if ([5, 6, 7, 9].includes(value)) return 'refund'
  if (value === 2) return 'muted'
  if (value === 3) return 'done'
  return 'active'
}

function actionVisible(order: any) {
  return order.status === 0
    || order.status === 4
    || [1, 4, 3, 9].includes(order.status)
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

// 浏览器后退可能从 bfcache 恢复页面，此时 onMounted 不会再次触发，需要手动刷新订单状态。
function handlePageShow(event: PageTransitionEvent) {
  if (event.persisted) load()
}

onMounted(() => {
  load()
  window.addEventListener('pageshow', handlePageShow)
})

onBeforeUnmount(() => {
  window.removeEventListener('pageshow', handlePageShow)
})
</script>

<template>
  <div class="page-heading orders-heading">
    <div>
      <span class="eyebrow">ORDER ARCHIVE</span>
      <h1>我的订单</h1>
      <p>查看支付、发货、物流与售后进度，每一步状态变化都有记录。</p>
    </div>
    <RouterLink to="/products" class="ghost-button">继续选购</RouterLink>
  </div>

  <div class="order-filter-shell">
    <button
      v-for="item in filters"
      :key="String(item.value)"
      class="order-filter"
      :class="{ active: status === item.value }"
      @click="chooseStatus(item.value)"
    >
      {{ item.label }}
    </button>
  </div>

  <p v-if="error" class="error-banner">{{ error }}</p>
  <div v-if="loading" class="loading">正在读取订单…</div>
  <EmptyState
    v-else-if="!orders.length"
    title="还没有相关订单"
    description="选择商品并完成结算后，订单会出现在这里。"
  >
    <RouterLink to="/products" class="primary-button small" style="margin-top: 18px">去逛商品</RouterLink>
  </EmptyState>

  <section v-else class="orders-list">
    <article v-for="order in orders" :key="order.orderNo" class="order-card">
      <div class="order-main">
        <div class="order-card-head">
          <div>
            <span class="order-number">订单 {{ order.orderNo }}</span>
            <span>{{ dateTime(order.createTime) }}</span>
          </div>
          <span class="status-badge" :class="statusClass(order.status)">{{ orderStatus(order.status) }}</span>
        </div>

        <div class="order-address">
          <div class="address-mark">{{ (order.receiverName || '收').slice(0, 1) }}</div>
          <div>
            <strong>{{ order.receiverName }}</strong>
            <p>{{ order.receiverAddress }}</p>
          </div>
        </div>

        <div v-if="order.trackingNo" class="order-logistics">
          <span>物流信息</span>
          <strong>{{ order.shippingCompany }} · {{ order.trackingNo }}</strong>
        </div>
        <div v-else class="order-logistics muted">
          <span>履约状态</span>
          <strong>{{ order.status === 0 ? '等待付款' : order.status === 1 ? '等待商家发货' : '暂无物流单号' }}</strong>
        </div>

        <div v-if="actionVisible(order)" class="order-actions">
          <RouterLink :to="`/orders/${order.orderNo}`" class="ghost-button small">订单详情</RouterLink>
          <RouterLink v-if="order.status === 0" :to="`/payment/${order.orderNo}`" class="primary-button small">去支付</RouterLink>
          <button v-if="order.status === 0" class="text-button" @click="cancel(order.orderNo)">取消订单</button>
          <button v-if="order.status === 4" class="primary-button small" @click="confirmReceipt(order.orderNo)">确认收货</button>
          <RouterLink v-if="[1, 4, 3, 9].includes(order.status)" to="/after-sales" class="text-button">申请售后</RouterLink>
        </div>
      </div>

      <aside class="order-summary">
        <span>订单金额</span>
        <strong>{{ money(order.payAmount) }}</strong>
        <small v-if="Number(order.refundedAmount) > 0">已退 {{ money(order.refundedAmount) }}</small>
        <RouterLink :to="`/orders/${order.orderNo}`" class="order-detail-arrow">查看详情 →</RouterLink>
      </aside>
    </article>
  </section>
</template>

<style scoped>
.orders-heading { align-items: center; }
.order-filter-shell {
  display: flex;
  gap: 6px;
  overflow-x: auto;
  padding: 5px;
  margin-bottom: 22px;
  border: 1px solid var(--line);
  border-radius: 13px;
  background: rgba(251,250,247,.62);
  scrollbar-width: none;
}
.order-filter-shell::-webkit-scrollbar { display: none; }
.order-filter {
  flex: 0 0 auto;
  min-height: 38px;
  padding: 0 15px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--muted);
  font-size: 12px;
}
.order-filter:hover { color: var(--ink); }
.order-filter.active {
  background: var(--card);
  color: var(--accent-deep);
  box-shadow: 0 2px 9px rgba(35,42,38,.07);
}
.orders-list { display: grid; gap: 14px; }
.order-card {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 205px;
  gap: 0;
  padding: 0;
  border: 1px solid var(--line);
  border-radius: 16px;
  background: var(--card);
  box-shadow: var(--shadow-soft);
  overflow: hidden;
  transition: border-color .18s ease, box-shadow .18s ease, transform .18s ease;
}
.order-card:hover {
  border-color: var(--line-strong);
  box-shadow: var(--shadow-lift);
  transform: translateY(-1px);
}
.order-main { min-width: 0; padding: 22px 24px 20px; }
.order-card-head,
.order-card-head > div {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 15px;
}
.order-card-head > div {
  justify-content: flex-start;
  color: var(--muted);
  font-size: 10px;
}
.order-number { color: var(--ink-soft); font-size: 12px; font-weight: 550; }
.status-badge.active { background: #e9ede6; color: var(--accent-deep); }
.status-badge.pending { background: #f3ead8; color: #80653a; }
.status-badge.shipping { background: #e7edf0; color: #466473; }
.status-badge.refund { background: #f6e7e3; color: #97574f; }
.status-badge.done { background: #e5efe6; color: #396345; }
.status-badge.muted { background: var(--paper-deep); color: var(--muted); }
.order-address {
  display: flex;
  align-items: center;
  gap: 13px;
  margin: 19px 0 16px;
}
.address-mark {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  flex: 0 0 auto;
  border-radius: 11px;
  background: #eceee8;
  color: var(--accent-deep);
  font-family: var(--display-font);
  font-size: 17px;
}
.order-address strong { display: block; font-size: 13px; }
.order-address p {
  max-width: 620px;
  margin: 3px 0 0;
  color: var(--muted);
  font-size: 11px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.order-logistics {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 10px 12px;
  border-radius: 9px;
  background: rgba(235,231,223,.48);
  font-size: 11px;
}
.order-logistics span { color: var(--muted); }
.order-logistics strong { font-weight: 500; }
.order-logistics.muted strong { color: var(--ink-soft); }
.order-actions {
  display: flex;
  align-items: center;
  gap: 9px;
  flex-wrap: wrap;
  margin-top: 17px;
}
.order-summary {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  justify-content: center;
  padding: 24px;
  border-left: 1px solid var(--line);
  background: linear-gradient(180deg, rgba(242,239,232,.55), rgba(235,231,223,.35));
  text-align: right;
}
.order-summary > span { color: var(--muted); font-size: 10px; }
.order-summary > strong {
  margin: 5px 0 2px;
  font-family: var(--display-font);
  font-size: 25px;
  font-weight: 550;
}
.order-summary > small { color: var(--danger); font-size: 10px; }
.order-detail-arrow { margin-top: 22px; color: var(--accent-deep); font-size: 11px; }

@media (max-width: 760px) {
  .orders-heading { align-items: flex-start; }
  .order-card { grid-template-columns: 1fr; }
  .order-summary {
    align-items: center;
    flex-direction: row;
    justify-content: space-between;
    gap: 14px;
    padding: 14px 20px;
    border-top: 1px solid var(--line);
    border-left: 0;
  }
  .order-summary > strong { margin: 0; font-size: 20px; }
  .order-detail-arrow { margin-top: 0; }
}
@media (max-width: 540px) {
  .order-main { padding: 18px; }
  .order-card-head { align-items: flex-start; }
  .order-card-head > div { align-items: flex-start; flex-direction: column; gap: 4px; }
  .order-address p { white-space: normal; line-height: 1.6; }
  .order-actions { align-items: stretch; }
}
</style>
