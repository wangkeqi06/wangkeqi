<script setup lang="ts">
import { nextTick, onMounted, reactive, ref } from 'vue'
import * as echarts from 'echarts/core'
import { BarChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { errorMessage, http } from '../api/http'
import { dateTime, money, orderStatus } from '../utils/format'

const tabs = ['概览', '商品', '订单', '售后', '用户', '优惠券', '秒杀'] as const
const tab = ref<typeof tabs[number]>('概览')
const error = ref('')
const notice = ref('')
const stats = ref<any>({})
const users = ref<any[]>([])
const products = ref<any[]>([])
const orders = ref<any[]>([])
const afterSales = ref<any[]>([])
const coupons = ref<any[]>([])
const seckill = ref<any[]>([])
const categories = ref<any[]>([])
const brands = ref<any[]>([])
const lowStock = ref<any[]>([])
const aiStats = ref<any[]>([])
const chartEl = ref<HTMLElement | null>(null)
const uploadInput = ref<HTMLInputElement | null>(null)

echarts.use([BarChart, GridComponent, TooltipComponent, CanvasRenderer])

const productForm = reactive({
  name: '', categoryId: '', brandId: '', subtitle: '', mainImg: '', detail: '',
  price: '', originalPrice: '', status: 1, skuCode: '', skuPrice: '', skuStock: ''
})
const couponForm = reactive({
  name: '', type: 'FULL_REDUCTION', thresholdAmount: 100, discountAmount: 20, discountRate: 90,
  scopeType: 'ALL', productIds: '', startTime: '', endTime: '', totalQuantity: 100, perUserLimit: 1
})
const seckillForm = reactive({
  title: '', productId: '', skuId: '', seckillPrice: '', totalStock: 20,
  perUserLimit: 1, startTime: '', endTime: ''
})

async function loadAll() {
  error.value = ''
  try {
    const results = await Promise.allSettled([
      http.get('/order/v1/admin/stats'),
      http.get('/user/v1/admin/users'),
      http.get('/product/v1/page', { params: { pageNum: 1, pageSize: 100 } }),
      http.get('/order/v1/admin/page', { params: { pageNum: 1, pageSize: 100 } }),
      http.get('/order/v1/admin/after-sales'),
      http.get('/coupon/v1/admin/templates'),
      http.get('/seckill/v1/activities'),
      http.get('/product/v1/category/tree'),
      http.get('/product/v1/brands'),
      http.get('/product/v1/admin/low-stock', { params: { threshold: 10 } }),
      http.get('/ai/v1/admin/stats')
    ])
    const value = (index: number, fallback: any) =>
      results[index].status === 'fulfilled' ? (results[index] as PromiseFulfilledResult<any>).value ?? fallback : fallback
    stats.value = value(0, {})
    users.value = value(1, [])
    products.value = value(2, {}).records || []
    orders.value = value(3, {}).records || []
    afterSales.value = value(4, [])
    coupons.value = value(5, [])
    seckill.value = value(6, [])
    categories.value = value(7, [])
    brands.value = value(8, [])
    lowStock.value = value(9, [])
    aiStats.value = value(10, [])
    await nextTick()
    renderChart()
  } catch (e) {
    error.value = errorMessage(e)
  }
}

function renderChart() {
  if (!chartEl.value) return
  const chart = echarts.init(chartEl.value)
  chart.setOption({
    color: ['#30463f', '#a5895f'],
    grid: { left: 45, right: 20, top: 30, bottom: 40 },
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: aiStats.value.map((i) => i.day), axisLine: { lineStyle: { color: '#ddd7cc' } } },
    yAxis: { type: 'value', splitLine: { lineStyle: { color: '#eee8de' } } },
    series: [{ name: 'AI 请求', type: 'bar', barWidth: 24, data: aiStats.value.map((i) => i.requests) }]
  })
}

