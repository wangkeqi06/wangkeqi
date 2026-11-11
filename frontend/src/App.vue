<script setup lang="ts">
import { onMounted } from 'vue'
import AppHeader from './components/AppHeader.vue'
import AiDrawer from './components/AiDrawer.vue'
import { useAuthStore } from './stores/auth'

const auth = useAuthStore()

onMounted(() => {
  if (auth.token) auth.fetchInfo()
})
</script>

<template>
  <div class="app-shell">
    <AppHeader />
    <main class="page-shell">
      <RouterView />
    </main>
    <footer class="site-footer">
      <div>
        <strong>麒麟商城</strong>
        <span>QiLin Shop</span>
      </div>
      <p>精选真实品牌商品 · 清晰价格 · 可追踪履约</p>
    </footer>
    <AiDrawer />
  </div>
</template>
