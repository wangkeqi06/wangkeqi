<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { errorMessage, http } from '../api/http'
import { dateTime, money, orderStatus } from '../utils/format'

const route = useRoute()
const order = ref<any>(null)
const logistics = ref<any>(null)
const error = ref('')
const notice = ref('')
const confirming = ref(false)
const review = ref({ orderNo: '', productId: 0, rating: 5, content: '' })

// 待支付时轮询订单状态：支付宝异步通知可能延迟，支付成功后页面需自动刷新，避免用户手动 F5。
const POLL_INTERVAL = 2000
const POLL_MAX_TIMES = 45
const polling = ref(false)
const pollTimeout = ref(false)
let pollTimer: ReturnType<typeof setTimeout> | null = null
let pollTimes = 0

function clearPollTimer() {
  if (pollTimer !== null) {
    clearTimeout(pollTimer)
    pollTimer = null
  }
}

function stopPolling() {
  clearPollTimer()
  polling.value = false
}

async function fetchOrder() {
  return http.get(`/order/v1/detail/${route.params.orderNo}`) as unknown as Promise<any>
}

async function loadLogistics() {
  try {
    logistics.value = await http.get(`/order/v1/logistics/${route.params.orderNo}`) as unknown as any
  } catch {
    // 物流信息加载失败不影响订单主状态展示
  }
}

async function load() {
  error.value = ''
  try {
    order.value = await fetchOrder()
    await loadLogistics()
    startPollingIfWaiting()
  } catch (e) {
    error.value = errorMessage(e)
  }
}

function startPollingIfWaiting() {
  stopPolling()
  pollTimeout.value = false
  pollTimes = 0
  if (order.value?.status === 0) {
    polling.value = true
    pollTimer = setTimeout(pollOnce, POLL_INTERVAL)
  }
}

async function pollOnce() {
  pollTimer = null
  pollTimes += 1
  try {
    const latest = await fetchOrder()
    order.value = latest
    if (latest.status !== 0) {
      // 已支付/已取消等终态：停止轮询并补拉物流
      stopPolling()
      await loadLogistics()
      return
    }
  } catch {
    // 单次查询失败（网络抖动等）不中断，继续重试到上限
  }
  if (pollTimes >= POLL_MAX_TIMES) {
    polling.value = false
    pollTimeout.value = true
    return
  }
  pollTimer = setTimeout(pollOnce, POLL_INTERVAL)
}

async function manualRefresh() {
  await load()
}

onMounted(load)

onBeforeUnmount(stopPolling)

function chooseReview(item: any) {
  review.value = {
    orderNo: order.value.orderNo,
    productId: item.productId,
    rating: 5,
    content: ''
  }
}

async function submitReview() {
  error.value = ''
  try {
    await http.post('/product/v1/reviews/create', {
      ...review.value,
      images: []
    })
    notice.value = '评价已提交'
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function confirmReceipt() {
  if (!window.confirm('确认已经收到商品吗？')) return
  confirming.value = true
  error.value = ''
  try {
    await http.put(`/order/v1/confirm/${route.params.orderNo}`)
    notice.value = '已确认收货，订单已完成'
    await load()
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    confirming.value = false
  }
}
</script>

<template>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <p v-if="notice" class="success-banner">{{ notice }}</p>
  <div v-else-if="!order" class="loading">正在加载订单…</div>
  <template v-else>
    <div class="page-heading">
      <div>
        <span class="eyebrow">ORDER DETAIL</span>
        <h1>{{ orderStatus(order.status) }}</h1>
        <p>订单号 {{ order.orderNo }} · {{ dateTime(order.createTime) }}</p>
      </div>
      <RouterLink v-if="order.status === 0" :to="`/payment/${order.orderNo}`" class="primary-button">继续支付</RouterLink>
      <button v-else-if="order.status === 1" class="ghost-button" disabled>等待商家发货</button>
      <button v-else-if="order.status === 4" class="primary-button" :disabled="confirming" @click="confirmReceipt">
        {{ confirming ? '正在确认…' : '确认收货' }}
      </button>
    </div>

    <p v-if="polling" class="poll-banner">
      <span class="poll-spinner" aria-hidden="true"></span>
      正在确认支付结果，页面将自动刷新…
    </p>
    <p v-else-if="pollTimeout" class="error-banner">
      支付结果仍在确认中，若已完成扣款请稍候片刻，或
      <button type="button" class="text-button" @click="manualRefresh">手动刷新</button>
    </p>

    <div class="split-layout">
      <div>
        <section class="panel">
          <h2>商品快照</h2>
          <article v-for="item in order.items" :key="`${item.productId}-${item.skuId}`" class="cart-item">
            <img :src="item.productImg || '/qilin-placeholder.svg'" alt="" />
            <div>
              <h3>{{ item.productName }}</h3><p>{{ item.skuSpecs }} × {{ item.num }}</p>
              <button v-if="order.status === 3" class="ghost-button small" @click="chooseReview(item)">评价商品</button>
            </div>
            <strong>{{ money(item.totalPrice) }}</strong>
          </article>
        </section>
        <section v-if="review.productId" class="panel">
          <h2>评价商品</h2>
          <form class="form-grid" @submit.prevent="submitReview">
            <label class="field"><span>评分</span><select v-model="review.rating"><option v-for="n in 5" :key="n" :value="n">{{ n }} 星</option></select></label>
            <label class="field full"><span>评价内容</span><textarea v-model="review.content" minlength="2" maxlength="1000" rows="4" required></textarea></label>
            <button class="primary-button">提交评价</button>
          </form>
        </section>
        <section class="panel">
          <h2>物流轨迹</h2>
          <p v-if="!logistics?.trackingNo" style="color:var(--muted)">商家尚未发货。</p>
          <template v-else>
            <p>{{ logistics.shippingCompany }} · {{ logistics.trackingNo }}</p>
            <ul class="timeline">
              <li v-for="event in logistics.events" :key="event.eventTime">
                <strong>{{ event.description }}</strong>
                <p style="color:var(--muted);font-size:12px">{{ dateTime(event.eventTime) }} {{ event.location }}</p>
              </li>
            </ul>
          </template>
        </section>
      </div>
      <aside class="panel sticky-panel">
        <h2>费用与地址</h2>
        <div class="summary-row"><span>商品总额</span><span>{{ money(order.totalAmount) }}</span></div>
        <div class="summary-row"><span>优惠</span><span>− {{ money(order.discountAmount) }}</span></div>
        <div class="summary-row total"><span>实付</span><strong>{{ money(order.payAmount) }}</strong></div>
        <hr style="border:0;border-top:1px solid var(--line);margin:20px 0" />
        <strong>{{ order.receiverName }}</strong>
        <p>{{ order.receiverPhone }}</p>
        <p style="color:var(--muted)">{{ order.receiverAddress }}</p>
        <p v-if="order.remark" style="font-size:12px">备注：{{ order.remark }}</p>
      </aside>
    </div>
  </template>
</template>

<style scoped>
.poll-banner {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0 0 18px;
  padding: 12px 16px;
  border-radius: 12px;
  background: #eef2ea;
  color: var(--accent-deep);
  font-size: 13px;
}
.poll-spinner {
  width: 14px;
  height: 14px;
  flex: 0 0 auto;
  border: 2px solid rgba(47, 74, 58, 0.25);
  border-top-color: var(--accent-deep);
  border-radius: 50%;
  animation: poll-spin 0.8s linear infinite;
}
@keyframes poll-spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
