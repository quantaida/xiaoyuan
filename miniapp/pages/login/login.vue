<template>
  <view class="login-page">
    <view class="hero">
      <view class="hero-title">校园综合服务平台</view>
      <view class="hero-sub">一个入口办理报修、场馆、活动、失物、闲置、跑腿与反馈</view>
    </view>
    <view class="card">
      <view class="card-title">登录学校账号</view>
      <view class="field">
        <view class="field-label">选择学校</view>
        <picker :range="schoolNames" :value="schoolIndex" @change="onSchoolChange">
          <view class="input picker">{{ schoolIndex >= 0 ? schoolNames[schoolIndex] : '输入学校名称搜索或点击加载学校列表' }}</view>
        </picker>
        <view class="search-row">
          <input class="input search-input" v-model="keyword" placeholder="搜索学校名称" confirm-type="search" @confirm="loadSchools" />
          <view class="btn-plain search-btn" @click="loadSchools">搜索</view>
        </view>
      </view>
      <view class="field">
        <view class="field-label">账号</view>
        <input class="input" v-model="form.username" placeholder="学号 / 工号 / 账号" maxlength="40" />
      </view>
      <view class="field">
        <view class="field-label">密码</view>
        <input class="input" v-model="form.password" password placeholder="请输入密码" maxlength="64" />
      </view>
      <view class="field">
        <view class="field-label">图形验证码</view>
        <view class="row gap">
          <input class="input captcha-input" v-model="form.captchaCode" placeholder="请输入验证码" maxlength="6" />
          <image v-if="captchaImg" class="captcha-img" :src="captchaImg" mode="aspectFit" @click="loadCaptcha" />
          <view v-else class="btn-plain captcha-btn" @click="loadCaptcha">获取验证码</view>
        </view>
      </view>
      <view class="btn-primary" @click="submit">{{ submitting ? '登录中…' : '登 录' }}</view>
      <view class="muted tip">未绑定学号/工号的同学登录后可继续完成实名绑定；微信一键登录需在微信公众平台配置 AppID 后启用（当前为占位）。</view>
      <view class="row gap" style="margin-top: 20rpx">
        <view class="btn-plain" style="flex:1" @click="wechatLogin">微信登录（占位）</view>
        <view class="btn-plain" style="flex:1" @click="guest">先逛逛（门户）</view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { api } from '../../utils/request'

const schools = ref([])
const schoolIndex = ref(-1)
const keyword = ref('')
const captchaImg = ref('')
const submitting = ref(false)
const form = reactive({ tenantId: null, username: '', password: '', captchaId: '', captchaCode: '' })
const schoolNames = computed(() => schools.value.map((s) => s.schoolName))

async function loadSchools() {
  try {
    const res = await api.get('/auth/tenants', { keyword: keyword.value || undefined, page: 1, size: 50 }, { silent: true })
    schools.value = res.list || []
    if (!schools.value.length) uni.showToast({ title: '未找到匹配的学校', icon: 'none' })
  } catch (e) {}
}

function onSchoolChange(e) {
  schoolIndex.value = Number(e.detail.value)
  const s = schools.value[schoolIndex.value]
  form.tenantId = s ? s.id : null
  form.captchaCode = ''
  captchaImg.value = ''
  loadCaptcha()
}

async function loadCaptcha() {
  if (!form.tenantId) return uni.showToast({ title: '请先选择学校', icon: 'none' })
  try {
    const res = await api.get('/auth/captcha', { scope: String(form.tenantId) }, { silent: true })
    form.captchaId = res.captchaId
    captchaImg.value = res.image
    form.captchaCode = ''
  } catch (e) {}
}

async function submit() {
  if (!form.tenantId) return uni.showToast({ title: '请先选择学校', icon: 'none' })
  if (!form.username.trim()) return uni.showToast({ title: '请输入账号', icon: 'none' })
  if (!form.password) return uni.showToast({ title: '请输入密码', icon: 'none' })
  if (!form.captchaCode.trim()) return uni.showToast({ title: '请输入图形验证码', icon: 'none' })
  submitting.value = true
  try {
    const d = await api.post('/auth/tenant/login', {
      tenantId: form.tenantId, username: form.username.trim(), password: form.password,
      captchaId: form.captchaId, captchaCode: form.captchaCode.trim()
    })
    if (d.mustChangePwd) {
      uni.showModal({ title: '需要修改初始密码', content: '首次登录请先在电脑端学校后台修改初始密码后再使用小程序。', showCancel: false })
      return
    }
    uni.setStorageSync('token', d.token)
    uni.setStorageSync('user', d.user || {})
    uni.reLaunch({ url: '/pages/index/index' })
  } catch (e) {
    if (form.tenantId) loadCaptcha()
  } finally {
    submitting.value = false
  }
}

function wechatLogin() {
  // 预留：wx.login 获取 code → POST /api/auth/wechat/login（需配置小程序 AppID / AppSecret 后启用）
  uni.showToast({ title: '微信登录需配置小程序 AppID 与 Secret 后启用', icon: 'none' })
}

function guest() {
  // #ifdef H5
  window.location.href = 'https://www.quantaida.cloud/'
  // #endif
  // #ifndef H5
  uni.showToast({ title: '请使用学校账号登录，访客可浏览门户', icon: 'none' })
  // #endif
}

onLoad(() => loadSchools())
</script>

<style>
.login-page { min-height: 100vh; background: #F8FAFC; padding-bottom: 40rpx; }
.hero { background: linear-gradient(160deg, #1F6FEB, #0F172A); color: #fff; padding: 80rpx 40rpx 100rpx; }
.hero-title { font-size: 44rpx; font-weight: 600; }
.hero-sub { font-size: 26rpx; opacity: .86; margin-top: 10rpx; }
.card { margin-top: -50rpx; }
.picker { color: #1E293B; min-height: 40rpx; }
.search-row { display: flex; gap: 12rpx; margin-top: 12rpx; }
.search-input { flex: 1; }
.search-btn { padding: 0 24rpx; height: 72rpx; line-height: 72rpx; }
.captcha-input { flex: 1; }
.captcha-img { width: 200rpx; height: 72rpx; border-radius: 12rpx; border: 1rpx solid #E2E8F0; background: #EAF2FF; }
.captcha-btn { padding: 0 20rpx; height: 72rpx; line-height: 72rpx; font-size: 24rpx; }
.tip { margin-top: 16rpx; }
</style>
