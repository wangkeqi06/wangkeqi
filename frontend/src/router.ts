import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from './stores/auth'

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/', component: () => import('./views/HomeView.vue') },
    { path: '/login', component: () => import('./views/AuthView.vue'), props: { mode: 'login' } },
    { path: '/register', component: () => import('./views/AuthView.vue'), props: { mode: 'register' } },
    { path: '/forgot', component: () => import('./views/AuthView.vue'), props: { mode: 'forgot' } },
    { path: '/products', component: () => import('./views/ProductsView.vue') },
    { path: '/product/:id', component: () => import('./views/ProductDetailView.vue') },
    { path: '/cart', component: () => import('./views/CartView.vue'), meta: { auth: true } },
    { path: '/checkout', component: () => import('./views/CheckoutView.vue'), meta: { auth: true } },
    { path: '/favorites', component: () => import('./views/FavoritesView.vue'), meta: { auth: true } },
    { path: '/history', component: () => import('./views/HistoryView.vue'), meta: { auth: true } },
    { path: '/coupons', component: () => import('./views/CouponsView.vue'), meta: { auth: true } },
    { path: '/seckill', component: () => import('./views/SeckillView.vue'), meta: { auth: true } },
    { path: '/orders', component: () => import('./views/OrdersView.vue'), meta: { auth: true } },
    { path: '/orders/:orderNo', component: () => import('./views/OrderDetailView.vue'), meta: { auth: true } },
    { path: '/notifications', component: () => import('./views/NotificationsView.vue'), meta: { auth: true } },
    { path: '/after-sales', component: () => import('./views/AfterSalesView.vue'), meta: { auth: true } },
    { path: '/payment/:orderNo', component: () => import('./views/PaymentView.vue'), meta: { auth: true } },
    { path: '/payment-result', component: () => import('./views/PaymentResultView.vue'), meta: { auth: true } },
    { path: '/profile', component: () => import('./views/ProfileView.vue'), meta: { auth: true } },
    { path: '/admin', component: () => import('./views/AdminView.vue'), meta: { auth: true, admin: true } }
  ]
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (auth.token && !auth.user) await auth.fetchInfo()
  if (to.meta.auth && !auth.token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.admin && (!auth.user || ![1, 2].includes(auth.user.role))) {
    return { path: '/' }
  }
})

export default router
