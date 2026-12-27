<template>
  <view>
    <view class="card">
      <view class="card-title">{{ title }}</view>
      <view class="muted">当前角色：{{ user.userType || '学生' }}{{ roles.length > 1 ? '（可切换工作台）' : '' }}</view>
      <view v-if="roles.length > 1" class="row gap" style="margin-top: 16rpx; flex-wrap: wrap">
        <view v-for="r in roles" :key="r" :class="['role-chip', r === activeRole ? 'active' : '']" @click="switchRole(r)">{{ r }}</view>
      </view>
    </view>

    <view class="card">
      <view class="card-title">待办概览</view>
      <view class="todo-grid">
        <view class="todo-cell" v-for="t in todos" :key="t.key">
          <view class="todo-num" :class="{ hot: t.hot && (todo[t.key] || 0) > 0 }">{{ todo[t.key] ?? 0 }}</view>
          <view class="todo-label">{{ t.label }}</view>
        </view>
      </view>
    </view>

    <view class="card" v-if="tab === 'repair'">
      <view class="row between" style="margin-bottom: 12rpx">
        <view class="card-title" style="margin-bottom: 0">维修单处理</view>
        <view class="btn-plain mini" @click="load">刷新</view>
      </view>
      <view class="muted" style="margin-bottom: 12rpx">待接单 / 维修中 / 待料 / 待验收 的维修单；请按节点上传到场、完工或材料照片</view>
      <view v-if="!list.length" class="empty">暂无需要处理的维修单</view>
      <view v-for="r in list" :key="r.id" class="item">
        <view class="row between"><text class="num">{{ r.orderNo }}</text><view class="tag">{{ r.status }}</view></view>
        <view class="item-title">{{ r.faultType }} · {{ r.building }}{{ r.room }}</view>
        <view class="muted">{{ r.description }}</view>
        <view class="row gap" style="margin-top: 12rpx; flex-wrap: wrap">
          <view v-if="r.status === '已派单'" class="btn-primary mini" @click="act(r, 'accept')">接单</view>
          <view v-if="r.status === '已接单'" class="btn-primary mini" @click="act(r, 'arrive')">到场</view>
          <view v-if="r.status === '维修中'" class="btn-primary mini" @click="goFinish(r)">提交完工</view>
          <view v-if="r.status === '维修中'" class="btn-plain mini" @click="act(r, 'wait-material')">申请待料</view>
          <view v-if="r.status === '待料'" class="btn-primary mini" @click="act(r, 'material-arrive')">材料到货继续</view>
        </view>
      </view>
    </view>

    <view class="card" v-else-if="tab === 'venue'">
      <view class="card-title">场馆预约审核与核销</view>
      <view v-if="!list.length" class="empty">暂无待审核或待核销的预约</view>
      <view v-for="r in list" :key="r.id" class="item">
        <view class="row between"><text class="num">{{ r.bookingNo }}</text><view class="tag">{{ r.status }}</view></view>
        <view class="item-title">{{ r.venueName }} · {{ r.slotDate }} {{ r.startTime }}–{{ r.endTime }}</view>
        <view class="muted">{{ r.userName }} · {{ r.persons || 1 }} 人</view>
        <view class="row gap" style="margin-top: 12rpx">
          <view v-if="r.status === '待审核'" class="btn-primary mini" @click="venueReview(r, true)">审核通过</view>
          <view v-if="r.status === '待审核'" class="btn-danger mini" @click="venueReview(r, false)">驳回</view>
          <view v-if="r.status === '已预约'" class="btn-primary mini" @click="venueCheckin(r)">核销进场</view>
          <view v-if="r.status === '使用中'" class="btn-primary mini" @click="venueFinish(r)">结束使用</view>
        </view>
      </view>
    </view>

    <view class="card" v-else-if="tab === 'activity'">
      <view class="card-title">活动报名审核</view>
      <view v-if="!list.length" class="empty">暂无待审核的报名</view>
      <view v-for="r in list" :key="r.id" class="item">
        <view class="row between"><text class="num">报名 #{{ r.id }}</text><view class="tag">{{ r.status }}</view></view>
        <view class="item-title">{{ r.activityName || r.userName }}</view>
        <view class="muted">{{ r.userName }} {{ r.contactPhone || '' }} · {{ (r.createdAt || '').toString().replace('T', ' ').slice(0, 16) }}</view>
        <view class="row gap" style="margin-top: 12rpx" v-if="r.status === '待审核'">
          <view class="btn-primary mini" @click="signupReview(r, true)">通过</view>
          <view class="btn-danger mini" @click="signupReview(r, false)">驳回</view>
        </view>
      </view>
    </view>

    <view class="card" v-else-if="tab === 'errand'">
      <view class="card-title">接单工作台 · 进行中的订单</view>
      <view v-if="!list.length" class="empty">暂无进行中的接单，去跑腿大厅抢单吧</view>
      <view v-for="r in list" :key="r.id" class="item">
        <view class="row between"><text class="num">{{ r.orderNo || ('#' + r.id) }}</text><view class="tag">{{ r.status }}</view></view>
        <view class="item-title">{{ r.itemDesc }}</view>
        <view class="muted">{{ r.pickupBuilding }} {{ r.pickupDetail }} → {{ r.deliveryBuilding }} {{ r.deliveryDetail }}</view>
        <view class="row gap" style="margin-top: 12rpx">
          <view v-if="r.status === '已接单'" class="btn-primary mini" @click="errandAct(r, 'pickup')">取件并上传凭证</view>
          <view v-if="r.status === '已取件'" class="btn-primary mini" @click="errandAct(r, 'deliver')">送达并上传凭证</view>
        </view>
      </view>
    </view>

    <view class="card" v-else>
      <view class="row between" style="margin-bottom: 12rpx">
        <view class="card-title" style="margin-bottom: 0">{{ tabName }}待处理</view>
        <view class="btn-plain mini" @click="load">刷新</view>
      </view>
      <view v-if="!list.length" class="empty">暂无待处理事项</view>
      <view v-for="r in list" :key="r.id" class="item">
        <view class="row between"><text class="num">{{ r.orderNo || r.feedbackNo || r.bookingNo || ('#' + r.id) }}</text><view class="tag">{{ r.status }}</view></view>
        <view class="item-title">{{ r.activityName || r.venueName || r.itemName || r.title || r.feedbackType || r.faultType || '—' }}</view>
        <view class="muted">{{ r.content || r.description || r.location || '' }}</view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { api, requireLogin } from '../../utils/request'