async function toggleUser(user: any) {
  const next = user.status === 0 ? 1 : 0
  if (!confirm(next === 0 ? `确认禁用 ${user.mail}？` : `确认启用 ${user.mail}？`)) return
  try {
    await http.put('/user/v1/admin/users/status', { userId: user.id, status: next, reason: '管理员后台操作' })
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

async function toggleProduct(product: any) {
  await http.put(`/product/v1/status/${product.id}`, null, { params: { status: product.status === 1 ? 0 : 1 } })
  await loadAll()
}

async function uploadImage(event: Event) {
  const file = (event.target as HTMLInputElement).files?.[0]
  if (!file) return
  const data = new FormData()
  data.append('file', file)
  try {
    const result = await http.post('/product/v1/admin/upload', data, {
      headers: { 'Content-Type': 'multipart/form-data' }
    }) as unknown as any
    productForm.mainImg = result.url
    notice.value = '图片上传成功'
  } catch (e) { error.value = errorMessage(e) }
}

async function createProduct() {
  try {
    await http.post('/product/v1/save', {
      name: productForm.name,
      categoryId: Number(productForm.categoryId),
      brandId: Number(productForm.brandId) || null,
      subtitle: productForm.subtitle,
      mainImg: productForm.mainImg,
      images: productForm.mainImg ? [productForm.mainImg] : [],
      detail: productForm.detail,
      price: Number(productForm.skuPrice || productForm.price),
      originalPrice: Number(productForm.originalPrice || productForm.skuPrice || productForm.price),
      status: productForm.status,
      skus: [{
        skuCode: productForm.skuCode,
        price: Number(productForm.skuPrice),
        stock: Number(productForm.skuStock),
        specs: { 规格: '默认' },
        img: productForm.mainImg
      }]
    })
    notice.value = '商品已创建'
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

async function ship(order: any) {
  const shippingCompany = prompt('物流公司', '顺丰速运')
  if (!shippingCompany) return
  const trackingNo = prompt('物流单号')
  if (!trackingNo) return
  try {
    await http.put('/order/v1/admin/ship', { orderNo: order.order_no || order.orderNo, shippingCompany, trackingNo })
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

async function auditSale(sale: any, approved: boolean) {
  const reason = approved ? '' : prompt('拒绝原因') || ''
  if (!approved && !reason) return
  try {
    await http.put(`/order/v1/admin/after-sales/${sale.afterSaleNo}/audit`, null, {
      params: { approved, reason: reason || undefined }
    })
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

async function markRefunded(sale: any) {
  try {
    await http.put(`/order/v1/admin/after-sales/${sale.afterSaleNo}/refunded`)
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

async function createCoupon() {
  try {
    await http.post('/coupon/v1/admin/create', {
      ...couponForm,
      thresholdAmount: Number(couponForm.thresholdAmount),
      discountAmount: couponForm.type === 'FULL_REDUCTION' ? Number(couponForm.discountAmount) : null,
      discountRate: couponForm.type === 'DISCOUNT' ? Number(couponForm.discountRate) : null,
      productIds: couponForm.productIds ? couponForm.productIds.split(',').map(Number) : []
    })
    notice.value = '优惠券已创建，默认待发布'
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

async function publishCoupon(id: number) {
  await http.put(`/coupon/v1/admin/${id}/publish`, null, { params: { enabled: true } })
  notice.value = '优惠券已发布'
  await loadAll()
}

async function createSeckill() {
  try {
    const id = await http.post('/seckill/v1/admin/activities', {
      ...seckillForm,
      productId: Number(seckillForm.productId),
      skuId: Number(seckillForm.skuId),
      seckillPrice: Number(seckillForm.seckillPrice),
      totalStock: Number(seckillForm.totalStock),
      perUserLimit: Number(seckillForm.perUserLimit)
    }) as unknown as number
    await http.put(`/seckill/v1/admin/activities/${id}/preheat`)
    notice.value = '秒杀活动已创建并预热'
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

async function offlineSeckill(id: number) {
  await http.put(`/seckill/v1/admin/activities/${id}/offline`)
  await loadAll()
}

onMounted(loadAll)

async function selectTab(nextTab: typeof tab.value) {
  tab.value = nextTab
  await loadAll()
}
</script>

<template>
  <div class="page-heading">
    <div><span class="eyebrow">OPERATIONS CONSOLE</span><h1>管理后台</h1><p>所有关键操作由后端管理员权限再次校验，并写入审计记录。</p></div>
    <button class="ghost-button" @click="loadAll">刷新数据</button>
  </div>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <p v-if="notice" class="success-banner">{{ notice }}</p>
  <div class="tabs"><button v-for="item in tabs" :key="item" :class="{ active: tab === item }" @click="selectTab(item)">{{ item }}</button></div>

  <template v-if="tab === '概览'">
    <div class="admin-grid">
      <div class="stat-card"><span>订单总量</span><strong>{{ stats.totalOrders || 0 }}</strong></div>
      <div class="stat-card"><span>有效支付订单</span><strong>{{ stats.paidOrders || 0 }}</strong></div>
      <div class="stat-card"><span>销售额</span><strong>{{ money(stats.revenue) }}</strong></div>
      <div class="stat-card"><span>今日订单</span><strong>{{ stats.todayOrders || 0 }}</strong></div>
    </div>
    <div class="admin-forms">
      <section class="panel"><h2>近 7 天 AI 使用量</h2><div ref="chartEl" class="chart"></div></section>
      <section class="panel"><h2>低库存提醒</h2><div class="table-wrap"><table class="data-table"><thead><tr><th>商品</th><th>SKU</th><th>库存</th></tr></thead><tbody>
        <tr v-for="item in lowStock" :key="item.skuId"><td>{{ item.name }}</td><td>{{ item.skuCode }}</td><td><span class="status-badge danger">{{ item.stock }}</span></td></tr>
      </tbody></table></div></section>
    </div>
  </template>

  <template v-else-if="tab === '商品'">
    <section class="panel">
      <h2>新增商品</h2>
      <form class="form-grid" @submit.prevent="createProduct">
        <label class="field"><span>商品名称</span><input v-model="productForm.name" required /></label>
        <label class="field"><span>分类</span><select v-model="productForm.categoryId" required><option value="">选择</option><option v-for="item in categories" :key="item.id" :value="item.id">{{ item.name }}</option></select></label>
        <label class="field"><span>品牌</span><select v-model="productForm.brandId"><option value="">选择</option><option v-for="item in brands" :key="item.id" :value="item.id">{{ item.name }}</option></select></label>
        <label class="field"><span>卖点</span><input v-model="productForm.subtitle" /></label>
        <label class="field"><span>价格</span><input v-model="productForm.price" type="number" min="0" required /></label>
        <label class="field"><span>划线价</span><input v-model="productForm.originalPrice" type="number" min="0" /></label>
        <label class="field"><span>SKU 编码</span><input v-model="productForm.skuCode" required /></label>
        <label class="field"><span>SKU 售价</span><input v-model="productForm.skuPrice" type="number" min="0" required /></label>
        <label class="field"><span>SKU 库存</span><input v-model="productForm.skuStock" type="number" min="0" required /></label>
        <label class="field"><span>商品主图</span><div style="display:flex;gap:8px"><input v-model="productForm.mainImg" style="flex:1" /><button type="button" class="ghost-button small" @click="uploadInput?.click()">上传</button></div></label>
        <input ref="uploadInput" type="file" accept="image/jpeg,image/png,image/webp" hidden @change="uploadImage" />
        <label class="field full"><span>详情</span><textarea v-model="productForm.detail" rows="4"></textarea></label>
        <button class="primary-button">创建商品</button>
      </form>
    </section>
    <section class="panel"><h2>商品与 SKU</h2><div class="table-wrap"><table class="data-table"><thead><tr><th>商品</th><th>价格</th><th>库存</th><th>状态</th><th>操作</th></tr></thead><tbody>
      <tr v-for="item in products" :key="item.id"><td>{{ item.name }}</td><td>{{ money(item.price) }}</td><td>{{ item.stock }}</td><td>{{ item.status ? '上架' : '下架' }}</td>
        <td><button class="ghost-button small" @click="toggleProduct(item)">{{ item.status ? '下架' : '上架' }}</button></td></tr>
    </tbody></table></div></section>
  </template>

  <section v-else-if="tab === '订单'" class="panel">
    <h2>订单查询与发货</h2>
    <div class="table-wrap"><table class="data-table"><thead><tr><th>订单号</th><th>用户</th><th>金额</th><th>状态</th><th>创建时间</th><th>操作</th></tr></thead><tbody>
      <tr v-for="item in orders" :key="item.order_no"><td>{{ item.order_no }}</td><td>{{ item.user_name }}</td><td>{{ money(item.pay_amount) }}</td><td>{{ orderStatus(item.status) }}</td><td>{{ dateTime(item.create_time) }}</td>
        <td><button v-if="item.status === 1" class="primary-button small" @click="ship(item)">发货</button></td></tr>
    </tbody></table></div>
  </section>

  <section v-else-if="tab === '售后'" class="panel">
    <h2>售后审核与退款</h2>
    <div class="table-wrap"><table class="data-table"><thead><tr><th>售后单</th><th>订单</th><th>金额</th><th>状态</th><th>原因</th><th>操作</th></tr></thead><tbody>
      <tr v-for="item in afterSales" :key="item.afterSaleNo"><td>{{ item.afterSaleNo }}</td><td>{{ item.orderNo }}</td><td>{{ money(item.refundAmount) }}</td><td>{{ ['待审核','已通过','已拒绝','已退款'][item.status] }}</td><td>{{ item.reason }}</td>
        <td class="table-actions"><button v-if="item.status===0" class="primary-button small" @click="auditSale(item,true)">通过</button><button v-if="item.status===0" class="danger-button small" @click="auditSale(item,false)">拒绝</button><button v-if="item.status===1" class="primary-button small" @click="markRefunded(item)">执行退款</button></td></tr>
    </tbody></table></div>
  </section>

  <section v-else-if="tab === '用户'" class="panel">
    <h2>用户状态</h2>
    <div class="table-wrap"><table class="data-table"><thead><tr><th>用户</th><th>邮箱</th><th>角色</th><th>状态</th><th>操作</th></tr></thead><tbody>
      <tr v-for="item in users" :key="item.id"><td>{{ item.name }}</td><td>{{ item.mail }}</td><td>{{ item.role ? '管理员' : '会员' }}</td><td>{{ item.status ? '正常' : '已禁用' }}</td><td><button class="ghost-button small" @click="toggleUser(item)">{{ item.status ? '禁用' : '启用' }}</button></td></tr>
    </tbody></table></div>
  </section>

  <template v-else-if="tab === '优惠券'">
    <section class="panel"><h2>创建优惠券</h2><form class="form-grid" @submit.prevent="createCoupon">
      <label class="field"><span>名称</span><input v-model="couponForm.name" required /></label>
      <label class="field"><span>类型</span><select v-model="couponForm.type"><option value="FULL_REDUCTION">满减券</option><option value="DISCOUNT">折扣券</option></select></label>
      <label class="field"><span>使用门槛</span><input v-model="couponForm.thresholdAmount" type="number" min="0" /></label>
      <label class="field"><span>满减金额</span><input v-model="couponForm.discountAmount" type="number" min="0" /></label>
      <label class="field"><span>折扣率（0-100）</span><input v-model="couponForm.discountRate" type="number" min="1" max="99" /></label>
      <label class="field"><span>总量</span><input v-model="couponForm.totalQuantity" type="number" min="1" /></label>
      <label class="field"><span>每人限领</span><input v-model="couponForm.perUserLimit" type="number" min="1" /></label>
      <label class="field"><span>商品范围 ID（逗号分隔）</span><input v-model="couponForm.productIds" /></label>
      <label class="field"><span>开始时间</span><input v-model="couponForm.startTime" type="datetime-local" required /></label>
      <label class="field"><span>结束时间</span><input v-model="couponForm.endTime" type="datetime-local" required /></label>
      <button class="primary-button">创建优惠券</button>
    </form></section>
    <section class="panel"><h2>优惠券模板</h2><div class="table-wrap"><table class="data-table"><thead><tr><th>名称</th><th>类型</th><th>已领/总量</th><th>结束时间</th><th>状态</th><th>操作</th></tr></thead><tbody>
      <tr v-for="item in coupons" :key="item.id"><td>{{ item.name }}</td><td>{{ item.type }}</td><td>{{ item.claimedQuantity }}/{{ item.totalQuantity }}</td><td>{{ dateTime(item.endTime) }}</td><td>{{ item.status ? '已发布' : '待发布' }}</td><td><button v-if="!item.status" class="primary-button small" @click="publishCoupon(item.id)">发布</button><span v-else>已发布</span></td></tr>
    </tbody></table></div></section>
  </template>

  <template v-else>
    <section class="panel"><h2>创建并预热秒杀</h2><form class="form-grid" @submit.prevent="createSeckill">
      <label class="field full"><span>活动标题</span><input v-model="seckillForm.title" required /></label>
      <label class="field"><span>商品 ID</span><input v-model="seckillForm.productId" type="number" required /></label>
      <label class="field"><span>SKU ID</span><input v-model="seckillForm.skuId" type="number" required /></label>
      <label class="field"><span>秒杀价</span><input v-model="seckillForm.seckillPrice" type="number" min="0.01" required /></label>
      <label class="field"><span>库存</span><input v-model="seckillForm.totalStock" type="number" min="1" required /></label>
      <label class="field"><span>开始时间</span><input v-model="seckillForm.startTime" type="datetime-local" required /></label>
      <label class="field"><span>结束时间</span><input v-model="seckillForm.endTime" type="datetime-local" required /></label>
      <button class="primary-button">创建并预热</button>
    </form></section>
    <section class="panel"><h2>进行中的活动</h2><div class="table-wrap"><table class="data-table"><thead><tr><th>活动</th><th>商品</th><th>库存</th><th>时间</th><th>操作</th></tr></thead><tbody>
      <tr v-for="item in seckill" :key="item.id"><td>{{ item.title }}</td><td>{{ item.productId }}</td><td>{{ item.availableStock }}/{{ item.totalStock }}</td><td>{{ dateTime(item.startTime) }}</td><td><button class="danger-button small" @click="offlineSeckill(item.id)">下架</button></td></tr>
    </tbody></table></div></section>
  </template>
</template>
