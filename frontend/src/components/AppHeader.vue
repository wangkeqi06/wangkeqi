<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { useUiStore } from '../stores/ui'

const auth = useAuthStore()
const ui = useUiStore()
const router = useRouter()

async function logout() {
  await auth.logout()
  router.push('/')
}
</script>

<template>
  <header class="header">
    <RouterLink to="/" class="brand" aria-label="麒麟商城首页">
      <span class="brand-mark">麒</span>
      <span>
        <strong>麒麟商城</strong>
        <small>QILIN SHOP</small>
      </span>
    </RouterLink>
    <button class="menu-toggle" aria-label="切换导航" @click="ui.mobileMenuOpen = !ui.mobileMenuOpen">菜单</button>
    <nav :class="['main-nav', { open: ui.mobileMenuOpen }]" @click="ui.mobileMenuOpen = false">
      <RouterLink to="/products">甄选商品</RouterLink>
      <RouterLink to="/seckill">限时秒杀</RouterLink>
      <RouterLink to="/coupons">优惠券</RouterLink>
      <RouterLink v-if="auth.isLoggedIn" to="/orders">我的订单</RouterLink>
      <RouterLink v-if="auth.isAdmin" to="/admin">管理后台</RouterLink>
    </nav>
    <div class="header-actions">
      <button class="ghost-button ai-entry" @click="ui.openAi()">
        <span class="spark">✦</span> AI 选购
      </button>
      <RouterLink v-if="auth.isLoggedIn" to="/cart" class="icon-link" aria-label="购物车">购物车</RouterLink>
      <template v-if="auth.isLoggedIn">
        <RouterLink to="/profile" class="user-chip">
          <img :src="auth.user?.headImg || '/qilin-avatar.svg'" alt="" />
          <span>{{ auth.user?.name || '会员' }}</span>
        </RouterLink>
        <button class="text-button" @click="logout">退出</button>
      </template>
      <template v-else>
        <RouterLink to="/login" class="text-button">登录</RouterLink>
        <RouterLink to="/register" class="primary-button small">注册</RouterLink>
      </template>
    </div>
  </header>
</template>
