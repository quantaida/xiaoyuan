<template>
  <view>
    <view class="card">
      <view class="card-title">活动报名</view>
      <view class="muted" style="margin-bottom: 16rpx">仅展示报名中、报名截止、进行中与已结束的活动；名额满自动转候补；需审核的活动审核通过后视为报名成功。</view>
      <view v-if="!list.length" class="empty">暂无可报名的活动</view>
      <view v-for="a in list" :key="a.id" class="item">
        <view class="row between"><text class="item-title">{{ a.activityName }}</text><view class="tag">{{ a.status }}</view></view>
        <view class="muted">{{ fmt(a.startTime) }} 至 {{ fmt(a.endTime) }}</view>
        <view class="muted">地点：{{ a.location || '—' }} · 主办方：{{ a.organizerName || '—' }}</view>
        <view class="muted">已报名 {{ a.signupCount ?? 0 }} / {{ a.quota ?? 0 }} 人 · {{ Number(a.fee || 0) > 0 ? '费用 ¥' + a.fee : '免费' }}{{ a.needReview === 1 ? ' · 需审核' : '' }}</view>
        <view class="row gap" style="margin-top: 14rpx" v-if="a.status === '报名中'">
          <view class="btn-primary mini" @click="signup(a)">立即报名</view>
        </view>
        <view class="muted" v-if="a.status === '报名截止' || a.status === '进行中' || a.status === '已结束'">当前状态不可报名</view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, requireLogin } from '../../utils/request'

const list = ref([])
function fmt(v) { return v ? String(v).replace('T', ' ').slice(0, 16) : '—' }
async function load() {
  try { list.value = ((await api.get('/tenant/activity/list', { size: 30 }, { silent: true })) || {}).list || [] } catch (e) { list.value = [] }
}
function signup(a) {
  uni.showModal({
    title: '确认报名', content: `确认报名「${a.activityName}」？${a.needReview === 1 ? '报名需主办方审核。' : ''}`,
    success: async (r) => {
      if (!r.confirm) return
      try {
        const res = await api.post(`/tenant/activity/${a.id}/signup`, {})
        uni.showToast({ title: (res && res.message) || '报名成功', icon: 'none' })
        load()
      } catch (e) {}
    }
  })
}
onShow(() => { if (requireLogin()) load() })
</script>

<style>
.item { padding: 20rpx 0; border-bottom: 1rpx solid #E2E8F0; }
.item:last-child { border-bottom: none; }
.item-title { font-size: 30rpx; font-weight: 500; }
.mini { height: 64rpx; line-height: 64rpx; padding: 0 26rpx; font-size: 24rpx; }
.btn-primary.mini { width: auto; }
</style>
