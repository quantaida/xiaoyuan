<template>
  <view>
    <view class="card">
      <view class="row between">
        <view class="card-title" style="margin-bottom: 0">跑腿代办</view>
        <view class="btn-plain mini" @click="showForm = !showForm">{{ showForm ? '收起下单' : '发布跑腿' }}</view>
      </view>
      <view class="muted" style="margin-top: 8rpx">取送地址不能相同；抢单并发只成功一个；未实名不能接单；取件与送达必须上传凭证；确认完成前可取消（已取件后取消记接单员责任并可申诉）。</view>
    </view>

    <view class="card" v-if="showForm">
      <view class="card-title">发布跑腿需求</view>
      <view class="field"><view class="field-label">取件地点（楼宇）</view><input class="input" v-model="form.pickupBuilding" placeholder="如：菜鸟驿站" maxlength="40" /></view>
      <view class="field"><view class="field-label">取件详情</view><input class="input" v-model="form.pickupDetail" placeholder="如：3 号货架 取件码 1234" maxlength="80" /></view>
      <view class="field"><view class="field-label">送达地点（楼宇）</view><input class="input" v-model="form.deliveryBuilding" placeholder="如：5 号宿舍楼" maxlength="40" /></view>
      <view class="field"><view class="field-label">送达详情</view><input class="input" v-model="form.deliveryDetail" placeholder="如：502 室" maxlength="80" /></view>
      <view class="field"><view class="field-label">物品说明</view><input class="input" v-model="form.itemDesc" placeholder="如：一个快递包裹，约 2kg" maxlength="100" /></view>
      <view class="field"><view class="field-label">酬金（元）</view><input class="input" v-model="form.errandFee" type="digit" placeholder="如：5" /></view>
      <view class="btn-primary" @click="submit">发布并等待接单</view>
    </view>

    <view class="card">
      <view class="row between" style="margin-bottom: 12rpx">
        <view class="card-title" style="margin-bottom: 0">跑腿大厅（待接单）</view>
        <view class="btn-plain mini" @click="load">刷新</view>
      </view>
      <view v-if="!hall.length" class="empty">暂无可接订单</view>
      <view v-for="r in hall" :key="r.id" class="item">
        <view class="row between"><text class="num">{{ r.orderNo || ('#' + r.id) }}</text><view class="tag">{{ r.status }} · 酬金 ¥{{ r.errandFee }}</view></view>
        <view class="item-title">{{ r.itemDesc }}</view>
        <view class="muted">{{ r.pickupBuilding }} {{ r.pickupDetail }} → {{ r.deliveryBuilding }} {{ r.deliveryDetail }}</view>
        <view class="row gap" style="margin-top: 12rpx"><view class="btn-primary mini" @click="grab(r)">抢单</view></view>
      </view>
    </view>

    <view class="card">
      <view class="card-title">我发布的跑腿</view>
      <view v-if="!mine.length" class="empty">暂无跑腿订单</view>
      <view v-for="r in mine" :key="r.id" class="item">
        <view class="row between"><text class="num">{{ r.orderNo || ('#' + r.id) }}</text><view class="tag">{{ r.status }}</view></view>
        <view class="muted">{{ r.pickupBuilding }} → {{ r.deliveryBuilding }} · 接单员：{{ r.courierName || '待接单' }}</view>
        <view class="row gap" style="margin-top: 12rpx" v-if="['已送达'].includes(r.status)">
          <view class="btn-primary mini" @click="confirmDone(r)">确认完成</view>
        </view>
        <view class="row gap" style="margin-top: 12rpx" v-if="['待接单', '已接单', '已取件'].includes(r.status)">
          <view class="btn-danger mini" @click="cancel(r)">取消订单</view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, requireLogin } from '../../utils/request'

const hall = ref([])
const mine = ref([])
const showForm = ref(false)
const form = reactive({ pickupBuilding: '', pickupDetail: '', deliveryBuilding: '', deliveryDetail: '', itemDesc: '', errandFee: '' })

async function load() {
  try { hall.value = ((await api.get('/tenant/errand/hall', { size: 30 }, { silent: true })) || {}).list || [] } catch (e) { hall.value = [] }
  try { mine.value = ((await api.get('/tenant/errand/list', { size: 30 }, { silent: true })) || {}).list || [] } catch (e) { mine.value = [] }
}
async function submit() {
  if (!form.pickupBuilding.trim() || !form.pickupDetail.trim()) return uni.showToast({ title: '请填写取件地址', icon: 'none' })
  if (!form.deliveryBuilding.trim() || !form.deliveryDetail.trim()) return uni.showToast({ title: '请填写送达地址', icon: 'none' })
  if (!form.itemDesc.trim()) return uni.showToast({ title: '请填写物品说明', icon: 'none' })
  if (!form.errandFee || Number(form.errandFee) < 0) return uni.showToast({ title: '请填写正确的酬金', icon: 'none' })
  try {
    await api.post('/tenant/errand/submit', { ...form, errandFee: Number(form.errandFee) })
    uni.showToast({ title: '跑腿需求已发布', icon: 'success' })
    Object.assign(form, { pickupDetail: '', deliveryDetail: '', itemDesc: '', errandFee: '' })
    showForm.value = false
    load()
  } catch (e) {}
}
function grab(r) {
  uni.showModal({
    title: '确认抢单', content: `抢单后请按时取件并上传凭证，确认接单？`, success: async (res) => {
      if (!res.confirm) return
      try { await api.post(`/tenant/errand/${r.id}/grab`, {}); uni.showToast({ title: '抢单成功，请尽快取件', icon: 'success' }); load() } catch (e) { load() }
    }
  })
}
function confirmDone(r) {
  uni.showModal({
    title: '确认完成', content: '确认已收到物品并完成订单？确认后酬金进入结算。', success: async (res) => {
      if (!res.confirm) return
      try { await api.post(`/tenant/errand/${r.id}/confirm`, {}); load() } catch (e) {}
    }
  })
}
function cancel(r) {
  uni.showModal({
    title: '取消订单', content: '已取件后取消将记接单员责任并可进入申诉流程，确认取消？', success: async (res) => {
      if (!res.confirm) return
      try { await api.post(`/tenant/errand/${r.id}/cancel`, { reason: '下单人取消' }); load() } catch (e) {}
    }
  })
}
onShow(() => { if (requireLogin()) load() })
</script>

<style>
.item { padding: 20rpx 0; border-bottom: 1rpx solid #E2E8F0; }
.item:last-child { border-bottom: none; }
.item-title { font-size: 30rpx; font-weight: 500; }
.num { font-variant-numeric: tabular-nums; font-size: 24rpx; color: #64748B; }
.mini { height: 64rpx; line-height: 64rpx; padding: 0 26rpx; font-size: 24rpx; }
.btn-primary.mini, .btn-plain.mini, .btn-danger.mini { width: auto; }
</style>
