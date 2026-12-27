<template>
  <view>
    <view class="banner">
      <view class="banner-title">你好，{{ user.realName || user.username || '同学' }}</view>
      <view class="banner-sub">{{ user.userType || '学生' }} · 校园服务一站办理</view>
      <view class="row gap" style="margin-top: 20rpx">
        <view class="banner-chip" @click="go('/pages/workbench/index')">进入工作台</view>
        <view class="banner-chip" @click="go('/pages/scan/scan')">扫码核销 / 签到</view>
      </view>
    </view>

    <view class="card">
      <view class="card-title">校园服务入口</view>
      <view class="grid">
        <view class="grid-item" v-for="e in entries" :key="e.key" @click="go(e.url)">
          <view class="grid-icon" :style="{ background: e.bg, color: e.color }">{{ e.icon }}</view>
          <view class="grid-name">{{ e.name }}</view>
          <view class="grid-desc">{{ e.desc }}</view>
        </view>
      </view>
    </view>

    <view class="card">
      <view class="row between" style="margin-bottom: 12rpx">
        <view class="card-title" style="margin-bottom: 0">校园公告</view>
        <view class="muted" @click="go('/pages/messages/index')">消息中心 ›</view>
      </view>
      <view v-if="!notices.length" class="empty">暂无公告</view>
      <view v-for="n in notices" :key="n.id" class="notice-item">
        <view class="tag">{{ n.noticeScope || '全校' }}</view>
        <view class="notice-title">{{ n.title }}</view>
        <view class="muted">{{ (n.publishAt || '').toString().replace('T', ' ').slice(0, 16) }}</view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, requireLogin } from '../../utils/request'
import { ROLE_WORKBENCH } from '../../utils/config'

const user = ref({})
const notices = ref([])
const ENTRIES = [
  { key: 'repair', name: '报修服务', desc: '故障报修 上门维修', icon: '修', bg: '#EAF2FF', color: '#1F6FEB', url: '/pages/repair/create' },
  { key: 'venue', name: '场馆预约', desc: '场地时段 在线预约', icon: '馆', bg: 'rgba(14,165,233,.12)', color: '#0369A1', url: '/pages/venue/index' },
  { key: 'activity', name: '活动报名', desc: '校园活动 名额进度', icon: '活', bg: 'rgba(217,119,6,.12)', color: '#B45309', url: '/pages/activity/index' },
  { key: 'lost', name: '失物招领', desc: '拾物寻物 公开启事', icon: '失', bg: 'rgba(22,163,74,.12)', color: '#15803D', url: '/pages/lost/index' },
  { key: 'flea', name: '校园闲置', desc: '好物流转 校内交易', icon: '闲', bg: 'rgba(124,58,237,.12)', color: '#6D28D9', url: '/pages/flea/index' },
  { key: 'errand', name: '跑腿代办', desc: '代取代送 省时省力', icon: '跑', bg: 'rgba(190,18,60,.10)', color: '#BE123C', url: '/pages/errand/index' },
  { key: 'feedback', name: '意见反馈', desc: '咨询建议 投诉表扬', icon: '馈', bg: '#F1F5F9', color: '#334155', url: '/pages/feedback/create' }
]
const WORK_ENTRIES = {
  'dashboard': { key: 'dashboard', name: '服务质量看板', desc: '今日待办与指标', icon: '看', bg: '#EAF2FF', color: '#1F6FEB', url: '/pages/workbench/index' },
  'repair-work': { key: 'repair-work', name: '维修工作台', desc: '接单 到场 完工', icon: '维', bg: '#EAF2FF', color: '#1F6FEB', url: '/pages/workbench/index?tab=repair' },
  'venue-work': { key: 'venue-work', name: '场馆工作台', desc: '预约审核 核销', icon: '馆', bg: 'rgba(14,165,233,.12)', color: '#0369A1', url: '/pages/workbench/index?tab=venue' },
  'activity-work': { key: 'activity-work', name: '活动工作台', desc: '报名审核 签到', icon: '活', bg: 'rgba(217,119,6,.12)', color: '#B45309', url: '/pages/workbench/index?tab=activity' },
  'errand-work': { key: 'errand-work', name: '接单工作台', desc: '抢单 取件 送达', icon: '跑', bg: 'rgba(190,18,60,.10)', color: '#BE123C', url: '/pages/workbench/index?tab=errand' },
  'errand-hall': { key: 'errand-hall', name: '跑腿大厅', desc: '可接订单', icon: '厅', bg: '#F1F5F9', color: '#334155', url: '/pages/errand/index' },
  'feedback-work': { key: 'feedback-work', name: '反馈处理', desc: '受理 回复 回访', icon: '馈', bg: '#F1F5F9', color: '#334155', url: '/pages/workbench/index?tab=feedback' },
  'lost-review': { key: 'lost-review', name: '失物审核', desc: '先审后发', icon: '审', bg: 'rgba(22,163,74,.12)', color: '#15803D', url: '/pages/workbench/index?tab=lost' },
  'flea-review': { key: 'flea-review', name: '闲置审核', desc: '上架与下架', icon: '审', bg: 'rgba(124,58,237,.12)', color: '#6D28D9', url: '/pages/workbench/index?tab=flea' },
  'scan': { key: 'scan', name: '扫码核销', desc: '核销 / 签到', icon: '扫', bg: '#EAF2FF', color: '#1F6FEB', url: '/pages/scan/scan' }
}

const role = computed(() => user.value.userType || '学生')
const entries = computed(() => {
  const conf = ROLE_WORKBENCH[role.value] || ROLE_WORKBENCH['学生']
  const list = conf.entries.map((k) => WORK_ENTRIES[k]).filter(Boolean)
  // 学生/教职工/访客同时展示七类服务入口；工作角色展示工作台入口
  return list.length ? list : ENTRIES
})

function go(url) { uni.navigateTo({ url }) }

onShow(async () => {
  if (!requireLogin()) return
  user.value = uni.getStorageSync('user') || {}
  try { user.value = (await api.get('/auth/me')).user || user.value } catch (e) {}
  try { notices.value = (await api.get('/tenant/notices/active', undefined, { silent: true })) || [] } catch (e) { notices.value = [] }
})
</script>

<style>
.banner { background: linear-gradient(160deg, #1F6FEB, #164FB0); color: #fff; padding: 48rpx 32rpx 36rpx; border-radius: 0 0 32rpx 32rpx; }
.banner-title { font-size: 40rpx; font-weight: 600; }
.banner-sub { font-size: 26rpx; opacity: .88; margin-top: 8rpx; }
.banner-chip { font-size: 24rpx; padding: 10rpx 22rpx; border-radius: 999rpx; background: rgba(255, 255, 255, .18); }
.grid { display: flex; flex-wrap: wrap; }
.grid-item { width: 33.33%; display: flex; flex-direction: column; align-items: center; padding: 16rpx 8rpx; box-sizing: border-box; }
.grid-icon { width: 88rpx; height: 88rpx; border-radius: 24rpx; display: flex; align-items: center; justify-content: center; font-size: 36rpx; font-weight: 600; }
.grid-name { font-size: 26rpx; font-weight: 500; margin-top: 12rpx; }
.grid-desc { font-size: 20rpx; color: #64748B; margin-top: 2rpx; text-align: center; }
.notice-item { padding: 16rpx 0; border-bottom: 1rpx solid #E2E8F0; }
.notice-item:last-child { border-bottom: none; }
.notice-title { font-size: 28rpx; color: #1E293B; margin: 8rpx 0 4rpx; }
</style>
