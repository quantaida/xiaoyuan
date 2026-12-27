<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import ChartBox from '@/components/ChartBox.vue'
import StatusTag from '@/components/StatusTag.vue'

const auth = useAuthStore()
const router = useRouter()
const todo = ref<any>({})
const quality = ref<any>({})
const loading = ref(false)

const isStaff = computed(() => todo.value.scope !== '本人')

const todoDefs = computed(() => {
  if (isStaff.value) {
    return [
      { key: 'pendingDispatch', label: '报修待派单', to: '/tenant/repairs' },
      { key: 'pendingAccept', label: '报修待接单', to: '/tenant/repairs' },
      { key: 'pendingFinishAccept', label: '报修待验收', to: '/tenant/repairs' },
      { key: 'pendingVenueReview', label: '场馆待审核', to: '/tenant/venues' },
      { key: 'pendingVenueCheckin', label: '今日待核销', to: '/tenant/venues' },
      { key: 'pendingActivityReview', label: '活动待审核', to: '/tenant/activities' },
      { key: 'pendingSignupReview', label: '报名待审核', to: '/tenant/activities' },
      { key: 'pendingFleaReview', label: '闲置待审核', to: '/tenant/flea' },
      { key: 'pendingLostReview', label: '失物待审核', to: '/tenant/lost' },
      { key: 'pendingFeedbackAccept', label: '反馈待受理', to: '/tenant/feedback' },
      { key: 'pendingFeedbackReply', label: '反馈待回复', to: '/tenant/feedback' },
      { key: 'pendingErrandAppeal', label: '跑腿待确认/申诉', to: '/tenant/errand' },
      { key: 'overdueFeedback', label: '超时未回复反馈', to: '/tenant/feedback' },
      { key: 'timeoutRepair', label: '超时未完成报修', to: '/tenant/repairs' }
    ]
  }
  return [
    { key: 'myRepairToAccept', label: '我的报修待验收', to: '/tenant/repairs' },
    { key: 'myRepairOngoing', label: '我的报修进行中', to: '/tenant/repairs' },
    { key: 'myVenueUpcoming', label: '我的场馆预约', to: '/tenant/venues' },
    { key: 'myActivityUpcoming', label: '我的活动报名', to: '/tenant/activities' },
    { key: 'myErrandOngoing', label: '我的跑腿订单', to: '/tenant/errand' },
    { key: 'workerPending', label: '待我处理的维修单', to: '/tenant/repairs' }
  ]
})

const trendOption = computed(() => {
  const trend: any[] = quality.value.trend || []
  return {
    tooltip: { trigger: 'axis' },
    legend: { data: ['报修', '场馆预约', '活动报名', '跑腿', '意见反馈'], top: 0, textStyle: { color: '#64748B' } },
    grid: { left: 36, right: 16, top: 40, bottom: 28 },
    xAxis: { type: 'category', data: trend.map((t) => t.date), axisLine: { lineStyle: { color: '#CBD5E1' } }, axisLabel: { color: '#64748B' } },
    yAxis: { type: 'value', minInterval: 1, splitLine: { lineStyle: { color: '#E2E8F0' } }, axisLabel: { color: '#64748B' } },
    color: ['#1F6FEB', '#0EA5E9', '#D97706', '#16A34A', '#7C3AED'],
    series: [
      { name: '报修', type: 'line', smooth: true, data: trend.map((t) => t.repair), symbolSize: 6 },
      { name: '场馆预约', type: 'line', smooth: true, data: trend.map((t) => t.venue), symbolSize: 6 },
      { name: '活动报名', type: 'line', smooth: true, data: trend.map((t) => t.activity), symbolSize: 6 },
      { name: '跑腿', type: 'line', smooth: true, data: trend.map((t) => t.errand), symbolSize: 6 },
      { name: '意见反馈', type: 'line', smooth: true, data: trend.map((t) => t.feedback), symbolSize: 6 }
    ]
  }
})

