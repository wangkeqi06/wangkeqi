<script setup lang="ts">
import { onMounted, ref } from 'vue'
import EmptyState from '../components/EmptyState.vue'
import { http } from '../api/http'
import { dateTime } from '../utils/format'

const notifications = ref<any[]>([])
async function load() { notifications.value = await http.get('/order/v1/notifications') as unknown as any[] }
async function read(id: number) { await http.put(`/order/v1/notifications/${id}/read`); await load() }
onMounted(load)
</script>

<template>
  <div class="page-heading"><div><span class="eyebrow">NOTIFICATIONS</span><h1>通知中心</h1><p>订单支付、发货、完成与售后的关键节点。</p></div></div>
  <section v-if="notifications.length" class="panel">
    <article v-for="item in notifications" :key="item.id" class="notification-card" @click="item.readStatus === 0 && read(item.id)">
      <span class="notification-dot" :style="{ opacity: item.readStatus ? .25 : 1 }"></span>
      <div style="flex:1">
        <strong>{{ item.title }}</strong>
        <p style="margin:7px 0">{{ item.content }}</p>
        <small style="color:var(--muted)">{{ dateTime(item.createTime) }}</small>
      </div>
      <span v-if="!item.readStatus" class="status-badge">未读</span>
    </article>
  </section>
  <EmptyState v-else title="暂无通知" description="订单状态变化会在这里提醒你。" />
</template>
