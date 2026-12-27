<script>
export default {
  onLaunch() {
    // 启动时恢复登录态；未登录由各页面守卫跳转到登录页
    const token = uni.getStorageSync('token')
    if (!token) {
      this.globalData = { token: '' }
    } else {
      this.globalData = { token }
    }
  },
  globalData: { token: '' }
}
</script>

<style>
page {
  background: #F8FAFC;
  color: #1E293B;
  font-size: 28rpx;
  line-height: 1.6;
  font-family: -apple-system, "PingFang SC", "Microsoft YaHei", "Noto Sans SC", sans-serif;
}
.card {
  background: #fff;
  border: 1rpx solid #E2E8F0;
  border-radius: 16rpx;
  padding: 24rpx;
  margin: 20rpx 24rpx;
  box-shadow: 0 2rpx 4rpx rgba(15, 23, 42, .06);
}
.card-title { font-size: 32rpx; font-weight: 600; color: #0F172A; margin-bottom: 16rpx; }
.muted { color: #64748B; font-size: 24rpx; }
.btn-primary { background: #1F6FEB; color: #fff; border-radius: 12rpx; font-size: 30rpx; height: 88rpx; line-height: 88rpx; text-align: center; }
.btn-plain { background: #EAF2FF; color: #1F6FEB; border-radius: 12rpx; font-size: 28rpx; height: 80rpx; line-height: 80rpx; text-align: center; }
.btn-danger { background: #DC2626; color: #fff; border-radius: 12rpx; font-size: 28rpx; height: 80rpx; line-height: 80rpx; text-align: center; }
.row { display: flex; align-items: center; }
.between { justify-content: space-between; }
.gap { gap: 16rpx; }
.tag { display: inline-block; padding: 2rpx 14rpx; border-radius: 8rpx; font-size: 22rpx; background: #EAF2FF; color: #1A5FD0; }
.tag-warn { background: rgba(217, 119, 6, .12); color: #B45309; }
.tag-ok { background: rgba(22, 163, 74, .12); color: #15803D; }
.tag-danger { background: rgba(220, 38, 38, .10); color: #B91C1C; }
.field { margin-bottom: 20rpx; }
.field-label { font-size: 26rpx; color: #334155; font-weight: 500; margin-bottom: 8rpx; }
.input, .textarea { border: 1rpx solid #CBD5E1; border-radius: 12rpx; padding: 16rpx 20rpx; background: #fff; font-size: 28rpx; width: 100%; box-sizing: border-box; }
.textarea { min-height: 180rpx; }
.empty { text-align: center; color: #64748B; padding: 60rpx 24rpx; font-size: 26rpx; }
</style>
