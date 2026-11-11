<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { errorMessage, http } from '../api/http'
import { dateTime, money, orderStatus } from '../utils/format'

const route = useRoute()
const order = ref<any>(null)
const logistics = ref<any>(null)
const error = ref('')

async function load() {
  try {
    order.value = await http.get(`/order/v1/detail/${route.params.orderNo}`) as unknown as any
    logistics.value = await http.get(`/order/v1/logistics/${route.params.orderNo}`) as unknown as any
  } catch (e) {
    error.value = errorMessage(e)
  }
}

onMounted(load)
</script>

<template>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <div v-else-if="!order" class="loading">正在加载订单…</div>
  <template v-else>
    <div class="page-heading">
      <div>
        <span class="eyebrow">ORDER DETAIL</span>
        <h1>{{ orderStatus(order.status) }}</h1>
        <p>订单号 {{ order.orderNo }} · {{ dateTime(order.createTime) }}</p>
      </div>
      <RouterLink v-if="order.status === 0" :to="`/payment/${order.orderNo}`" class="primary-button">继续支付</RouterLink>
    </div>
    <div class="split-layout">
      <div>
        <section class="panel">
          <h2>商品快照</h2>
          <article v-for="item in order.items" :key="`${item.productId}-${item.skuId}`" class="cart-item">
            <img :src="item.productImg || '/qilin-placeholder.svg'" alt="" />
            <div><h3>{{ item.productName }}</h3><p>{{ item.skuSpecs }} × {{ item.num }}</p></div>
            <strong>{{ money(item.totalPrice) }}</strong>
          </article>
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
