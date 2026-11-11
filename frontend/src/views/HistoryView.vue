<script setup lang="ts">
import { onMounted, ref } from 'vue'
import ProductCard from '../components/ProductCard.vue'
import EmptyState from '../components/EmptyState.vue'
import { errorMessage, http } from '../api/http'

const products = ref<any[]>([])
const error = ref('')
async function load() {
  try { products.value = await http.get('/product/v1/history') as unknown as any[] } catch (e) { error.value = errorMessage(e) }
}
async function clear() {
  await http.delete('/product/v1/history')
  products.value = []
}
onMounted(load)
</script>

<template>
  <div class="page-heading">
    <div><span class="eyebrow">RECENTLY VIEWED</span><h1>浏览历史</h1><p>只保留当前登录用户自己的浏览足迹。</p></div>
    <button v-if="products.length" class="text-button" @click="clear">清空历史</button>
  </div>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <div v-if="products.length" class="product-grid">
    <ProductCard v-for="product in products" :key="product.id" :product="product" />
  </div>
  <EmptyState v-else title="暂无浏览记录" description="看过的商品会按时间出现在这里。" />
</template>
