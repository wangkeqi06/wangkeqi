<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import * as echarts from 'echarts/core'
import { BarChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { errorMessage, http } from '../api/http'
import { useAuthStore } from '../stores/auth'
import { dateTime, money, orderStatus } from '../utils/format'

const auth = useAuthStore()
const allTabs = ['概览', '分类', '商品', '订单', '售后', '用户', '优惠券', '秒杀']
const operatorTabs = ['订单', '售后']
const tabs = computed(() => auth.user?.role === 2 ? operatorTabs : allTabs)
const tab = ref('概览')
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
const skuRows = ref<any[]>([])
const chartEl = ref<HTMLElement | null>(null)
const uploadInput = ref<HTMLInputElement | null>(null)

echarts.use([BarChart, GridComponent, TooltipComponent, CanvasRenderer])

const productForm = reactive<any>({
  id: null, name: '', categoryId: '', brandId: '', subtitle: '', mainImg: '', detail: '',
  price: '', originalPrice: '', status: 1
})
const categoryForm = reactive<any>({
  id: null, parentId: 0, name: '', sort: 0, icon: '', status: 1
})
const couponForm = reactive<any>({
  name: '', type: 'FULL_REDUCTION', thresholdAmount: 100, discountAmount: 20,
  discountRate: 90, scopeType: 'ALL', categoryId: '', productIds: '',
  startTime: '', endTime: '', totalQuantity: 100, perUserLimit: 1
})
const seckillForm = reactive<any>({
  title: '', productId: '', skuId: '', seckillPrice: '', totalStock: 20,
  perUserLimit: 1, startTime: '', endTime: ''
})

const roleLabels: Record<number, string> = { 0: '会员', 1: '管理员', 2: '运营/客服' }
const saleStatus: Record<number, string> = {
  0: '待审核', 1: '待退款', 2: '已拒绝', 3: '已退款', 4: '退货中', 5: '已退货入库'
}
const categoryOptions = computed(() => {
  const result: any[] = []
  const walk = (rows: any[], prefix = '') => {
    for (const row of rows || []) {
      result.push({ ...row, label: `${prefix}${row.name}` })
      walk(row.children || [], `${prefix}— `)
    }
  }
  walk(categories.value)
  return result
})

function blankSku() {
  return { id: null, skuCode: '', price: '', stock: '', sales: 0, specs: { 规格: '默认' }, img: '' }
}

function resetProductForm() {
  Object.assign(productForm, {
    id: null, name: '', categoryId: '', brandId: '', subtitle: '', mainImg: '', detail: '',
    price: '', originalPrice: '', status: 1
  })
  skuRows.value = [blankSku()]
}

function resetCategoryForm() {
  Object.assign(categoryForm, { id: null, parentId: 0, name: '', sort: 0, icon: '', status: 1 })
}

async function loadAll() {
  error.value = ''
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
    results[index].status === 'fulfilled'
      ? (results[index] as PromiseFulfilledResult<any>).value ?? fallback
      : fallback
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
}

function renderChart() {
  if (!chartEl.value || !aiStats.value.length) return
  const chart = echarts.init(chartEl.value)
  chart.setOption({
    color: ['#30463f'],
    grid: { left: 45, right: 20, top: 30, bottom: 40 },
    tooltip: { trigger: 'axis' },
    xAxis: {
      type: 'category',
      data: aiStats.value.map((item) => item.day),
      axisLine: { lineStyle: { color: '#ddd7cc' } }
    },
    yAxis: { type: 'value', splitLine: { lineStyle: { color: '#eee8de' } } },
    series: [{ name: 'AI 请求', type: 'bar', barWidth: 24, data: aiStats.value.map((item) => item.requests) }]
  })
}

async function selectTab(next: string) {
  tab.value = next
  await loadAll()
}

async function toggleUser(user: any) {
  const next = user.status === 0 ? 1 : 0
  if (!confirm(`${next === 0 ? '禁用' : '启用'} ${user.mail}？`)) return
  try {
    await http.put('/user/v1/admin/users/status', {
      userId: user.id, status: next, reason: '管理后台操作'
    })
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

async function updateRole(user: any) {
  try {
    await http.put('/user/v1/admin/users/role', {
      userId: user.id, role: Number(user.role), reason: '管理后台调整角色'
    })
    notice.value = `${user.mail} 的角色已更新`
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

function editCategory(category: any) {
  Object.assign(categoryForm, {
    id: category.id,
    parentId: category.parentId || 0,
    name: category.name,
    sort: category.sort || 0,
    icon: category.icon || '',
    status: category.status ?? 1
  })
}

async function saveCategory() {
  error.value = ''
  try {
    const body = {
      ...categoryForm,
      parentId: Number(categoryForm.parentId || 0),
      sort: Number(categoryForm.sort || 0),
      status: Number(categoryForm.status)
    }
    if (categoryForm.id) {
      await http.put('/product/v1/category/update', body)
      notice.value = '分类已更新'
    } else {
      await http.post('/product/v1/category/save', body)
      notice.value = '分类已创建'
    }
    resetCategoryForm()
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

async function deleteCategory(category: any) {
  if (!confirm(`删除分类“${category.name}”？有子分类或被商品使用时后端会拒绝。`)) return
  try {
    await http.delete(`/product/v1/category/delete/${category.id}`)
    notice.value = '分类已删除'
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

function editProduct(product: any) {
  http.get(`/product/v1/admin/detail/${product.id}`).then((detail: any) => {
    Object.assign(productForm, {
      id: detail.id,
      name: detail.name,
      categoryId: detail.categoryId,
      brandId: detail.brandId || '',
      subtitle: detail.subtitle || '',
      mainImg: detail.mainImg || '',
      detail: detail.detail || '',
      price: detail.price,
      originalPrice: detail.originalPrice || '',
      status: detail.status
    })
    skuRows.value = (detail.skus || []).map((sku: any) => ({
      id: sku.id,
      skuCode: sku.skuCode || '',
      price: sku.price,
      stock: sku.stock,
      sales: sku.sales || 0,
      specs: sku.specs || { 规格: '默认' },
      img: sku.img || ''
    }))
    tab.value = '商品'
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }).catch((e) => { error.value = errorMessage(e) })
}

async function saveProduct() {
  error.value = ''
  try {
    const body = {
      id: productForm.id || undefined,
      name: productForm.name,
      categoryId: Number(productForm.categoryId),
      brandId: Number(productForm.brandId) || null,
      subtitle: productForm.subtitle,
      mainImg: productForm.mainImg,
      images: productForm.mainImg ? [productForm.mainImg] : [],
      detail: productForm.detail,
      price: Number(productForm.price || skuRows.value[0]?.price || 0),
      originalPrice: Number(productForm.originalPrice || productForm.price || 0),
      status: Number(productForm.status),
      skus: skuRows.value.map((sku) => ({
        id: sku.id || undefined,
        skuCode: sku.skuCode,
        price: Number(sku.price),
        stock: Number(sku.stock),
        sales: Number(sku.sales || 0),
        specs: sku.specs || { 规格: '默认' },
        img: sku.img || productForm.mainImg
      }))
    }
    if (productForm.id) {
      await http.put('/product/v1/update', body)
      notice.value = '商品和 SKU 已更新'
    } else {
      await http.post('/product/v1/save', body)
      notice.value = '商品已创建'
    }
    resetProductForm()
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

async function toggleProduct(product: any) {
  try {
    await http.put(`/product/v1/status/${product.id}`, null, {
      params: { status: product.status === 1 ? 0 : 1 }
    })
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

async function uploadImage(event: Event) {
  const file = (event.target as HTMLInputElement).files?.[0]
  if (!file) return
  const data = new FormData()
  data.append('file', file)
  try {
    const result = await http.post('/product/v1/admin/upload', data, {
      headers: { 'Content-Type': 'multipart/form-data' }
    }) as any
    productForm.mainImg = result.url
    notice.value = '图片上传成功'
  } catch (e) { error.value = errorMessage(e) }
}

async function ship(order: any) {
  const shippingCompany = prompt('物流公司', '顺丰速运')
  if (!shippingCompany) return
  const trackingNo = prompt('物流单号')
  if (!trackingNo) return
  try {
    await http.put('/order/v1/admin/ship', {
      orderNo: order.order_no || order.orderNo, shippingCompany, trackingNo
    })
    notice.value = '订单已发货'
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

async function addLogistics(order: any) {
  const description = prompt('物流状态，例如：运输中、到达分拨中心、派送中、已签收')
  if (!description) return
  const location = prompt('所在地点，可留空') || ''
  try {
    await http.post('/order/v1/admin/logistics/events', {
      orderNo: order.order_no || order.orderNo,
      description,
      location
    })
    notice.value = '物流轨迹已录入'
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

async function returnReceived(sale: any) {
  if (!confirm(`确认已签收退货并入库：${sale.afterSaleNo}？`)) return
  try {
    await http.put(`/order/v1/admin/after-sales/${sale.afterSaleNo}/return-received`)
    notice.value = '退货已签收入库'
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

async function markRefunded(sale: any) {
  try {
    await http.put(`/order/v1/admin/after-sales/${sale.afterSaleNo}/refunded`)
    notice.value = '退款已执行'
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
      categoryId: couponForm.scopeType === 'CATEGORY' ? Number(couponForm.categoryId) : null,
      productIds: couponForm.scopeType === 'PRODUCT' && couponForm.productIds
        ? couponForm.productIds.split(',').map(Number)
        : []
    })
    notice.value = '优惠券已创建，默认待发布'
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

async function publishCoupon(id: number) {
  try {
    await http.put(`/coupon/v1/admin/${id}/publish`, null, { params: { enabled: true } })
    notice.value = '优惠券已发布'
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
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
  try {
    await http.put(`/seckill/v1/admin/activities/${id}/offline`)
    await loadAll()
  } catch (e) { error.value = errorMessage(e) }
}

onMounted(async () => {
  resetProductForm()
  resetCategoryForm()
  await auth.fetchInfo()
  if (auth.user?.role === 2) tab.value = '订单'
  await loadAll()
})
</script>

<template>
  <div class="page-heading">
    <div>
      <span class="eyebrow">OPERATIONS CONSOLE</span>
      <h1>管理后台</h1>
      <p>分类、商品、库存、订单、物流和售后入口统一由后端权限与状态条件校验。</p>
    </div>
    <button class="ghost-button" @click="loadAll">刷新数据</button>
  </div>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <p v-if="notice" class="success-banner">{{ notice }}</p>
  <div class="tabs">
    <button v-for="item in tabs" :key="item" :class="{ active: tab === item }" @click="selectTab(item)">
      {{ item }}
    </button>
  </div>

  <template v-if="tab === '概览'">
    <div class="admin-grid">
      <div class="stat-card"><span>订单总量</span><strong>{{ stats.totalOrders || 0 }}</strong></div>
      <div class="stat-card"><span>有效支付订单</span><strong>{{ stats.paidOrders || 0 }}</strong></div>
      <div class="stat-card"><span>销售额</span><strong>{{ money(stats.revenue) }}</strong></div>
      <div class="stat-card"><span>今日订单</span><strong>{{ stats.todayOrders || 0 }}</strong></div>
    </div>
    <div class="admin-forms">
      <section class="panel"><h2>近 7 天 AI 使用量</h2><div ref="chartEl" class="chart"></div></section>
      <section class="panel"><h2>低库存提醒</h2><div class="table-wrap"><table class="data-table">
        <thead><tr><th>商品</th><th>SKU</th><th>库存</th></tr></thead>
        <tbody><tr v-for="item in lowStock" :key="item.skuId"><td>{{ item.name }}</td><td>{{ item.skuCode }}</td><td><span class="status-badge danger">{{ item.stock }}</span></td></tr></tbody>
      </table></div></section>
    </div>
  </template>

  <template v-else-if="tab === '分类'">
    <section class="panel">
      <h2>{{ categoryForm.id ? '编辑分类' : '新增分类' }}</h2>
      <form class="form-grid" @submit.prevent="saveCategory">
        <label class="field"><span>分类名称</span><input v-model="categoryForm.name" maxlength="64" required /></label>
        <label class="field"><span>上级分类</span><select v-model.number="categoryForm.parentId"><option :value="0">一级分类</option><option v-for="item in categoryOptions.filter(i => i.id !== categoryForm.id)" :key="item.id" :value="item.id">{{ item.label }}</option></select></label>
        <label class="field"><span>排序</span><input v-model.number="categoryForm.sort" type="number" min="0" /></label>
        <label class="field"><span>状态</span><select v-model.number="categoryForm.status"><option :value="1">启用</option><option :value="0">停用</option></select></label>
        <label class="field full"><span>图标 URL</span><input v-model="categoryForm.icon" /></label>
        <div class="table-actions full"><button class="primary-button">{{ categoryForm.id ? '保存分类' : '创建分类' }}</button><button v-if="categoryForm.id" type="button" class="ghost-button" @click="resetCategoryForm">取消编辑</button></div>
      </form>
    </section>
    <section class="panel"><h2>分类列表</h2><div class="table-wrap"><table class="data-table">
      <thead><tr><th>分类</th><th>排序</th><th>状态</th><th>操作</th></tr></thead>
      <tbody><tr v-for="item in categoryOptions" :key="item.id"><td>{{ item.label }}</td><td>{{ item.sort }}</td><td>{{ item.status ? '启用' : '停用' }}</td><td class="table-actions"><button class="ghost-button small" @click="editCategory(item)">编辑</button><button class="danger-button small" @click="deleteCategory(item)">删除</button></td></tr></tbody>
    </table></div></section>
  </template>

  <template v-else-if="tab === '商品'">
    <section class="panel">
      <h2>{{ productForm.id ? '编辑商品与 SKU' : '新增商品与 SKU' }}</h2>
      <form class="form-grid" @submit.prevent="saveProduct">
        <label class="field"><span>商品名称</span><input v-model="productForm.name" required /></label>
        <label class="field"><span>分类</span><select v-model="productForm.categoryId" required><option value="">选择</option><option v-for="item in categoryOptions" :key="item.id" :value="item.id">{{ item.label }}</option></select></label>
        <label class="field"><span>品牌</span><select v-model="productForm.brandId"><option value="">选择</option><option v-for="item in brands" :key="item.id" :value="item.id">{{ item.name }}</option></select></label>
        <label class="field"><span>卖点</span><input v-model="productForm.subtitle" /></label>
        <label class="field"><span>展示价</span><input v-model="productForm.price" type="number" min="0" required /></label>
        <label class="field"><span>划线价</span><input v-model="productForm.originalPrice" type="number" min="0" /></label>
        <label class="field"><span>状态</span><select v-model.number="productForm.status"><option :value="1">上架</option><option :value="0">下架</option></select></label>
        <label class="field"><span>商品主图</span><div style="display:flex;gap:8px"><input v-model="productForm.mainImg" style="flex:1" /><button type="button" class="ghost-button small" @click="uploadInput?.click()">上传</button></div></label>
        <input ref="uploadInput" type="file" accept="image/jpeg,image/png,image/webp" hidden @change="uploadImage" />
        <label class="field full"><span>详情</span><textarea v-model="productForm.detail" rows="4"></textarea></label>
        <div class="full">
          <div class="section-heading"><h3>SKU 与库存</h3><button type="button" class="ghost-button small" @click="skuRows.push(blankSku())">新增 SKU</button></div>
          <div class="table-wrap"><table class="data-table"><thead><tr><th>SKU 编码</th><th>价格</th><th>库存</th><th>销量</th><th>操作</th></tr></thead><tbody>
            <tr v-for="(sku, index) in skuRows" :key="sku.id || index"><td><input v-model="sku.skuCode" required /></td><td><input v-model.number="sku.price" type="number" min="0" step="0.01" required /></td><td><input v-model.number="sku.stock" type="number" min="0" required /></td><td><input v-model.number="sku.sales" type="number" min="0" /></td><td><button type="button" class="danger-button small" :disabled="skuRows.length === 1" @click="skuRows.splice(index, 1)">删除</button></td></tr>
          </tbody></table></div>
        </div>
        <div class="table-actions full"><button class="primary-button">{{ productForm.id ? '保存商品' : '创建商品' }}</button><button v-if="productForm.id" type="button" class="ghost-button" @click="resetProductForm">取消编辑</button></div>
      </form>
    </section>
    <section class="panel"><h2>商品与 SKU</h2><div class="table-wrap"><table class="data-table">
      <thead><tr><th>商品</th><th>价格</th><th>库存</th><th>状态</th><th>操作</th></tr></thead>
      <tbody><tr v-for="item in products" :key="item.id"><td>{{ item.name }}</td><td>{{ money(item.price) }}</td><td>{{ item.stock }}</td><td>{{ item.status ? '上架' : '下架' }}</td><td class="table-actions"><button class="ghost-button small" @click="editProduct(item)">编辑</button><button class="ghost-button small" @click="toggleProduct(item)">{{ item.status ? '下架' : '上架' }}</button></td></tr></tbody>
    </table></div></section>
  </template>

  <section v-else-if="tab === '订单'" class="panel">
    <h2>订单查询、发货与物流轨迹</h2>
    <div class="table-wrap"><table class="data-table">
      <thead><tr><th>订单号</th><th>用户</th><th>金额</th><th>状态</th><th>物流</th><th>创建时间</th><th>操作</th></tr></thead>
      <tbody><tr v-for="item in orders" :key="item.order_no"><td>{{ item.order_no }}</td><td>{{ item.user_name }}</td><td>{{ money(item.pay_amount) }}</td><td>{{ orderStatus(item.status) }}</td><td>{{ item.tracking_no ? `${item.shipping_company} ${item.tracking_no}` : '--' }}</td><td>{{ dateTime(item.create_time) }}</td><td class="table-actions"><button v-if="item.status === 1" class="primary-button small" @click="ship(item)">发货</button><button v-if="item.shipped_time" class="ghost-button small" @click="addLogistics(item)">录入物流</button></td></tr></tbody>
    </table></div>
  </section>

  <section v-else-if="tab === '售后'" class="panel">
    <h2>售后审核、退货入库与退款</h2>
    <div class="table-wrap"><table class="data-table">
      <thead><tr><th>售后单</th><th>类型</th><th>订单</th><th>金额</th><th>状态</th><th>退货运单</th><th>操作</th></tr></thead>
      <tbody><tr v-for="item in afterSales" :key="item.afterSaleNo"><td>{{ item.afterSaleNo }}</td><td>{{ item.type === 'RETURN' ? '退货退款' : '仅退款' }}</td><td>{{ item.orderNo }}</td><td>{{ money(item.refundAmount) }}</td><td>{{ saleStatus[item.status] || item.status }}</td><td>{{ item.returnShippingCompany ? `${item.returnShippingCompany} ${item.returnTrackingNo}` : '--' }}</td><td class="table-actions"><button v-if="item.status === 0" class="primary-button small" @click="auditSale(item, true)">通过</button><button v-if="item.status === 0" class="danger-button small" @click="auditSale(item, false)">拒绝</button><button v-if="item.status === 4" class="primary-button small" @click="returnReceived(item)">确认退货入库</button><button v-if="item.status === 1 || item.status === 5" class="primary-button small" @click="markRefunded(item)">执行退款</button></td></tr></tbody>
    </table></div>
  </section>

  <section v-else-if="tab === '用户'" class="panel">
    <h2>会员与基础角色</h2>
    <div class="table-wrap"><table class="data-table">
      <thead><tr><th>用户</th><th>邮箱</th><th>角色</th><th>状态</th><th>操作</th></tr></thead>
      <tbody><tr v-for="item in users" :key="item.id"><td>{{ item.name }}</td><td>{{ item.mail }}</td><td><select v-model.number="item.role" aria-label="用户角色"><option :value="0">会员</option><option :value="1">管理员</option><option :value="2">运营/客服</option></select></td><td>{{ item.status ? '正常' : '已禁用' }}</td><td class="table-actions"><button class="ghost-button small" @click="updateRole(item)">更新角色</button><button class="ghost-button small" @click="toggleUser(item)">{{ item.status ? '禁用' : '启用' }}</button></td></tr></tbody>
    </table></div>
    <p class="field-hint">当前角色：{{ roleLabels[auth.user?.role || 0] }}。运营/客服仅能进入订单和售后。</p>
  </section>

  <template v-else-if="tab === '优惠券'">
    <section class="panel"><h2>创建优惠券</h2><form class="form-grid" @submit.prevent="createCoupon">
      <label class="field"><span>名称</span><input v-model="couponForm.name" required /></label>
      <label class="field"><span>类型</span><select v-model="couponForm.type"><option value="FULL_REDUCTION">满减券</option><option value="DISCOUNT">折扣券</option></select></label>
      <label class="field"><span>使用门槛</span><input v-model="couponForm.thresholdAmount" type="number" min="0" /></label>
      <label class="field"><span>满减金额</span><input v-model="couponForm.discountAmount" type="number" min="0" /></label>
      <label class="field"><span>折扣率（1-99）</span><input v-model="couponForm.discountRate" type="number" min="1" max="99" /></label>
      <label class="field"><span>适用范围</span><select v-model="couponForm.scopeType"><option value="ALL">全场</option><option value="CATEGORY">指定分类</option><option value="PRODUCT">指定商品</option></select></label>
      <label class="field"><span>分类 ID</span><input v-model="couponForm.categoryId" type="number" min="1" :disabled="couponForm.scopeType !== 'CATEGORY'" /></label>
      <label class="field"><span>商品 ID（逗号分隔）</span><input v-model="couponForm.productIds" :disabled="couponForm.scopeType !== 'PRODUCT'" /></label>
      <label class="field"><span>总量</span><input v-model="couponForm.totalQuantity" type="number" min="1" /></label>
      <label class="field"><span>每人限领</span><input v-model="couponForm.perUserLimit" type="number" min="1" /></label>
      <label class="field"><span>开始时间</span><input v-model="couponForm.startTime" type="datetime-local" required /></label>
      <label class="field"><span>结束时间</span><input v-model="couponForm.endTime" type="datetime-local" required /></label>
      <button class="primary-button">创建优惠券</button>
    </form></section>
    <section class="panel"><h2>优惠券模板</h2><div class="table-wrap"><table class="data-table">
      <thead><tr><th>名称</th><th>类型</th><th>范围</th><th>已领/总量</th><th>结束时间</th><th>状态</th><th>操作</th></tr></thead>
      <tbody><tr v-for="item in coupons" :key="item.id"><td>{{ item.name }}</td><td>{{ item.type }}</td><td>{{ item.scopeType === 'CATEGORY' ? `分类 ${item.categoryId}` : item.scopeType === 'PRODUCT' ? '指定商品' : '全场' }}</td><td>{{ item.claimedQuantity }}/{{ item.totalQuantity }}</td><td>{{ dateTime(item.endTime) }}</td><td>{{ item.status ? '已发布' : '待发布' }}</td><td><button v-if="!item.status" class="primary-button small" @click="publishCoupon(item.id)">发布</button></td></tr></tbody>
    </table></div></section>
  </template>

  <template v-else>
    <section class="panel"><h2>创建并预热秒杀</h2><form class="form-grid" @submit.prevent="createSeckill">
      <label class="field full"><span>活动标题</span><input v-model="seckillForm.title" required /></label>
      <label class="field"><span>商品 ID</span><input v-model="seckillForm.productId" type="number" required /></label>
      <label class="field"><span>SKU ID</span><input v-model="seckillForm.skuId" type="number" required /></label>
      <label class="field"><span>秒杀价</span><input v-model="seckillForm.seckillPrice" type="number" min="0.01" required /></label>
      <label class="field"><span>库存</span><input v-model="seckillForm.totalStock" type="number" min="1" required /></label>
      <label class="field"><span>每人限购</span><input v-model="seckillForm.perUserLimit" type="number" min="1" required /></label>
      <label class="field"><span>开始时间</span><input v-model="seckillForm.startTime" type="datetime-local" required /></label>
      <label class="field"><span>结束时间</span><input v-model="seckillForm.endTime" type="datetime-local" required /></label>
      <button class="primary-button">创建并预热</button>
    </form></section>
    <section class="panel"><h2>进行中的活动</h2><div class="table-wrap"><table class="data-table">
      <thead><tr><th>活动</th><th>商品</th><th>库存</th><th>时间</th><th>操作</th></tr></thead>
      <tbody><tr v-for="item in seckill" :key="item.id"><td>{{ item.title }}</td><td>{{ item.productId }}</td><td>{{ item.availableStock }}/{{ item.totalStock }}</td><td>{{ dateTime(item.startTime) }}</td><td><button class="danger-button small" @click="offlineSeckill(item.id)">下线</button></td></tr></tbody>
    </table></div></section>
  </template>
</template>
