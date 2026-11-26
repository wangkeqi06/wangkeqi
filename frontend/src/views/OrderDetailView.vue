<script setup lang="ts">
import { onMounted, ref } from 'vue'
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

async function load() {
  try {
    order.value = await http.get(`/order/v1/detail/${route.params.orderNo}`) as unknown as any
    logistics.value = await http.get(`/order/v1/logistics/${route.params.orderNo}`) as unknown as any
  } catch (e) {
    error.value = errorMessage(e)
  }
}

onMounted(load)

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
