<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { errorMessage, http } from '../api/http'
import { dateTime, money } from '../utils/format'

const sales = ref<any[]>([])
const orders = ref<any[]>([])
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

async function load() {
  const [saleData, orderData] = await Promise.all([
    http.get('/order/v1/after-sales') as unknown as Promise<any>,
    http.get('/order/v1/list', { params: { pageNum: 1, pageSize: 30 } }) as unknown as Promise<any>
  ])
  sales.value = saleData || []
  orders.value = (orderData.records || []).filter((item: any) => [1,3,4].includes(item.status))
}

async function submit() {
  error.value = ''
  try {
    const no = await http.post('/order/v1/after-sales', {
      ...form,
      refundAmount: Number(form.refundAmount)
    }) as unknown as string
    notice.value = `售后单 ${no} 已提交`
    form.requestId = crypto.randomUUID()
    await load()
  } catch (e) {
    error.value = errorMessage(e)
  }
}

onMounted(load)
</script>

<template>
  <div class="page-heading"><div><span class="eyebrow">AFTER-SALES</span><h1>售后服务</h1><p>退款金额不能超过订单实付金额，审核通过后由支付中心执行原路退款。</p></div></div>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <p v-if="notice" class="success-banner">{{ notice }}</p>
  <div class="split-layout">
    <section class="panel">
      <h2>我的售后申请</h2>
      <article v-for="sale in sales" :key="sale.afterSaleNo" class="order-card">
        <div>
          <span class="eyebrow">{{ sale.afterSaleNo }}</span>
          <h3>{{ sale.orderNo }} · {{ sale.type }}</h3>
          <p>{{ sale.reason }}</p>
          <p v-if="sale.rejectReason" class="warning-text">拒绝原因：{{ sale.rejectReason }}</p>
          <small style="color:var(--muted)">{{ dateTime(sale.applyTime) }}</small>
        </div>
        <div style="text-align:right"><span class="status-badge">{{ ['待审核','已通过','已拒绝','已退款'][sale.status] }}</span><strong style="display:block;margin-top:12px">{{ money(sale.refundAmount) }}</strong></div>
      </article>
      <p v-if="!sales.length" style="color:var(--muted)">暂无售后记录。</p>
    </section>
    <aside class="panel sticky-panel">
      <h2>申请售后</h2>
      <form class="form-grid" @submit.prevent="submit">
        <label class="field full"><span>订单</span>
          <select v-model="form.orderNo" required>
            <option value="">请选择订单</option>
            <option v-for="order in orders" :key="order.orderNo" :value="order.orderNo">{{ order.orderNo }} · {{ money(order.payAmount) }}</option>
          </select>
        </label>
        <label class="field"><span>类型</span><select v-model="form.type"><option>REFUND</option><option>RETURN</option><option>EXCHANGE</option></select></label>
        <label class="field"><span>退款金额</span><input v-model="form.refundAmount" type="number" min="0.01" step="0.01" required /></label>
        <label class="field full"><span>原因</span><input v-model="form.reason" maxlength="200" required /></label>
        <label class="field full"><span>说明</span><textarea v-model="form.description" maxlength="1000" rows="4"></textarea></label>
        <button class="primary-button full" type="submit">提交申请</button>
      </form>
    </aside>
  </div>
</template>
