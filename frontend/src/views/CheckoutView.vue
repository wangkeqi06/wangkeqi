<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { errorMessage, http } from '../api/http'
import { money } from '../utils/format'

const router = useRouter()
const cart = ref<any>({ items: [] })
const addresses = ref<any[]>([])
const coupons = ref<any[]>([])
const addressId = ref<number | null>(null)
const couponRecordId = ref<number | null>(null)
const pointsUsed = ref(0)
const pointsBalance = ref(0)
const remark = ref('')
const error = ref('')
const submitting = ref(false)

const selectedItems = computed(() =>
  (cart.value.items || []).filter((item: any) => item.checked && !item.invalid)
)
const estimatedDiscount = computed(() => {
  const coupon = coupons.value.find((item) => item.id === couponRecordId.value)
  if (!coupon || Number(cart.value.totalPrice) < Number(coupon.thresholdAmount || 0)) return 0
  if (coupon.type === 'DISCOUNT') {
    return Number((Number(cart.value.totalPrice) * (1 - Number(coupon.discountRate) / 100)).toFixed(2))
  }
  return Math.min(Number(cart.value.totalPrice), Number(coupon.discountAmount || 0))
})
const maxPointsForOrder = computed(() => Math.max(0,
  Math.floor((Number(cart.value.totalPrice || 0) - estimatedDiscount.value) * 100)
))
const usablePoints = computed(() =>
  Math.max(0, Math.min(pointsBalance.value, maxPointsForOrder.value))
)
const pointsDiscount = computed(() => Number(pointsUsed.value || 0) / 100)
const finalPayAmount = computed(() =>
  Math.max(0, Number(cart.value.totalPrice || 0) - estimatedDiscount.value - pointsDiscount.value)
)

async function load() {
  try {
    const [cartData, addressData, couponData, walletData] = await Promise.all([
      http.get('/product/v1/cart/list') as unknown as Promise<any>,
      http.get('/user/v1/address/list') as unknown as Promise<any>,
      http.get('/coupon/v1/mine') as unknown as Promise<any>,
      http.get('/user/v1/points') as unknown as Promise<any>
    ])
    cart.value = cartData
    addresses.value = addressData || []
    coupons.value = (couponData || []).filter((item: any) => item.status === 0)
    pointsBalance.value = Number(walletData?.balance || 0)
    addressId.value = addresses.value.find((item) => item.defaultStatus === 1)?.id
      || addresses.value[0]?.id || null
  } catch (e) {
    error.value = errorMessage(e)
  }
}

async function submit() {
  error.value = ''
  if (!selectedItems.value.length) return (error.value = '请返回购物车勾选商品')
  if (!addressId.value) return (error.value = '请先在个人中心新增收货地址')
  if (pointsUsed.value < 0 || pointsUsed.value > usablePoints.value) {
    return (error.value = '使用积分超过当前订单可抵扣上限')
  }
  submitting.value = true
  try {
    const order = await http.post('/order/v1/create', {
      tradeNo: crypto.randomUUID(),
      addressId: addressId.value,
      couponRecordId: couponRecordId.value,
      pointsUsed: Number(pointsUsed.value || 0),
      remark: remark.value,
      items: selectedItems.value.map((item: any) => ({
        productId: item.productId, skuId: item.skuId, num: item.num
      }))
    }) as unknown as any
    router.push(`/payment/${order.orderNo}`)
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page-heading">
    <div>
      <span class="eyebrow">CHECKOUT</span>
      <h1>确认订单</h1>
      <p>地址与商品价格会生成快照，后续修改不会影响历史订单。</p>
    </div>
  </div>
  <p v-if="error" class="error-banner">{{ error }}</p>
  <div class="split-layout">
    <div>
      <section class="panel">
        <div class="section-heading" style="margin-top:0">
          <h2>收货地址</h2>
          <RouterLink to="/profile" class="text-button">管理地址</RouterLink>
        </div>
        <div v-if="addresses.length" style="display:grid;gap:10px">
          <label v-for="address in addresses" :key="address.id" class="sku-option" :class="{ active: addressId === address.id }">
            <input v-model="addressId" type="radio" :value="address.id" />
            <strong>{{ address.receiveName }} · {{ address.phone }}</strong>
            <small>{{ address.province }}{{ address.city }}{{ address.region }}{{ address.detailAddress }}</small>
          </label>
        </div>
        <p v-else>还没有收货地址，请先前往个人中心添加。</p>
      </section>
      <section class="panel">
        <h2>商品清单</h2>
        <div v-for="item in selectedItems" :key="item.itemKey" class="cart-item">
          <img :src="item.mainImg || '/qilin-placeholder.svg'" alt="" />
          <div>
            <h3>{{ item.name }}</h3>
            <p>{{ item.specs }} × {{ item.num }}</p>
            <p v-if="item.priceChanged" class="warning-text">价格已更新</p>
          </div>
          <strong>{{ money(Number(item.price) * item.num) }}</strong>
        </div>
      </section>
      <section class="panel">
        <h2>优惠券、积分与备注</h2>
        <div class="field">
          <label>优惠券</label>
          <select v-model="couponRecordId" aria-label="优惠券">
            <option :value="null">不使用优惠券</option>
            <option v-for="coupon in coupons" :key="coupon.id" :value="coupon.id">
              {{ coupon.name }}
            </option>
          </select>
        </div>
        <div class="field" style="margin-top:16px">
          <label>使用积分（可用 {{ usablePoints }}，100 积分抵 1 元）</label>
          <input v-model.number="pointsUsed" type="number" min="0" :max="usablePoints" step="1" />
        </div>
        <div class="field" style="margin-top:16px">
          <label>订单备注</label>
          <textarea v-model="remark" maxlength="255" rows="3" placeholder="选填"></textarea>
        </div>
      </section>
    </div>
    <aside class="panel sticky-panel">
      <span class="eyebrow">PAYABLE</span>
      <h2>应付金额</h2>
      <div class="summary-row"><span>商品小计</span><strong>{{ money(cart.totalPrice) }}</strong></div>
      <div class="summary-row"><span>优惠券</span><strong>−{{ money(estimatedDiscount) }}</strong></div>
      <div class="summary-row"><span>积分抵扣</span><strong>−{{ money(pointsDiscount) }}</strong></div>
      <div class="summary-row"><span>运费</span><strong>¥0.00</strong></div>
      <div class="summary-row total"><span>预计应付</span><strong>{{ money(finalPayAmount) }}</strong></div>
      <p style="font-size:12px;color:var(--muted);line-height:1.7">
        最终金额由服务端核算。券锁定或积分扣减失败时，订单不会创建。
      </p>
      <button class="primary-button" style="width:100%;margin-top:14px" :disabled="submitting" @click="submit">
        {{ submitting ? '正在创建订单…' : '提交订单' }}
      </button>
    </aside>
  </div>
</template>
