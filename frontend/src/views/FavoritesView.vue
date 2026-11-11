<script setup lang="ts">
import { onMounted, ref } from 'vue'
import ProductCard from '../components/ProductCard.vue'
import EmptyState from '../components/EmptyState.vue'
import { errorMessage, http } from '../api/http'

const products = ref<any[]>([])
const error = ref('')
onMounted(async () => {
  try { products.value = await http.get('/product/v1/favorites') as unknown as any[] } catch (e) { error.value = errorMessage(e) }
})
</script>

<template>
  <div class="page-heading"><div><span class="eyebrow">SAVED ITEMS</span><h1>我的收藏</h1><p>被你留意过的商品，价格与库存会重新校验。</p></div></div>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <div v-if="products.length" class="product-grid">
    <ProductCard v-for="product in products" :key="product.id" :product="product" />
  </div>
  <EmptyState v-else title="还没有收藏" description="在商品详情页点击收藏，稍后再回来看看。">
    <RouterLink to="/products" class="primary-button small" style="margin-top:18px">发现商品</RouterLink>
  </EmptyState>
</template>
