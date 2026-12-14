<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { errorMessage, TOKEN_KEY } from '../api/http'
import { useUiStore } from '../stores/ui'
import { safeMarkdown } from '../utils/format'

interface Conversation { id: number; title: string }
interface Message { role: string; content: string }
interface Card { type: string; id?: number; name?: string; title?: string; price?: number; orderNo?: string; status?: number }

const ui = useUiStore()
const conversations = ref<Conversation[]>([])
const conversationId = ref<number | null>(null)
const messages = ref<Message[]>([])
const input = ref('')
const streaming = ref(false)
const streamId = ref('')
const cards = ref<Card[]>([])
const error = ref('')
const listEl = ref<HTMLElement | null>(null)
let controller: AbortController | null = null

const renderedMessages = computed(() => messages.value.map((message) => ({
  ...message,
  html: safeMarkdown(message.content)
})))

watch(() => ui.aiOpen, async (open) => {
  if (open) {
    await loadConversations()
    if (ui.aiProductId) {
      input.value = `请帮我分析商品 ${ui.aiProductId} 的卖点、价格和适合人群。`
    }
  } else {
    controller?.abort()
  }
})

async function request<T>(url: string, options: RequestInit = {}): Promise<T> {
  const token = localStorage.getItem(TOKEN_KEY)
  const response = await fetch(`/api${url}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: token } : {}),
      ...(options.headers || {})
    }
  })
  const body = await response.json()
  if (!response.ok || body.code !== 200) throw new Error(body.msg || '请求失败')
  return body.data as T
}

async function loadConversations() {
  try {
    conversations.value = await request<Conversation[]>('/ai/v1/conversations')
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function loadMessages(id: number) {
  conversationId.value = id
  messages.value = await request<Message[]>(`/ai/v1/conversations/${id}/messages`)
  cards.value = []
  await scrollBottom()
}

async function newConversation() {
  conversationId.value = null
  messages.value = []
  cards.value = []
  error.value = ''
  input.value = ''
  await loadConversations()
}

async function send() {
  const content = input.value.trim()
  if (!content || streaming.value) return
  error.value = ''
  cards.value = []
  messages.value.push({ role: 'USER', content })
  messages.value.push({ role: 'ASSISTANT', content: '' })
  input.value = ''
  streaming.value = true
  controller = new AbortController()
  const token = localStorage.getItem(TOKEN_KEY)
  try {
    const response = await fetch('/api/ai/v1/chat', {
      method: 'POST',
      signal: controller.signal,
      headers: {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: token } : {})
      },
      body: JSON.stringify({
        conversationId: conversationId.value,
        message: content,
        productId: ui.aiProductId
      })
    })
    // 先看是不是 SSE。后端预检失败（参数非法/限流/会话不存在）会返回 JSON 错误体，
    // 如果只判 response.ok，就会把一个错误当成正常流去解析，最后什么都不显示。
    const contentType = response.headers.get('content-type') || ''
    if (!response.ok || !response.body || !contentType.includes('text/event-stream')) {
      let message = 'AI 流式连接失败'
      try {
        const body = await response.json()
        message = body?.msg || body?.message || message
      } catch {
        // 不是 JSON，保留默认文案
      }
      throw new Error(message)
    }
    const reader = response.body.getReader()
    const decoder = new TextDecoder()
    let buffer = ''
    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      const events = buffer.split('\n\n')
      buffer = events.pop() || ''
      for (const block of events) parseEvent(block)
    }
  } catch (e) {
    if ((e as Error).name !== 'AbortError') error.value = errorMessage(e)
  } finally {
    streaming.value = false
    streamId.value = ''
    await loadConversations()
    await scrollBottom()
  }
}

function parseEvent(block: string) {
  const event = block.split('\n').find((line) => line.startsWith('event:'))?.slice(6).trim()
  const dataLine = block.split('\n').find((line) => line.startsWith('data:'))?.slice(5).trim()
  if (!event || !dataLine) return
  const data = JSON.parse(dataLine)
  if (event === 'meta') {
    conversationId.value = data.conversationId
    streamId.value = data.streamId
  } else if (event === 'delta') {
    const assistant = messages.value[messages.value.length - 1]
    assistant.content += data.content || ''
  } else if (event === 'cards') {
    cards.value = data.items || []
  } else if (event === 'error') {
    const assistant = messages.value[messages.value.length - 1]
    if (assistant?.role === 'ASSISTANT' && !assistant.content) {
      assistant.content = data.message || 'AI 生成失败，请重试。'
    }
    error.value = data.message || 'AI 生成失败'
  }
}

async function stop() {
  if (!streamId.value) {
    controller?.abort()
    return
  }
  try {
    await request(`/ai/v1/chat/stop/${streamId.value}`, { method: 'POST' })
  } catch (e) {
    error.value = errorMessage(e)
  }
  controller?.abort()
}

async function scrollBottom() {
  await nextTick()
  if (listEl.value) listEl.value.scrollTop = listEl.value.scrollHeight
}
</script>

<template>
  <Transition name="drawer">
    <aside v-if="ui.aiOpen" class="ai-drawer">
      <header>
        <div>
          <span class="eyebrow">QI LIN CONCIERGE</span>
          <h2>麒麟 AI 选购顾问</h2>
        </div>
        <button class="icon-button" aria-label="关闭 AI" @click="ui.closeAi()">×</button>
      </header>
      <div class="ai-toolbar">
        <select :value="conversationId || ''" @change="loadMessages(Number(($event.target as HTMLSelectElement).value))">
          <option value="">新会话</option>
          <option v-for="item in conversations" :key="item.id" :value="item.id">{{ item.title }}</option>
        </select>
        <button class="ghost-button" @click="newConversation">新会话</button>
      </div>
      <div ref="listEl" class="ai-messages">
        <div v-if="!messages.length" class="ai-welcome">
          <span class="spark large">✦</span>
          <h3>从真实商品数据出发</h3>
          <p>告诉我预算、品牌、用途，我会查询当前商品、库存、订单和优惠券。</p>
          <div class="prompt-chips">
            <button @click="input = '预算 5000 元，推荐适合办公和影音的笔记本'">预算选电脑</button>
            <button @click="input = '查询我最近订单的物流'">查物流</button>
            <button @click="input = '现在有哪些优惠券可以领？'">看优惠券</button>
          </div>
        </div>
        <article v-for="(message, index) in renderedMessages" :key="index" :class="['ai-message', message.role.toLowerCase()]">
          <span>{{ message.role === 'USER' ? '你' : '麒麟' }}</span>
          <div v-if="message.role === 'ASSISTANT'" class="markdown" v-html="message.html || '正在思考…'"></div>
          <p v-else>{{ message.content }}</p>
        </article>
        <div v-if="cards.length" class="ai-cards">
          <RouterLink v-for="card in cards" :key="`${card.type}-${card.id || card.orderNo}`"
            :to="card.type === 'product' ? `/product/${card.id}` : card.type === 'order' ? `/orders/${card.orderNo}` : '/coupons'"
            class="ai-card" @click="ui.closeAi()">
            <span>{{ card.type === 'product' ? '商品' : card.type === 'order' ? '订单' : '优惠券' }}</span>
            <strong>{{ card.name || card.title || card.orderNo || '查看详情' }}</strong>
          </RouterLink>
        </div>
        <p v-if="error" class="error-banner">{{ error }}</p>
      </div>
      <form class="ai-input" @submit.prevent="send">
        <textarea v-model="input" rows="3" maxlength="2000" placeholder="描述需求，或询问订单、物流与优惠券…"></textarea>
        <div>
          <small>仅查询真实数据，不会直接修改订单或退款</small>
          <button v-if="streaming" type="button" class="danger-button" @click="stop">停止生成</button>
          <button v-else class="primary-button small" type="submit">发送</button>
        </div>
      </form>
    </aside>
  </Transition>
  <div v-if="ui.aiOpen" class="drawer-backdrop" @click="ui.closeAi()"></div>
</template>
