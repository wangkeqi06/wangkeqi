<script setup lang="ts">
import { onMounted, ref } from 'vue'
import ProductCard from '../components/ProductCard.vue'
import { http } from '../api/http'
import { useUiStore } from '../stores/ui'

const ui = useUiStore()
const products = ref<any[]>([])
const totalProducts = ref(0)
const categories = ref<any[]>([])
const brands = ref<any[]>([])
const activeCategory = ref<number | null>(null)
const loading = ref(true)
const error = ref('')

async function loadProducts() {
  loading.value = true
  const data = await http.get('/product/v1/list', {
    params: { pageNum: 1, pageSize: 8, categoryId: activeCategory.value, sort: 'sales_desc' }
  }) as unknown as any
  products.value = data.records || []
  totalProducts.value = data.total || products.value.length
  loading.value = false
}

async function chooseCategory(id: number | null) {
  activeCategory.value = id
  await loadProducts()
}

onMounted(async () => {
  try {
    const [categoryData, brandData] = await Promise.all([
      http.get('/product/v1/category/tree') as unknown as Promise<any>,
      http.get('/product/v1/brands') as unknown as Promise<any>
    ])
    categories.value = categoryData || []
    brands.value = brandData || []
    await loadProducts()
  } catch {
    error.value = '商城服务暂未连接，请先启动 Gateway 与商品服务。'
    loading.value = false
  }
})
</script>

<template>
  <section class="hero">
    <div class="hero-copy">
      <RouterLink to="/seckill" class="text-button">FLASH SALE · 限时秒杀 →</RouterLink>
      <span class="eyebrow">CURATED FOR EVERYDAY</span>
      <h1>好物有序，<br />生活有光。</h1>
      <p>麒麟商城以克制而清晰的方式，连接真实品牌、可靠履约与每一次值得的购买。</p>
      <div class="hero-actions">
        <RouterLink to="/products" class="primary-button">开始选购</RouterLink>
        <button class="secondary-button" @click="ui.openAi()">让 AI 帮我选</button>
      </div>
    </div>
    <div class="hero-art">
      <img :src="'/assets/products/real/iphone16pro.jpg'" alt="Apple iPhone 16 Pro" />
      <div class="hero-stat">
        <strong>{{ totalProducts }}+</strong>
        <span>真实品牌精选商品</span>
      </div>
    </div>
  </section>

  <p v-if="error" class="error-banner">{{ error }}</p>
  <section>
    <div class="section-heading">
      <div>
        <span class="eyebrow">EXPLORE</span>
        <h2>按生活场景探索</h2>
      </div>
      <RouterLink to="/products" class="text-button">查看全部 →</RouterLink>
    </div>
    <div class="category-strip">
      <button :class="{ active: activeCategory === null }" @click="chooseCategory(null)">全部精选</button>
      <button v-for="category in categories" :key="category.id" :class="{ active: activeCategory === category.id }"
        @click="chooseCategory(category.id)">
        {{ category.name }}
      </button>
    </div>
    <div v-if="loading" class="loading">正在整理本期精选…</div>
    <div v-else class="product-grid">
      <ProductCard v-for="product in products" :key="product.id" :product="product" />
    </div>
  </section>

  <section class="panel" style="margin-top: 58px">
    <div class="page-heading" style="margin: 0">
      <div>
        <span class="eyebrow">BRANDS WE TRUST</span>
        <h2>被反复选择的品牌</h2>
      </div>
      <RouterLink to="/products" class="ghost-button">浏览品牌商品</RouterLink>
    </div>
    <div class="category-strip">
      <span v-for="brand in brands.slice(0, 18)" :key="brand.id" class="filter-chip">{{ brand.name }}</span>
    </div>
  </section>
</template>
