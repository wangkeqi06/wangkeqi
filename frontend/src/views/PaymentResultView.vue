<script setup lang="ts">
import { useRoute } from 'vue-router'

const route = useRoute()
</script>

<template>
  <section class="panel" style="max-width:700px;margin:70px auto;text-align:center;padding:60px">
    <span class="empty-mark">✓</span>
    <span class="eyebrow">PAYMENT RESULT</span>
    <h1 style="font-family:'Noto Serif SC',serif">支付请求已处理</h1>
    <p style="color:var(--muted);line-height:1.8">
      订单 {{ route.query.orderNo }} 的最终状态以订单服务回调结果为准。
      <span v-if="route.query.channel === 'MOCK'">本次使用 Mock 支付，没有真实扣款。</span>
    </p>
    <div style="display:flex;gap:10px;justify-content:center;margin-top:25px">
      <RouterLink :to="`/orders/${route.query.orderNo}`" class="primary-button">查看订单</RouterLink>
      <RouterLink to="/products" class="ghost-button">继续选购</RouterLink>
    </div>
  </section>
</template>
