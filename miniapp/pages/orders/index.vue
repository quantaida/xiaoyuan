<template>
  <view>
    <view class="tabs">
      <view v-for="t in tabs" :key="t.key" :class="['tab', tab === t.key ? 'active' : '']" @click="switchTab(t.key)">{{ t.name }}</view>
    </view>
    <view class="card">
      <view v-if="loading" class="empty">加载中…</view>
      <view v-else-if="!list.length" class="empty">暂无{{ tabName }}单据</view>
      <view v-for="r in list" :key="tab + '-' + r.id" class="item">
        <view class="row between">
          <text class="num item-no">{{ r.orderNo || r.bookingNo || r.activityName || ('#' + r.id) }}</text>
          <view class="tag">{{ r.status }}</view>
        </view>
        <view class="item-title">{{ titleOf(r) }}</view>
        <view class="muted">{{ descOf(r) }}</view>
        <view class="muted">{{ fmt(r.createdAt || r.slotDate) }}</view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, requireLogin } from '../../utils/request'

const tabs = [
  { key: 'repair', name: '报修' }, { key: 'venue', name: '场馆' }, { key: 'activity', name: '活动' }, { key: 'errand', name: '跑腿' }
]
const tab = ref('repair')
const list = ref([])
const loading = ref(false)
const tabName = computed(() => (tabs.find((t) => t.key === tab.value) || {}).name || '')

function fmt(v) { return v ? String(v).replace('T', ' ').slice(0, 16) : '' }
function titleOf(r) {
  if (tab.value === 'repair') return (r.faultType || '报修') + ' · ' + (r.building || '') + (r.room || '')
  if (tab.value === 'venue') return r.venueName || '场馆预约'
  if (tab.value === 'activity') return r.activityName || '活动报名'
  return r.itemDesc || '跑腿订单'
}
function descOf(r) {
  if (tab.value === 'repair') return r.workerName ? '维修师傅：' + r.workerName : (r.description || '')
  if (tab.value === 'venue') return (r.slotDate || '') + ' ' + (r.startTime || '') + '–' + (r.endTime || '')
  if (tab.value === 'activity') return (r.location || '') + ' ' + (r.organizerName || '')
  return (r.pickupBuilding || '') + ' → ' + (r.deliveryBuilding || '') + ' · 酬金 ¥' + (r.errandFee ?? '—')
}

async function load() {
  loading.value = true
  try {
    if (tab.value === 'repair') list.value = ((await api.get('/tenant/repair/list', { size: 30 }, { silent: true })) || {}).list || []
    else if (tab.value === 'venue') list.value = ((await api.get('/tenant/venue/bookings', { size: 30 }, { silent: true })) || {}).list || []
    else if (tab.value === 'activity') list.value = ((await api.get('/tenant/activity/signups', { size: 30 }, { silent: true })) || {}).list || []
    else list.value = ((await api.get('/tenant/errand/list', { size: 30 }, { silent: true })) || {}).list || []
  } catch (e) { list.value = [] } finally { loading.value = false }
}
function switchTab(k) { tab.value = k; load() }
onShow(() => { if (requireLogin()) load() })
</script>

<style>
.tabs { display: flex; background: #fff; border-bottom: 1rpx solid #E2E8F0; }
.tab { flex: 1; text-align: center; padding: 24rpx 0; font-size: 28rpx; color: #64748B; }
.tab.active { color: #1F6FEB; font-weight: 600; border-bottom: 4rpx solid #1F6FEB; }
.item { padding: 20rpx 0; border-bottom: 1rpx solid #E2E8F0; }
.item:last-child { border-bottom: none; }
.item-no { font-size: 24rpx; color: #64748B; }
.item-title { font-size: 30rpx; font-weight: 500; margin: 8rpx 0 4rpx; }
.num { font-variant-numeric: tabular-nums; }
</style>
