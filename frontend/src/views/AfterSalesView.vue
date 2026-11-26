<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { errorMessage, http } from '../api/http'
import { dateTime, money } from '../utils/format'

const sales = ref<any[]>([])
const orders = ref<any[]>([])
const orderDetail = ref<any>(null)
const selectedItems = reactive<Record<number, number>>({})
const error = ref('')
const notice = ref('')
const form = reactive({
  requestId: crypto.randomUUID(),
  orderNo: '',
  type: 'REFUND',
  reason: '',
  description: '',
  refundAmount: ''
})
const saleStatus: Record<number, string> = {
  0: '待审核', 1: '待退款', 2: '已拒绝', 3: '已退款', 4: '退货中', 5: '已退货入库'
}
const selectedRefundItems = computed(() => Object.entries(selectedItems)
  .filter(([, quantity]) => Number(quantity) > 0)
  .map(([orderItemId, quantity]) => ({
    orderItemId: Number(orderItemId), quantity: Number(quantity)
  })))

async function load() {
  const [saleData, orderData] = await Promise.all([
    http.get('/order/v1/after-sales') as unknown as Promise<any>,
    http.get('/order/v1/list', { params: { pageNum: 1, pageSize: 100 } }) as unknown as Promise<any>
  ])
  sales.value = saleData || []
  orders.value = (orderData.records || []).filter((item: any) => [1, 3, 4, 9].includes(item.status))
}

watch(() => form.orderNo, async (orderNo) => {
  orderDetail.value = null
  Object.keys(selectedItems).forEach((key) => delete selectedItems[Number(key)])
  if (!orderNo) return
  orderDetail.value = await http.get(`/order/v1/detail/${orderNo}`) as unknown as any
})

watch(() => form.type, (type) => {
  if (type === 'REFUND') {
    Object.keys(selectedItems).forEach((key) => delete selectedItems[Number(key)])
  }
})

async function submit() {
  error.value = ''
  if (!form.orderNo) return (error.value = '请选择订单')
  if (form.type === 'RETURN' && !selectedRefundItems.value.length) {
    return (error.value = '退货退款请选择退货商品和数量')
  }
  try {
    const no = await http.post('/order/v1/after-sales', {
      ...form,
      refundAmount: Number(form.refundAmount),
      items: selectedRefundItems.value
    }) as unknown as string
    notice.value = `售后单 ${no} 已提交`
    form.requestId = crypto.randomUUID()
    form.orderNo = ''
    form.reason = ''
    form.description = ''
    form.refundAmount = ''
    await load()
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function submitReturn(sale: any) {
  const company = prompt('退货物流公司', '顺丰速运')
  if (!company) return
  const trackingNo = prompt('退货运单号')
  if (!trackingNo) return
  try {
    await http.put(`/order/v1/after-sales/${sale.afterSaleNo}/return-shipping`, null, {
      params: { company, trackingNo }
    })
    notice.value = '退货运单已提交，等待商家签收入库'
    await load()
  } catch (e) {
    error.value = errorMessage(e)
  }
}

onMounted(load)
</script>

<template>
  <div class="page-heading">
    <div>
      <span class="eyebrow">AFTER-SALES</span>
      <h1>售后服务</h1>
      <p>累计退款不超过实付金额；退货退款需提交退货运单，商家签收入库后才执行退款。</p>
    </div>
  </div>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <p v-if="notice" class="success-banner">{{ notice }}</p>
  <div class="split-layout">
    <section class="panel">
      <h2>我的售后申请</h2>
      <article v-for="sale in sales" :key="sale.afterSaleNo" class="order-card">
        <div>
          <span class="eyebrow">{{ sale.afterSaleNo }}</span>
          <h3>{{ sale.orderNo }} · {{ sale.type === 'RETURN' ? '退货退款' : '仅退款' }}</h3>
          <p>{{ sale.reason }}</p>
          <p v-if="sale.rejectReason" class="warning-text">拒绝原因：{{ sale.rejectReason }}</p>
          <p v-if="sale.returnTrackingNo" style="color:var(--muted)">
            退货：{{ sale.returnShippingCompany }} {{ sale.returnTrackingNo }}
          </p>
          <small style="color:var(--muted)">{{ dateTime(sale.applyTime) }}</small>
          <div v-if="sale.status === 4" style="margin-top:12px">
            <button class="primary-button small" @click="submitReturn(sale)">填写退货运单</button>
          </div>
        </div>
        <div style="text-align:right">
          <span class="status-badge">{{ saleStatus[sale.status] || sale.status }}</span>
          <strong style="display:block;margin-top:12px">{{ money(sale.refundAmount) }}</strong>
        </div>
      </article>
      <p v-if="!sales.length" style="color:var(--muted)">暂无售后记录。</p>
    </section>
    <aside class="panel sticky-panel">
      <h2>申请售后</h2>
      <form class="form-grid" @submit.prevent="submit">
        <label class="field full">
          <span>订单</span>
          <select v-model="form.orderNo" required>
            <option value="">请选择订单</option>
            <option v-for="order in orders" :key="order.orderNo" :value="order.orderNo">
              {{ order.orderNo }} · {{ money(order.payAmount) }}
            </option>
          </select>
        </label>
        <label class="field">
          <span>类型</span>
          <select v-model="form.type">
            <option value="REFUND">仅退款</option>
            <option value="RETURN">退货退款</option>
          </select>
        </label>
        <label class="field">
          <span>退款金额</span>
          <input v-model="form.refundAmount" type="number" min="0.01" step="0.01" required />
        </label>
        <div v-if="form.type === 'RETURN' && orderDetail" class="field full">
          <span>退货商品与数量</span>
          <label v-for="item in orderDetail.items" :key="item.id" class="summary-row">
            <span>{{ item.productName }}（最多 {{ item.num }}）</span>
            <input v-model.number="selectedItems[item.id]" type="number" min="0" :max="item.num" />
          </label>
        </div>
        <label class="field full"><span>原因</span><input v-model="form.reason" maxlength="200" required /></label>
        <label class="field full"><span>说明</span><textarea v-model="form.description" maxlength="1000" rows="4"></textarea></label>
        <button class="primary-button full" type="submit">提交申请</button>
      </form>
      <p class="field-hint">未发货订单选择“仅退款”会自动回补库存；已发货订单请选择“退货退款”。</p>
    </aside>
  </div>
</template>
