<template>
  <view>
    <view class="card">
      <view class="row between">
        <view class="card-title" style="margin-bottom: 0">我的消息 <text class="muted">（未读 {{ unread }}）</text></view>
        <view class="btn-plain mini" @click="readAll">全部已读</view>
      </view>
      <view v-if="!messages.length" class="empty">暂无站内消息</view>
      <view v-for="m in messages" :key="m.id" class="item" @click="markRead(m)">
        <view class="row between">
          <text class="item-title">{{ m.title }}</text>
          <view v-if="m.readFlag === 0" class="dot"></view>
        </view>
        <view class="muted">{{ m.content }}</view>
        <view class="muted">{{ fmt(m.createdAt) }}</view>
      </view>
    </view>

    <view class="card">
      <view class="card-title">校园公告</view>
      <view v-if="!notices.length" class="empty">暂无公告</view>
      <view v-for="n in notices" :key="n.id" class="item">
        <view class="row between"><text class="item-title">{{ n.title }}</text><view class="tag">{{ n.noticeScope || '全校' }}</view></view>
        <view class="muted">{{ n.content }}</view>
        <view class="muted">{{ fmt(n.publishAt) }}</view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, requireLogin } from '../../utils/request'

const messages = ref([])
const notices = ref([])
const unread = ref(0)

function fmt(v) { return v ? String(v).replace('T', ' ').slice(0, 16) : '' }
async function load() {
  try {
    const res = await api.get('/tenant/messages/mine', { page: 1, size: 30 })
    messages.value = res.list || []
  } catch (e) { messages.value = [] }
  try { unread.value = ((await api.get('/tenant/messages/unread-count', undefined, { silent: true })) || {}).count || 0 } catch (e) {}
  try { notices.value = (await api.get('/tenant/notices/active', undefined, { silent: true })) || [] } catch (e) { notices.value = [] }
}
async function markRead(m) {
  if (m.readFlag === 0) {
    try { await api.post(`/tenant/messages/${m.id}/read`, {}, { silent: true }); m.readFlag = 1; unread.value = Math.max(0, unread.value - 1) } catch (e) {}
  }
}
async function readAll() {
  try { await api.post('/tenant/messages/read-all', {}); uni.showToast({ title: '已全部标记为已读', icon: 'success' }); load() } catch (e) {}
}
onShow(() => { if (requireLogin()) load() })
</script>

<style>
.item { padding: 20rpx 0; border-bottom: 1rpx solid #E2E8F0; }
.item:last-child { border-bottom: none; }
.item-title { font-size: 28rpx; font-weight: 500; }
.dot { width: 16rpx; height: 16rpx; border-radius: 50%; background: #DC2626; flex-shrink: 0; }
.mini { height: 60rpx; line-height: 60rpx; padding: 0 22rpx; font-size: 24rpx; }
.btn-plain.mini { width: auto; }
</style>
