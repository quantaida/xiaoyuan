<template>
  <view>
    <view class="profile-card">
      <view class="avatar">{{ (user.realName || user.username || '我').slice(0, 1) }}</view>
      <view>
        <view class="name">{{ user.realName || user.username }}</view>
        <view class="sub">{{ user.userType || '学生' }} · {{ user.studentNo ? '学号/工号 ' + user.studentNo : '未绑定学号/工号' }}</view>
      </view>
    </view>

    <view class="card">
      <view class="cell" @click="go('/pages/workbench/index')"><text>我的工作台</text><text class="muted">›</text></view>
      <view class="cell" @click="go('/pages/orders/index')"><text>我的单据</text><text class="muted">›</text></view>
      <view class="cell" @click="go('/pages/scan/scan')"><text>扫码核销 / 签到</text><text class="muted">›</text></view>
      <view class="cell" @click="poster"><text>分享小程序 / 生成海报</text><text class="muted">›</text></view>
    </view>

    <view class="card">
      <view class="card-title">账号与绑定</view>
      <view class="muted">· 学号 / 工号绑定：登录后在管理员处登记学号/工号即可完成实名；访客实名登记由学校后台完成。</view>
      <view class="muted">· 微信登录与 UnionID 关联：需在 manifest.json 填写小程序 AppID 并在学校后台「消息配置」启用订阅消息。</view>
      <view class="muted">· 初始口令首次登录必须先在电脑端学校后台修改；修改后全部会话失效需重新登录。</view>
    </view>

    <view style="padding: 24rpx">
      <view class="btn-danger" @click="logout">退出登录</view>
    </view>

    <view v-if="posterShow" class="poster-mask" @click="posterShow = false">
      <view class="poster-card" @click.stop>
        <view class="poster-title">校园综合服务平台</view>
        <view class="poster-sub">{{ user.userType || '学生' }}专属服务入口</view>
        <view class="poster-qr">校</view>
        <view class="muted">长按识别或保存图片分享给好友（正式发布前替换为小程序码）</view>
        <view class="btn-primary" style="margin-top: 20rpx" @click="posterShow = false">知道了</view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { api, requireLogin } from '../../utils/request'

const user = ref({})
const posterShow = ref(false)
function go(url) { uni.navigateTo({ url }) }
function poster() { posterShow.value = true }
function logout() {
  uni.showModal({
    title: '退出登录', content: '确认退出当前账号？', success(res) {
      if (!res.confirm) return
      api.post('/auth/logout', {}, { silent: true }).catch(() => {})
      uni.removeStorageSync('token'); uni.removeStorageSync('user')
      uni.reLaunch({ url: '/pages/login/login' })
    }
  })
}
onShow(async () => {
  if (!requireLogin()) return
  user.value = uni.getStorageSync('user') || {}
  try { user.value = (await api.get('/auth/me')).user || user.value; uni.setStorageSync('user', user.value) } catch (e) {}
})
</script>

<style>
.profile-card { display: flex; align-items: center; gap: 24rpx; padding: 48rpx 32rpx; background: linear-gradient(160deg, #1F6FEB, #164FB0); color: #fff; }
.avatar { width: 104rpx; height: 104rpx; border-radius: 50%; background: rgba(255, 255, 255, .22); display: flex; align-items: center; justify-content: center; font-size: 44rpx; font-weight: 600; }
.name { font-size: 36rpx; font-weight: 600; }
.sub { font-size: 24rpx; opacity: .88; margin-top: 6rpx; }
.cell { display: flex; justify-content: space-between; align-items: center; padding: 26rpx 0; border-bottom: 1rpx solid #E2E8F0; font-size: 28rpx; }
.cell:last-child { border-bottom: none; }
.poster-mask { position: fixed; left: 0; top: 0; right: 0; bottom: 0; background: rgba(15, 23, 42, .55); display: flex; align-items: center; justify-content: center; z-index: 99; }
.poster-card { width: 560rpx; background: #fff; border-radius: 24rpx; padding: 48rpx 32rpx; text-align: center; }
.poster-title { font-size: 40rpx; font-weight: 600; color: #0F172A; }
.poster-sub { font-size: 26rpx; color: #64748B; margin-top: 8rpx; }
.poster-qr { width: 280rpx; height: 280rpx; margin: 32rpx auto; border-radius: 24rpx; background: #EAF2FF; color: #1F6FEB; font-size: 120rpx; font-weight: 700; display: flex; align-items: center; justify-content: center; }
</style>
