<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import ProductCard from '../components/ProductCard.vue'
import EmptyState from '../components/EmptyState.vue'
import { errorMessage, http } from '../api/http'

const products = ref<any[]>([])
const brands = ref<any[]>([])
const categories = ref<any[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref('')
const query = reactive({
  keyword: '',
  categoryId: '',
  brandId: '',
  minPrice: '',
  maxPrice: '',
  inStock: false,
  sort: 'newest',
  pageNum: 1,
  pageSize: 12
})

async function search(reset = false) {
  if (reset) query.pageNum = 1
  loading.value = true
  error.value = ''
  try {
    const data = await http.get('/product/v1/list', { params: query }) as unknown as any
    products.value = data.records || []
    total.value = data.total || 0
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

function reset() {
  Object.assign(query, {
    keyword: '', categoryId: '', brandId: '', minPrice: '', maxPrice: '', inStock: false,
    sort: 'newest', pageNum: 1
  })
  search(true)
}

onMounted(async () => {
  const [categoryData, brandData] = await Promise.all([
    http.get('/product/v1/category/tree') as unknown as Promise<any>,
    http.get('/product/v1/brands') as unknown as Promise<any>
  ])
  categories.value = categoryData || []
  brands.value = brandData || []
  await search()
})
</script>

<template>
  <div class="page-heading">
    <div>
      <span class="eyebrow">THE COLLECTION</span>
      <h1>甄选商品</h1>
      <p>从数码、家居到美妆与食品，只呈现可核验的价格、规格与库存。</p>
    </div>
  </div>
  <form class="toolbar" @submit.prevent="search(true)">
    <input v-model="query.keyword" type="search" placeholder="搜索品牌或商品，例如 Mate、MacBook、咖啡" />
    <select v-model="query.categoryId">
      <option value="">全部分类</option>
      <option v-for="item in categories" :key="item.id" :value="item.id">{{ item.name }}</option>
    </select>
    <select v-model="query.brandId">
      <option value="">全部品牌</option>
      <option v-for="item in brands" :key="item.id" :value="item.id">{{ item.name }}</option>
    </select>
    <input v-model="query.minPrice" type="number" min="0" placeholder="最低价" style="width: 100px" />
    <input v-model="query.maxPrice" type="number" min="0" placeholder="最高价" style="width: 100px" />
    <label><input v-model="query.inStock" type="checkbox" /> 仅看有货</label>
    <select v-model="query.sort">
      <option value="newest">最新上架</option>
      <option value="sales_desc">销量优先</option>
      <option value="price_asc">价格从低到高</option>
      <option value="price_desc">价格从高到低</option>
    </select>
    <button class="primary-button small">筛选</button>
    <button type="button" class="ghost-button small" @click="reset">重置</button>
  </form>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <div v-if="loading" class="loading">正在检索商品…</div>
  <EmptyState v-else-if="!products.length" title="没有找到匹配商品" description="尝试放宽价格、品牌或库存条件。" />
  <div v-else class="product-grid">
    <ProductCard v-for="product in products" :key="product.id" :product="product" />
  </div>
  <div v-if="total > query.pageSize" class="pagination">
    <button class="ghost-button small" :disabled="query.pageNum <= 1" @click="query.pageNum--; search()">上一页</button>
    <span>{{ query.pageNum }} / {{ Math.ceil(total / query.pageSize) }}</span>
    <button class="ghost-button small" :disabled="query.pageNum >= Math.ceil(total / query.pageSize)" @click="query.pageNum++; search()">下一页</button>
  </div>
</template>
