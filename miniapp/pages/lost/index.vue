<template>
  <view>
    <view class="card">
      <view class="row between">
        <view class="card-title" style="margin-bottom: 0">失物招领</view>
        <view class="btn-plain mini" @click="showForm = !showForm">{{ showForm ? '收起发布' : '发布启事' }}</view>
      </view>
      <view class="muted" style="margin-top: 8rpx">拾物 / 寻物两类启事先审后发；待审核内容仅本人可见；认领确认后状态为「已认领」。</view>
    </view>

    <view class="card" v-if="showForm">
      <view class="card-title">发布失物招领启事</view>
      <view class="field">
        <view class="field-label">启事类型</view>
        <picker :range="TYPES" :value="typeIndex" @change="typeIndex = Number($event.detail.value)">
          <view class="input picker">{{ TYPES[typeIndex] }}</view>
        </picker>
      </view>
      <view class="field"><view class="field-label">物品名称</view><input class="input" v-model="form.itemName" placeholder="如：黑色雨伞" maxlength="40" /></view>
      <view class="field"><view class="field-label">地点</view><input class="input" v-model="form.location" placeholder="如：图书馆三楼" maxlength="60" /></view>
      <view class="field"><view class="field-label">拾到/丢失时间</view><input class="input" v-model="form.lostTime" placeholder="如：今天上午 10 点左右" maxlength="40" /></view>
      <view class="field"><view class="field-label">详细描述</view><textarea class="textarea" v-model="form.description" placeholder="请描述物品特征，便于核实认领" maxlength="500" /></view>
      <view class="field row between">
        <view class="field-label" style="margin-bottom: 0">公开联系方式</view>
        <switch :checked="form.contactPublic" @change="form.contactPublic = $event.detail.value" color="#1F6FEB" />
      </view>
      <view class="btn-primary" @click="publish">提交审核</view>
    </view>

    <view class="card">
      <view class="card-title">最新启事</view>
      <view v-if="!list.length" class="empty">暂无启事</view>
      <view v-for="it in list" :key="it.id" class="item">
        <view class="row between"><text class="item-title">{{ it.itemName }}</text><view class="tag">{{ it.itemType === '拾物' ? '拾物招领' : '寻物启事' }} · {{ it.status }}</view></view>
        <view class="muted">{{ it.location }} · {{ it.lostTime || '' }}</view>
        <view class="muted">{{ it.description }}</view>
        <view class="muted">发布人：{{ it.publisherName }}{{ it.contactPublic === 1 && it.contactPhone ? ' · ' + it.contactPhone : ' · 联系方式未公开' }}</view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, requireLogin } from '../../utils/request'

const TYPES = ['拾物', '寻物']
const typeIndex = ref(0)
const showForm = ref(false)
const list = ref([])
const form = reactive({ itemType: '拾物', itemName: '', location: '', lostTime: '', description: '', contactPublic: false })

async function load() {
  try { list.value = ((await api.get('/tenant/lost/list', { size: 30 }, { silent: true })) || {}).list || [] } catch (e) { list.value = [] }
}
async function publish() {
  form.itemType = TYPES[typeIndex.value]
  if (!form.itemName.trim()) return uni.showToast({ title: '请填写物品名称', icon: 'none' })
  if (!form.location.trim()) return uni.showToast({ title: '请填写地点', icon: 'none' })
  if (!form.description.trim()) return uni.showToast({ title: '请填写详细描述', icon: 'none' })
  try {
    await api.post('/tenant/lost/publish', { ...form, contactPublic: form.contactPublic ? 1 : 0, photos: [] })
    uni.showToast({ title: '已提交，等待审核', icon: 'success' })
    Object.assign(form, { itemName: '', location: '', lostTime: '', description: '', contactPublic: false })
    showForm.value = false
    load()
  } catch (e) {}
}
onShow(() => { if (requireLogin()) load() })
</script>

<style>
.picker { color: #1E293B; }
.item { padding: 20rpx 0; border-bottom: 1rpx solid #E2E8F0; }
.item:last-child { border-bottom: none; }
.item-title { font-size: 30rpx; font-weight: 500; }
.mini { height: 60rpx; line-height: 60rpx; padding: 0 22rpx; font-size: 24rpx; }
.btn-plain.mini { width: auto; }
</style>
