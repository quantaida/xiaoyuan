<template>
  <view>
    <view class="card" v-if="!current">
      <view class="card-title">场馆预约</view>
      <view class="muted" style="margin-bottom: 16rpx">仅展示开放预约的场馆；校外未实名用户不能提交预约；同一时段并发预约只成功一个。</view>
      <view v-if="!venues.length" class="empty">暂无可预约场馆</view>
      <view v-for="v in venues" :key="v.id" class="item" @click="open(v)">
        <view class="row between"><text class="item-title">{{ v.venueName }}</text><view class="tag">{{ v.status }}</view></view>
        <view class="muted">{{ v.venueType }} · {{ v.campusName }} · 可容纳 {{ v.capacity }} 人</view>
        <view class="muted">{{ v.openTime }}–{{ v.closeTime }} · 基础价 ¥{{ v.basePrice }}/时段 · 押金 ¥{{ v.deposit ?? 0 }}</view>
      </view>
    </view>

    <view v-else>
      <view class="card">
        <view class="row between">
          <view class="card-title" style="margin-bottom: 0">{{ current.venueName }}</view>
          <view class="btn-plain mini" @click="current = null">返回场馆</view>
        </view>
        <view class="muted">{{ current.venueType }} · {{ current.openTime }}–{{ current.closeTime }} · 可容纳 {{ current.capacity }} 人</view>
      </view>
      <view class="card">
        <view class="card-title">选择可约时段</view>
        <view v-if="!dayKeys.length" class="empty">未来 7 天暂无可约时段</view>
        <view v-for="d in dayKeys" :key="d" class="day">
          <view class="day-title">{{ d }}</view>
          <view class="slot-grid">
            <view v-for="s in grid.days[d]" :key="s.id" :class="['slot', s.status === '可约' ? 'ok' : 'taken']" @click="book(s)">
              <view class="slot-time">{{ s.startTime }}–{{ s.endTime }}</view>
              <view class="slot-status">{{ s.status }} · ¥{{ s.price }}</view>
            </view>
          </view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, requireLogin } from '../../utils/request'

const venues = ref([])
const current = ref(null)
const grid = ref({ days: {} })
const dayKeys = computed(() => Object.keys(grid.value.days || {}))

async function loadVenues() {
  try { venues.value = (await api.get('/tenant/venue/list', { onlyOpen: true }, { silent: true })) || [] } catch (e) { venues.value = [] }
}

async function open(v) {
  try {
    current.value = v
    grid.value = (await api.get(`/tenant/venue/${v.id}/grid`, { days: 7 })) || { days: {} }
  } catch (e) { current.value = null }
}

async function book(s) {
  if (s.status !== '可约') return uni.showToast({ title: '该时段' + s.status + '，请选择其它时段', icon: 'none' })
  const res = await new Promise((resolve) => uni.showModal({
    title: '确认预约', content: `${s.slotDate} ${s.startTime}–${s.endTime}，费用 ¥${s.price}，押金 ¥${s.deposit ?? 0}。提交后等待场馆管理员审核。`, confirmText: '提交预约',
    success: (r) => resolve(r.confirm)
  }))
  if (!res) return
  try {
    await api.post('/tenant/venue/bookings', { slotId: s.id, persons: 1, purpose: '个人预约' })
    uni.showToast({ title: '预约已提交，等待审核', icon: 'success' })
    open(current.value)
  } catch (e) {
    if (current.value) open(current.value)
  }
}

onShow(() => { if (requireLogin()) loadVenues() })
</script>

<style>
.item { padding: 20rpx 0; border-bottom: 1rpx solid #E2E8F0; }
.item:last-child { border-bottom: none; }
.item-title { font-size: 30rpx; font-weight: 500; }
.mini { height: 60rpx; line-height: 60rpx; padding: 0 22rpx; font-size: 24rpx; }
.btn-plain.mini { width: auto; }
.day { margin-bottom: 20rpx; }
.day-title { font-size: 26rpx; font-weight: 600; color: #334155; margin-bottom: 10rpx; }
.slot-grid { display: flex; flex-wrap: wrap; gap: 12rpx; }
.slot { width: calc(50% - 6rpx); box-sizing: border-box; padding: 14rpx 16rpx; border-radius: 12rpx; border: 1rpx solid #E2E8F0; }
.slot.ok { background: rgba(22, 163, 74, .08); border-color: rgba(22, 163, 74, .45); }
.slot.taken { background: #F1F5F9; color: #94A3B8; }
.slot-time { font-size: 26rpx; font-weight: 600; font-variant-numeric: tabular-nums; }
.slot-status { font-size: 22rpx; color: #64748B; margin-top: 2rpx; }
</style>
