<template>
  <view>
    <view class="card">
      <view class="card-title">意见反馈</view>
      <view class="muted" style="margin-bottom: 20rpx">五类反馈：设施报修类意见 / 服务态度类意见 / 收费类意见 / 安全类意见 / 其他；非匿名必须留联系方式；同账号 24 小时最多 5 条。</view>
      <view class="field">
        <view class="field-label">反馈类型 <text class="req">*</text></view>
        <picker :range="TYPES" :value="typeIndex" @change="typeIndex = Number($event.detail.value)">
          <view class="input picker">{{ TYPES[typeIndex] }}</view>
        </picker>
      </view>
      <view class="field">
        <view class="field-label">涉及的部门（选填）</view>
        <input class="input" v-model="form.involvedDept" placeholder="不确定可留空" maxlength="60" />
      </view>
      <view class="field">
        <view class="field-label">反馈内容 <text class="req">*</text></view>
        <textarea class="textarea" v-model="form.content" placeholder="请详细描述您遇到的问题或建议（5–1000 字）" maxlength="1000" />
      </view>
      <view class="field">
        <view class="field-label">现场照片（选填，最多 6 张）</view>
        <view class="row gap" style="flex-wrap: wrap">
          <image v-for="(p, i) in photos" :key="i" class="photo" :src="p" mode="aspectFill" />
          <view v-if="photos.length < 6" class="photo-add" @click="choose">+ 上传</view>
        </view>
      </view>
      <view class="field row between">
        <view><view class="field-label" style="margin-bottom: 0">匿名提交</view><view class="muted">匿名反馈不展示身份，仅审计可查</view></view>
        <switch :checked="form.anonymous" @change="form.anonymous = $event.detail.value" color="#1F6FEB" />
      </view>
      <view class="field">
        <view class="field-label">联系人 <text class="req">*</text></view>
        <input class="input" v-model="form.contactName" placeholder="称呼" maxlength="30" />
      </view>
      <view class="field">
        <view class="field-label">手机号 <text class="req">*</text></view>
        <input class="input" v-model="form.contactPhone" type="number" placeholder="11 位手机号，用于接收回复" maxlength="11" />
      </view>
      <view class="btn-primary" @click="submit">{{ submitting ? '提交中…' : '提交反馈' }}</view>
      <view v-if="result.feedbackNo" class="result">
        <view class="result-title">提交成功</view>
        <view>反馈单号：<text class="num">{{ result.feedbackNo }}</text></view>
        <view>查询码：<text class="num">{{ result.queryCode }}</text>（请妥善保存，用于查询办理进度）</view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { onLoad, onUnload } from '@dcloudio/uni-app'
import { reactive, ref, watch } from 'vue'
import { api, requireLogin } from '../../utils/request'
import { clearDraft, loadDraft, saveDraft } from '../../utils/draft'
import { uploadMany } from '../../utils/upload'

const DRAFT_KEY = 'feedback-create'
const TYPES = ['设施报修类意见', '服务态度类意见', '收费类意见', '安全类意见', '其他']
const typeIndex = ref(0)
const form = reactive({ feedbackType: TYPES[0], involvedDept: '', content: '', contactName: '', contactPhone: '', anonymous: false })
const photos = ref([])
const submitting = ref(false)
const result = reactive({ feedbackNo: '', queryCode: '' })

function choose() {
  uni.chooseImage({
    count: 6 - photos.value.length, sizeType: ['compressed'],
    async success(async (img) {
      try {
        uni.showLoading({ title: '上传中…' })
        const urls = await uploadMany(img.tempFilePaths, 'feedback')
        photos.value = [...photos.value, ...urls]
      } catch (e) {} finally { uni.hideLoading() }
    })
  })
}

watch(() => typeIndex.value, (i) => { form.feedbackType = TYPES[i] })
watch([() => form.feedbackType, () => form.involvedDept, () => form.content, () => form.contactName, () => form.contactPhone, () => form.anonymous, photos], () => {
  saveDraft(DRAFT_KEY, { ...form, photos: photos.value })
}, { deep: true })
onUnload(() => { if (!result.feedbackNo) saveDraft(DRAFT_KEY, { ...form, photos: photos.value }) })

async function submit() {
  if (!form.content.trim() || form.content.trim().length < 5) return uni.showToast({ title: '反馈内容至少填写 5 个字', icon: 'none' })
  if (!form.contactName.trim()) return uni.showToast({ title: '请填写联系人', icon: 'none' })
  if (!/^1\d{10}$/.test(form.contactPhone || '')) return uni.showToast({ title: '请填写正确的 11 位手机号', icon: 'none' })
  submitting.value = true
  try {
    const res = await api.post('/tenant/feedback/submit', { ...form, photos: photos.value })
    clearDraft(DRAFT_KEY)
    result.feedbackNo = (res && res.feedbackNo) || ''
    result.queryCode = (res && res.queryCode) || ''
    uni.showToast({ title: '反馈已提交', icon: 'success' })
  } catch (e) {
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
    const idx = TYPES.indexOf(form.feedbackType)
    typeIndex.value = idx >= 0 ? idx : 0
  }
  try {
    const me = await api.get('/auth/me', undefined, { silent: true })
    const u = me.user || {}
    if (!form.contactName) form.contactName = u.realName || ''
    if (!form.contactPhone) form.contactPhone = u.phone || ''
  } catch (e) {}
})
</script>

<style>
.req { color: #DC2626; }
.picker { color: #1E293B; }
.photo { width: 160rpx; height: 160rpx; border-radius: 12rpx; border: 1rpx solid #E2E8F0; }
.photo-add { width: 160rpx; height: 160rpx; border-radius: 12rpx; border: 1rpx dashed #CBD5E1; display: flex; align-items: center; justify-content: center; color: #64748B; font-size: 24rpx; }
.result { margin-top: 24rpx; padding: 24rpx; border-radius: 16rpx; background: rgba(22, 163, 74, .1); color: #166534; font-size: 26rpx; }
.result-title { font-weight: 600; margin-bottom: 8rpx; }
.num { font-variant-numeric: tabular-nums; font-weight: 600; }
</style>
