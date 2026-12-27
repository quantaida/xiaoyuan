<template>
  <view>
    <view class="card">
      <view class="card-title">我要报修</view>
      <view class="muted" style="margin-bottom: 20rpx">位置、故障类型、描述为必填；同一房间同类型 24 小时内重复提交将提示并入原单。草稿自动暂存，断网后再次进入可恢复。</view>
      <view class="field">
        <view class="field-label">楼宇 <text class="req">*</text></view>
        <input class="input" v-model="form.building" placeholder="如：1 号教学楼" maxlength="40" />
      </view>
      <view class="field">
        <view class="field-label">房间号 <text class="req">*</text></view>
        <input class="input" v-model="form.room" placeholder="如：305" maxlength="30" />
      </view>
      <view class="field">
        <view class="field-label">故障类型 <text class="req">*</text></view>
        <picker :range="faultNames" :value="faultIndex" @change="onFault">
          <view class="input picker">{{ faultIndex >= 0 ? faultNames[faultIndex] : '请选择故障类型' }}</view>
        </picker>
      </view>
      <view class="field">
        <view class="field-label">问题描述 <text class="req">*</text></view>
        <textarea class="textarea" v-model="form.description" placeholder="请描述故障现象，便于师傅携带工具与材料" maxlength="500" />
      </view>
      <view class="field">
        <view class="field-label">现场照片（选填，最多 4 张，自动压缩至 ≤1MB/张）</view>
        <view class="row gap" style="flex-wrap: wrap">
          <image v-for="(p, i) in photos" :key="i" class="photo" :src="p" mode="aspectFill" />
          <view v-if="photos.length < 4" class="photo-add" @click="choose">+ 上传</view>
        </view>
      </view>
      <view class="field">
        <view class="field-label">期望上门时间（选填）</view>
        <input class="input" v-model="form.expectTime" placeholder="如：今天下午 15:00 后" maxlength="40" />
      </view>
      <view class="btn-primary" @click="submit">{{ submitting ? '提交中…' : '提交报修' }}</view>
      <view v-if="draftTip" class="muted" style="margin-top: 12rpx">已恢复上次未提交的草稿，提交成功后自动清除。</view>
    </view>
  </view>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { onLoad, onUnload } from '@dcloudio/uni-app'
import { api, requireLogin } from '../../utils/request'
import { clearDraft, loadDraft, saveDraft } from '../../utils/draft'
import { uploadMany } from '../../utils/upload'

const DRAFT_KEY = 'repair-create'
const form = reactive({ building: '', room: '', faultType: '', description: '', expectTime: '', photos: [] })
const photos = ref([])
const faults = ref([])
const faultIndex = ref(-1)
const submitting = ref(false)
const draftTip = ref(false)
const faultNames = computed(() => faults.value.map((f) => f.itemLabel))

function onFault(e) {
  faultIndex.value = Number(e.detail.value)
  form.faultType = faults.value[faultIndex.value] ? faults.value[faultIndex.value].itemLabel : ''
}
function choose() {
  uni.chooseImage({
    count: 4 - photos.value.length, sizeType: ['compressed'],
    async success(async (img) {
      try {
        uni.showLoading({ title: '上传中…' })
        const urls = await uploadMany(img.tempFilePaths, 'repair')
        photos.value = [...photos.value, ...urls]
      } catch (e) {} finally { uni.hideLoading() }
    })
  })
}

let timer = null
watch([() => form.building, () => form.room, () => form.faultType, () => form.description, () => form.expectTime, photos], () => {
  saveDraft(DRAFT_KEY, { ...form, photos: photos.value })
}, { deep: true })

function persistNow() { saveDraft(DRAFT_KEY, { ...form, photos: photos.value }) }
onUnload(persistNow)

async function submit() {
  if (!form.building.trim()) return uni.showToast({ title: '请填写楼宇', icon: 'none' })
  if (!form.room.trim()) return uni.showToast({ title: '请填写房间号', icon: 'none' })
  if (!form.faultType) return uni.showToast({ title: '请选择故障类型', icon: 'none' })
  if (!form.description.trim()) return uni.showToast({ title: '请填写问题描述', icon: 'none' })
  submitting.value = true
  try {
    const res = await api.post('/tenant/repair/submit', { ...form, photos: photos.value })
    clearDraft(DRAFT_KEY)
    uni.showToast({ title: (res && res.message) || '报修已提交', icon: 'none' })
    setTimeout(() => uni.navigateBack(), 1200)
  } catch (e) {
    persistNow()
  } finally {
    submitting.value = false
  }
}

onLoad(async () => {
  if (!requireLogin()) return
  const draft = loadDraft(DRAFT_KEY)
  if (draft && draft.data) {
    Object.assign(form, draft.data)
    photos.value = draft.data.photos || []
    draftTip.value = true
  }
  try {
    faults.value = (await api.get('/tenant/dicts/repair_fault_type', undefined, { silent: true })) || []
    const idx = faults.value.findIndex((f) => f.itemLabel === form.faultType)
    if (idx >= 0) faultIndex.value = idx
  } catch (e) {}
})
</script>

<style>
.req { color: #DC2626; }
.picker { color: #1E293B; }
.photo { width: 160rpx; height: 160rpx; border-radius: 12rpx; border: 1rpx solid #E2E8F0; }
.photo-add { width: 160rpx; height: 160rpx; border-radius: 12rpx; border: 1rpx dashed #CBD5E1; display: flex; align-items: center; justify-content: center; color: #64748B; font-size: 24rpx; }
</style>
