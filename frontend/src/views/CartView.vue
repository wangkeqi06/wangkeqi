<script setup lang="ts">
import { onMounted, ref } from 'vue'
import EmptyState from '../components/EmptyState.vue'
import { errorMessage, http } from '../api/http'
import { money } from '../utils/format'

const cart = ref<any>({ items: [], totalPrice: 0, checkedNum: 0 })
const loading = ref(true)
const error = ref('')

async function load() {
  loading.value = true
  try {
    cart.value = await http.get('/product/v1/cart/list') as unknown as any
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

async function updateNum(item: any, delta: number) {
  const next = Math.max(1, Math.min(item.stock || 99, item.num + delta))
  if (next === item.num) return
  try {
    await http.put('/product/v1/cart/num', null, { params: { itemKey: item.itemKey, num: next } })
    await load()
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function toggle(item: any) {
  await http.put('/product/v1/cart/checked', null, {
    params: { itemKey: item.itemKey, checked: !item.checked }
  })
  await load()
}

async function toggleAll() {
  const allChecked = cart.value.items.filter((item: any) => !item.invalid).every((item: any) => item.checked)
  await http.put('/product/v1/cart/checked/all', null, { params: { checked: !allChecked } })
  await load()
}

async function remove(item: any) {
  await http.delete('/product/v1/cart/remove', { params: { itemKey: item.itemKey } })
  await load()
}

async function clear() {
  if (!confirm('确认清空购物车？')) return
  await http.delete('/product/v1/cart/clear')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page-heading">
    <div><span class="eyebrow">YOUR SELECTION</span><h1>购物车</h1><p>价格和库存以结算时服务端校验为准。</p></div>
    <button v-if="cart.items?.length" class="text-button" @click="clear">清空购物车</button>
  </div>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <div v-if="loading" class="loading">正在核对价格与库存…</div>
  <EmptyState v-else-if="!cart.items?.length" title="购物车还是空的" description="去甄选商品中寻找值得带回家的好物。">
    <RouterLink to="/products" class="primary-button small" style="margin-top: 18px">去选购</RouterLink>
  </EmptyState>
  <div v-else class="split-layout">
    <section class="panel">
      <label class="summary-row" style="cursor:pointer">
        <span><input type="checkbox" :checked="cart.items.filter((i:any)=>!i.invalid).every((i:any)=>i.checked)" @change="toggleAll" /> 全选</span>
        <span>{{ cart.totalNum }} 件商品</span>
      </label>
      <article v-for="item in cart.items" :key="item.itemKey" class="cart-item">
        <img :src="item.mainImg || '/qilin-placeholder.svg'" :alt="item.name" />
        <div>
          <label><input type="checkbox" :checked="item.checked" :disabled="item.invalid" @change="toggle(item)" /></label>
          <h3><RouterLink :to="`/product/${item.productId}`">{{ item.name }}</RouterLink></h3>
          <p>{{ item.specs }}</p>
          <p v-if="item.invalid" class="warning-text">商品已下架或规格失效，请移除</p>
          <p v-if="item.priceChanged" class="warning-text">价格已变化：加入时 {{ money(item.snapshotPrice) }}，当前 {{ money(item.price) }}</p>
          <p v-if="item.stockEnough === false" class="warning-text">当前库存不足，请调整数量</p>
          <strong>{{ money(item.price) }}</strong>
        </div>
        <div>
          <div class="quantity">
            <button @click="updateNum(item, -1)">−</button><span>{{ item.num }}</span><button @click="updateNum(item, 1)">+</button>
          </div>
          <button class="text-button" style="margin-top: 12px" @click="remove(item)">移除</button>
        </div>
      </article>
    </section>
    <aside class="panel sticky-panel">
      <span class="eyebrow">SUMMARY</span>
      <h2>订单摘要</h2>
      <div class="summary-row"><span>已选件数</span><strong>{{ cart.checkedNum }}</strong></div>
      <div class="summary-row"><span>商品小计</span><strong>{{ money(cart.totalPrice) }}</strong></div>
      <div class="summary-row total"><span>暂计</span><strong>{{ money(cart.totalPrice) }}</strong></div>
      <p style="color:var(--muted);font-size:12px;line-height:1.7;margin-top:16px">优惠券抵扣、运费与最终应付金额将在结算页由服务端计算。</p>
      <RouterLink to="/checkout" class="primary-button" style="width:100%;margin-top:12px"
        :class="{ disabled: cart.checkedNum <= 0 }">去结算</RouterLink>
    </aside>
  </div>
</template>