import { ROLE_WORKBENCH } from '../../utils/config'
import { uploadMany } from '../../utils/upload'

const user = ref({})
const roles = ref([])
const activeRole = ref('')
const tab = ref('repair')
const todo = ref({})
const list = ref([])

const tabNames = { repair: '维修', venue: '场馆预约', activity: '活动报名', errand: '跑腿接单', feedback: '意见反馈', lost: '失物招领审核', flea: '闲置审核' }
const tabName = computed(() => tabNames[tab.value] || '待办')

const TODOS = {
  repair: [
    { key: 'pendingAccept', label: '已派单待接单' }, { key: 'pendingFinishAccept', label: '待验收' }, { key: 'timeoutRepair', label: '超时维修单', hot: true }, { key: 'pendingDispatch', label: '待派单' }
  ],
  venue: [
    { key: 'pendingVenueReview', label: '待审核' }, { key: 'pendingVenueCheckin', label: '今日待核销' }
  ],
  activity: [{ key: 'pendingSignupReview', label: '报名待审核' }, { key: 'pendingActivityReview', label: '活动待审核' }],
  errand: [{ key: 'pendingErrandAppeal', label: '送达待确认' }],
  feedback: [{ key: 'pendingFeedbackAccept', label: '待受理' }, { key: 'pendingFeedbackReply', label: '处理中' }, { key: 'overdueFeedback', label: '超时未回复', hot: true }, { key: 'timeoutRepair', label: '超时告警', hot: true }],
  lost: [{ key: 'pendingLostReview', label: '失物待审核' }],
  flea: [{ key: 'pendingFleaReview', label: '闲置待审核' }]
}
const todos = computed(() => TODOS[tab.value] || TODOS.repair)
const title = computed(() => (ROLE_WORKBENCH[activeRole.value] || {}).title || '工作台')

function switchRole(r) {
  activeRole.value = r
  const conf = ROLE_WORKBENCH[r] || {}
  const first = (conf.entries || []).find((k) => ['repair-work', 'venue-work', 'activity-work', 'errand-work', 'feedback-work', 'lost-review', 'flea-review'].includes(k))
  tab.value = first ? first.split('-')[0] : 'repair'
  if (tab.value === 'lost') tab.value = 'lost'
  load()
}

async function load() {
  try { todo.value = (await api.get('/tenant/dashboard/todo', undefined, { silent: true })) || {} } catch (e) {}
  list.value = []
  try {
    if (tab.value === 'repair') {
      const [a, b, c] = await Promise.all([
        api.get('/tenant/repair/list', { status: '已派单', size: 20 }, { silent: true }),
        api.get('/tenant/repair/list', { status: '已接单', size: 20 }, { silent: true }),
        api.get('/tenant/repair/list', { status: '维修中', size: 20 }, { silent: true })
      ])
      list.value = [...(a.list || []), ...(b.list || []), ...(c.list || [])]
    } else if (tab.value === 'venue') {
      const res = await api.get('/tenant/venue/bookings', { size: 30 }, { silent: true })
      list.value = (res.list || []).filter((x) => ['待审核', '已预约', '使用中'].includes(x.status))
    } else if (tab.value === 'activity') {
      const res = await api.get('/tenant/activity/signups', { status: '待审核', size: 20 }, { silent: true })
      list.value = res.list || []
    } else if (tab.value === 'errand') {
      const res = await api.get('/tenant/errand/list', { mode: 'courier', size: 20 }, { silent: true })
      list.value = (res.list || []).filter((x) => ['已接单', '已取件'].includes(x.status))
    } else if (tab.value === 'feedback') {
      const res = await api.get('/tenant/feedback/list', { size: 20 }, { silent: true })
      list.value = (res.list || []).filter((x) => ['待受理', '处理中'].includes(x.status))
    } else if (tab.value === 'lost') {
      const res = await api.get('/tenant/lost/list', { status: '待审核', size: 20 }, { silent: true })
      list.value = res.list || []
    } else if (tab.value === 'flea') {
      const res = await api.get('/tenant/flea/list', { status: '待审核', size: 20 }, { silent: true })
      list.value = res.list || []
    }
  } catch (e) { list.value = [] }
}

