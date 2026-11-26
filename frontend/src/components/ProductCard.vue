<script setup lang="ts">
import { money } from '../utils/format'

defineProps<{
  product: {
    id: number
    name: string
    subtitle?: string
    mainImg?: string
    price: number
    originalPrice?: number
    sales?: number
    stock?: number
    brandName?: string
  }
}>()
</script>

<template>
  <RouterLink :to="`/product/${product.id}`" class="product-card">
    <div class="product-visual">
      <img :src="product.mainImg || '/qilin-placeholder.svg'" :alt="product.name" decoding="async" />
      <span v-if="product.stock === 0" class="stock-flag">暂时售罄</span>
    </div>
    <div class="product-copy">
      <span class="eyebrow">{{ product.brandName || 'QiLin Selection' }}</span>
      <h3>{{ product.name }}</h3>
      <p>{{ product.subtitle }}</p>
      <div class="product-meta">
        <strong>{{ money(product.price) }}</strong>
        <span v-if="product.originalPrice" class="original">{{ money(product.originalPrice) }}</span>
        <span class="sales">已售 {{ product.sales || 0 }}</span>
      </div>
    </div>
  </RouterLink>
</template>
