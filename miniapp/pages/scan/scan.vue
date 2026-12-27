<template>
  <view>
    <view class="card">
      <view class="card-title">扫码核销 / 签到</view>
      <view class="muted">支持扫描场馆核销码、活动签到码与报修设备码。二维码内容格式由业务端生成，例如：</view>
      <view class="muted">· 场馆核销：campus://venue-booking/12?code=ABCD12</view>
      <view class="muted">· 活动签到：campus://activity-signup/34?code=EFGH56</view>
      <view class="muted">· 活动签到码（整场）：campus://activity-checkin/7</view>
    </view>
    <view class="card">
      <view class="btn-primary" @click="scan">打开扫一扫</view>
      <view class="field" style="margin-top: 24rpx">
        <view class="field-label">或手动输入核销码 / 签到码</view>
        <view class="row gap">
          <input class="input" style="flex:1" v-model="manual" placeholder="如：campus://venue-booking/12?code=ABCD12" />
          <view class="btn-plain mini" @click="handle(manual)">处理</view>
        </view>
      </view>
      <view v-if="last" class="result">
        <view class="result-title">最近一次扫码结果</view>
        <view>{{ last }}</view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, requireLogin } from '../../utils/request'

const manual = ref('')
const last = ref('')

function scan() {
  uni.scanCode({
    onlyFromCamera: false,
    async success(res) { handle(res.result) },
    fail() { uni.showToast({ title: '已取消扫码', icon: 'none' }) }
  })
}

async function handle(text) {
  const raw = (text || '').trim()
  if (!raw) return uni.showToast({ title: '二维码内容为空', icon: 'none' })
  try {
    const raw2 = raw.replace(/^campus:\/\//, '')
    const parts = raw2.split('?')
    const seg = parts[0].split('/').filter(Boolean)
    const action = seg[0] || ''
    const id = seg[1] || ''
    const query = parts[1] || ''
    const code = (query.split('&').find((x) => x.startsWith('code=')) || '').slice(5)
    if (action === 'venue-checkin' || action === 'venue-booking') {
      // 场馆核销：重复核销由服务端拦截并返回业务提示
      await api.post(`/tenant/venue/bookings/${id}/checkin`, { verifyCode: code })
      last.value = `场馆核销成功（预约 #${id}）`
    } else if (action === 'activity-signup') {
      await api.post(`/tenant/activity/signups/${id}/checkin`, { verifyCode: code })
      last.value = `活动签到成功（报名 #${id}）`
    } else if (action === 'activity-checkin') {
      await api.post('/tenant/activity/checkin-by-code', { activityId: Number(id), code })
      last.value = `活动签到成功（活动 #${id}）`
    } else {
      last.value = '无法识别的二维码：' + raw
      uni.showToast({ title: '无法识别的二维码', icon: 'none' })
    }
  } catch (e) {
    last.value = '处理失败：' + (e.message || '请稍后重试')
  }
}
onShow(() => { requireLogin() })
</script>

<style>
.mini { height: 76rpx; line-height: 76rpx; padding: 0 28rpx; font-size: 26rpx; flex-shrink: 0; }
.btn-plain.mini { width: auto; }
.result { margin-top: 24rpx; padding: 24rpx; border-radius: 16rpx; background: #EAF2FF; color: #1A5FD0; font-size: 26rpx; }
.result-title { font-weight: 600; margin-bottom: 6rpx; }
</style>
