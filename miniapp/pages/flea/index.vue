<template>
  <view>
    <view class="card">
      <view class="card-title">校园闲置</view>
      <view class="muted">校内好物流转：发布需审核，违禁词与 24 小时发布上限由服务端拦截；已下架物品不可留言。发布与编辑请在小程序闲置表单或电脑端完成。</view>
    </view>
    <view class="card">
      <view v-if="!list.length" class="empty">暂无在售闲置</view>
      <view v-for="it in list" :key="it.id" class="item">
        <view class="row between"><text class="item-title">{{ it.title }}</text><view class="tag">{{ it.status }}</view></view>
        <view class="muted">{{ it.category }} · {{ it.conditionLevel }} · {{ it.tradeLocation || '' }}</view>
        <view class="price">¥{{ it.price }}</view>
        <view class="muted">{{ it.description }}</view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, requireLogin } from '../../utils/request'

const list = ref([])
async function load() {
  try { list.value = ((await api.get('/tenant/flea/list', { size: 30 }, { silent: true })) || {}).list || [] } catch (e) { list.value = [] }
}
onShow(() => { if (requireLogin()) load() })
</script>

<style>
.item { padding: 20rpx 0; border-bottom: 1rpx solid #E2E8F0; }
.item:last-child { border-bottom: none; }
.item-title { font-size: 30rpx; font-weight: 500; }
.price { color: #DC2626; font-size: 32rpx; font-weight: 600; margin: 6rpx 0; font-variant-numeric: tabular-nums; }
</style>
