<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { errorMessage, http } from '../api/http'
import { useAuthStore } from '../stores/auth'
import { useUiStore } from '../stores/ui'
import { money, safeMarkdown } from '../utils/format'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const ui = useUiStore()
const product = ref<any>(null)
const selectedSku = ref<any>(null)
const quantity = ref(1)
const reviews = ref<any[]>([])
const loading = ref(true)
const error = ref('')
const notice = ref('')
const safeDetail = computed(() => safeMarkdown(product.value?.detail || '暂无更多详情。'))

const activeImage = computed(() => selectedSku.value?.img || product.value?.mainImg)
const maxQuantity = computed(() => Math.max(1, selectedSku.value?.stock || 0))

async function load() {
  loading.value = true
  error.value = ''
  try {
    product.value = await http.get(`/product/v1/detail/${route.params.id}`) as unknown as any
    selectedSku.value = product.value?.skus?.find((sku: any) => sku.stock > 0) || product.value?.skus?.[0]
    const reviewData = await http.get(`/product/v1/reviews/product/${route.params.id}`, {
      params: { pageNum: 1, pageSize: 5 }
    }) as unknown as any
    reviews.value = reviewData.records || []
    if (auth.isLoggedIn) {
      http.post(`/product/v1/history/${route.params.id}`).catch(() => undefined)
    }
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

async function addCart(buyNow = false) {
  if (!auth.isLoggedIn) return router.push({ path: '/login', query: { redirect: route.fullPath } })
  if (!selectedSku.value) return
  try {
    await http.post('/product/v1/cart/add', null, {
      params: { productId: product.value.id, skuId: selectedSku.value.id, num: quantity.value }
    })
    if (buyNow) router.push('/checkout')
    else notice.value = '已加入购物车'
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function favorite() {
  if (!auth.isLoggedIn) return router.push('/login')
  try {
    await http.post(`/product/v1/favorites/${product.value.id}`)
    notice.value = '已收藏'
  } catch (e) {
    error.value = errorMessage(e)
  }
}

watch(() => route.params.id, load)
onMounted(load)
</script>

<template>
  <div v-if="loading" class="loading">正在加载商品详情…</div>
  <p v-else-if="error" class="error-banner">{{ error }}</p>
  <template v-else-if="product">
    <div class="product-detail">
      <div>
        <div class="detail-image"><img :src="activeImage || '/qilin-placeholder.svg'" :alt="product.name" /></div>
      </div>
      <div class="detail-copy">
        <span class="eyebrow">{{ product.brandName || 'QILIN SELECTION' }}</span>
        <h1>{{ product.name }}</h1>
        <p style="color: var(--muted); line-height: 1.8">{{ product.subtitle }}</p>
        <div class="detail-price">
          <strong>{{ money(selectedSku?.price || product.price) }}</strong>
          <span v-if="product.originalPrice" class="original">{{ money(product.originalPrice) }}</span>
        </div>
        <p v-if="notice" class="success-banner">{{ notice }}</p>
        <div v-if="product.skus?.length">
          <span class="eyebrow">选择规格</span>
          <div class="sku-grid">
            <button v-for="sku in product.skus" :key="sku.id" class="sku-option"
              :class="{ active: selectedSku?.id === sku.id }" :disabled="sku.stock <= 0" @click="selectedSku = sku">
              <strong>{{ Object.values(sku.specs || {}).join(' · ') || sku.skuCode }}</strong>
              <small>{{ money(sku.price) }} · 库存 {{ sku.stock }}</small>
            </button>
          </div>
        </div>
        <div class="field" style="max-width: 180px">
          <span>数量</span>
          <div class="quantity">
            <button type="button" @click="quantity = Math.max(1, quantity - 1)">−</button>
            <span>{{ quantity }}</span>
            <button type="button" @click="quantity = Math.min(maxQuantity, quantity + 1)">+</button>
          </div>
        </div>
        <div class="detail-actions">
          <button class="primary-button" :disabled="!selectedSku || selectedSku.stock <= 0" @click="addCart(false)">加入购物车</button>
          <button class="secondary-button" :disabled="!selectedSku || selectedSku.stock <= 0" @click="addCart(true)">立即购买</button>
          <button class="ghost-button" @click="favorite">收藏</button>
          <button class="ghost-button" @click="ui.openAi(product.id)">问 AI</button>
        </div>
      </div>
    </div>
    <div class="section-heading">
      <div><span class="eyebrow">DETAILS</span><h2>商品详情</h2></div>
    </div>
    <div class="panel rich-text" v-html="safeDetail"></div>
    <div class="section-heading">
      <div><span class="eyebrow">REVIEWS</span><h2>真实评价</h2></div>
    </div>
    <div class="panel">
      <div v-for="review in reviews" :key="review.id" class="notification-card">
        <span class="notification-dot"></span>
        <div>
          <strong>{{ review.userName || '麒麟会员' }} · {{ review.rating }}★</strong>
          <p>{{ review.content }}</p>
          <small style="color: var(--muted)">{{ review.adminReply ? `官方回复：${review.adminReply}` : '' }}</small>
        </div>
      </div>
      <p v-if="!reviews.length" style="color: var(--muted)">暂无评价，完成订单后可以留下真实体验。</p>
    </div>
  </template>
</template>