async function act(r, action) {
  try {
    await api.post(`/tenant/repair/${r.id}/${action}`, { photos: [] })
    uni.showToast({ title: '操作成功', icon: 'success' })
    load()
  } catch (e) {}
}

function goFinish(r) {
  uni.showModal({
    title: '提交完工', content: '完工需上传完工照片 ≥1 张并填写工时与材料清单。请在下一步选择照片后提交。', confirmText: '选择照片并完工',
    async success(res) {
      if (!res.confirm) return
      uni.chooseImage({
        count: 3, sizeType: ['compressed'],
        async success(async (img) {
          try {
            uni.showLoading({ title: '上传中…' })
            const urls = await uploadMany(img.tempFilePaths, 'repair')
            await api.post(`/tenant/repair/${r.id}/finish`, { finishPhotos: urls, workHours: 1, materials: '无', materialFee: 0 })
            uni.showToast({ title: '已提交完工，等待验收', icon: 'success' })
            load()
          } catch (e) {} finally { uni.hideLoading() }
        })
      })
    }
  })
}

async function venueReview(r, pass) {
  try { await api.post(`/tenant/venue/bookings/${r.id}/review`, { pass, reason: pass ? '' : '不符合场馆使用规定' }); load() } catch (e) {}
}
async function venueCheckin(r) {
  try { await api.post(`/tenant/venue/bookings/${r.id}/checkin`, {}); uni.showToast({ title: '核销成功', icon: 'success' }); load() } catch (e) {}
}
async function venueFinish(r) {
  try { await api.post(`/tenant/venue/bookings/${r.id}/finish`, {}); load() } catch (e) {}
}
async function signupReview(r, pass) {
  try { await api.post(`/tenant/activity/signups/${r.id}/review`, { pass, reason: pass ? '' : '不符合报名条件' }); load() } catch (e) {}
}
async function errandAct(r, action) {
  uni.chooseImage({
    count: 1, sizeType: ['compressed'],
    async success(async (img) {
      try {
        uni.showLoading({ title: '上传凭证…' })
        const urls = await uploadMany(img.tempFilePaths, 'errand')
        await api.post(`/tenant/errand/${r.id}/${action}`, { photo: urls[0] || '' })
        uni.showToast({ title: '操作成功', icon: 'success' })
        load()
      } catch (e) {} finally { uni.hideLoading() }
    })
  })
}

onLoad((q) => { if (q && q.tab) tab.value = q.tab })
onShow(() => {
  if (!requireLogin()) return
  user.value = uni.getStorageSync('user') || {}
  const rs = user.value.roleNames || []
  roles.value = [user.value.userType, ...rs].filter((x, i, arr) => x && arr.indexOf(x) === i)
  if (!activeRole.value) {
    const conf = ROLE_WORKBENCH[user.value.userType || '学生'] || ROLE_WORKBENCH['学生']
    activeRole.value = user.value.userType || '学生'
    const first = (conf.entries || []).find((k) => ['repair-work', 'venue-work', 'activity-work', 'errand-work', 'feedback-work', 'lost-review', 'flea-review'].includes(k))
    if (first && (!tab.value || tab.value === 'repair')) tab.value = first.replace('-work', '').replace('-review', '')
  }
  load()
})
</script>

<style>
.role-chip { padding: 8rpx 24rpx; border-radius: 999rpx; background: #F1F5F9; color: #334155; font-size: 24rpx; }
.role-chip.active { background: #EAF2FF; color: #1A5FD0; font-weight: 600; }
.todo-grid { display: flex; flex-wrap: wrap; }
.todo-cell { width: 50%; padding: 12rpx 0; box-sizing: border-box; }
.todo-num { font-size: 44rpx; font-weight: 600; color: #0F172A; font-variant-numeric: tabular-nums; }
.todo-num.hot { color: #DC2626; }
.todo-label { font-size: 24rpx; color: #64748B; }
.item { padding: 20rpx 0; border-bottom: 1rpx solid #E2E8F0; }
.item:last-child { border-bottom: none; }
.item-title { font-size: 28rpx; font-weight: 500; margin: 8rpx 0 4rpx; }
.num { font-variant-numeric: tabular-nums; }
.mini { height: 64rpx; line-height: 64rpx; padding: 0 24rpx; font-size: 24rpx; display: inline-block; }
.btn-primary.mini, .btn-plain.mini, .btn-danger.mini { width: auto; }
</style>