async function load() {
  loading.value = true
  try {
    const [t, q] = await Promise.all([http.get('/tenant/dashboard/todo'), http.get('/tenant/dashboard/quality', { days: 7 })])
    todo.value = t || {}
    quality.value = q || {}
  } catch (e) {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>工作台</h1>
        <p>{{ auth.schoolName || '学校后台' }} · {{ todo.scope === '本人' ? '我的待办' : '全校待办' }} · 数据实时统计</p>
      </div>
      <n-space>
        <n-button size="small" :loading="loading" @click="load">刷新</n-button>
        <n-button v-if="!auth.readOnly" size="small" type="primary" secondary @click="router.push('/tenant/quality')">服务质量看板</n-button>
      </n-space>
    </div>

    <div class="kpi-grid">
      <div class="kpi-card">
        <div class="label">近 7 天报修单</div>
        <div class="value">{{ quality.repair ? quality.repair.total : 0 }}<em>单</em></div>
        <div class="hint">已完成 {{ quality.repair ? quality.repair.done : 0 }} 单 · 超时 {{ quality.repair ? quality.repair.timeout : 0 }} 单</div>
      </div>
      <div class="kpi-card">
        <div class="label">场馆预约（近 7 天）</div>
        <div class="value">{{ quality.venue ? quality.venue.total : 0 }}<em>单</em></div>
        <div class="hint">已核销/使用 {{ quality.venue ? quality.venue.checkedIn : 0 }} · 爽约 {{ quality.venue ? quality.venue.noShow : 0 }}</div>
      </div>
      <div class="kpi-card">
        <div class="label">活动签到率</div>
        <div class="value">{{ quality.activity ? quality.activity.checkinRate : 0 }}<em>%</em></div>
        <div class="hint">报名 {{ quality.activity ? quality.activity.signups : 0 }} 人 · 签到 {{ quality.activity ? quality.activity.checkedIn : 0 }} 人</div>
      </div>
      <div class="kpi-card">
        <div class="label">服务满意度</div>
        <div class="value">{{ quality.evaluation ? quality.evaluation.satisfactionRate : 0 }}<em>%</em></div>
        <div class="hint">平均 {{ quality.evaluation ? quality.evaluation.avgScore : 0 }} 分 · 评价 {{ quality.evaluation ? quality.evaluation.count : 0 }} 条</div>
      </div>
    </div>

    <div class="page-card mb16">
      <div class="flex-between mb16">
        <h2 class="section-title" style="margin: 0">今日待办</h2>
        <n-tag v-if="todo.timeoutAlerts > 0" type="error" size="small">超时告警 {{ todo.timeoutAlerts }} 项</n-tag>
        <n-tag v-else type="success" size="small">暂无超时告警</n-tag>
      </div>
      <div class="todo-grid">
        <div v-for="t in todoDefs" :key="t.key" class="todo-item" @click="router.push(t.to)">
          <span class="name">{{ t.label }}</span>
          <span class="cnt" :class="{ hot: (todo[t.key] || 0) > 0 && (t.key.startsWith('overdue') || t.key.startsWith('timeout') || t.key === 'pendingDispatch' || t.key === 'pendingFeedbackAccept') }">{{ todo[t.key] ?? 0 }}</span>
        </div>
      </div>
    </div>

    <div class="two-col">
      <div class="page-card">
        <h2 class="section-title">近 7 天业务量趋势</h2>
        <ChartBox :option="trendOption" height="320px" />
      </div>
      <div class="page-card">
        <h2 class="section-title">超时与升级提醒</h2>
        <div v-if="!quality.alerts || !quality.alerts.length" class="empty-tip">暂无超时或升级事项，各项服务运行平稳</div>
        <n-table v-else :single-line="false" size="small">
          <thead>
            <tr><th>类型</th><th>单号</th><th>事项</th><th>级别</th></tr>
          </thead>
          <tbody>
            <tr v-for="(a, i) in quality.alerts" :key="i">
              <td>{{ a.type }}</td>
              <td class="num">{{ a.bizNo }}</td>
              <td>{{ a.title }}</td>
              <td><StatusTag :text="a.level" /></td>
            </tr>
          </tbody>
        </n-table>
      </div>
    </div>
  </div>
</template>
