<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http } from '@/api/http'
import ChartBox from '@/components/ChartBox.vue'
import StatusTag from '@/components/StatusTag.vue'

const days = ref(7)
const q = ref<any>({})
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    q.value = (await http.get('/tenant/dashboard/quality', { days: days.value })) || {}
  } catch (e) {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

onMounted(load)

const trendOption = computed(() => {
  const trend: any[] = q.value.trend || []
  return {
    tooltip: { trigger: 'axis' },
    legend: { data: ['报修', '场馆预约', '活动报名', '跑腿', '意见反馈'], top: 0, textStyle: { color: '#64748B' } },
    grid: { left: 40, right: 20, top: 44, bottom: 32 },
    xAxis: { type: 'category', data: trend.map((t) => t.date), axisLine: { lineStyle: { color: '#CBD5E1' } }, axisLabel: { color: '#64748B' } },
    yAxis: { type: 'value', minInterval: 1, splitLine: { lineStyle: { color: '#E2E8F0' } }, axisLabel: { color: '#64748B' } },
    color: ['#1F6FEB', '#0EA5E9', '#D97706', '#16A34A', '#7C3AED'],
    series: [
      { name: '报修', type: 'bar', stack: 'total', barMaxWidth: 22, data: trend.map((t) => t.repair) },
      { name: '场馆预约', type: 'bar', stack: 'total', barMaxWidth: 22, data: trend.map((t) => t.venue) },
      { name: '活动报名', type: 'bar', stack: 'total', barMaxWidth: 22, data: trend.map((t) => t.activity) },
      { name: '跑腿', type: 'bar', stack: 'total', barMaxWidth: 22, data: trend.map((t) => t.errand) },
      { name: '意见反馈', type: 'bar', stack: 'total', barMaxWidth: 22, data: trend.map((t) => t.feedback) }
    ]
  }
})
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>服务质量看板</h1>
        <p>统计周期 {{ q.startDate || '' }} 至 {{ q.endDate || '' }}，覆盖报修、场馆、活动、跑腿、反馈与评价六类指标</p>
      </div>
      <n-space align="center">
        <n-radio-group v-model:value="days" size="small" @update:value="load">
          <n-radio-button :value="7">近 7 天</n-radio-button>
          <n-radio-button :value="30">近 30 天</n-radio-button>
          <n-radio-button :value="90">近 90 天</n-radio-button>
        </n-radio-group>
        <n-button size="small" :loading="loading" @click="load">刷新</n-button>
      </n-space>
    </div>

    <div class="kpi-grid">
      <div class="kpi-card">
        <div class="label">报修完成与超时</div>
        <div class="value">{{ q.repair ? q.repair.total : 0 }}<em>单</em></div>
        <div class="hint">完成 {{ q.repair ? q.repair.done : 0 }} · 超时率 {{ q.repair ? q.repair.timeoutRate : 0 }}%</div>
      </div>
      <div class="kpi-card">
        <div class="label">场馆核销与爽约</div>
        <div class="value">{{ q.venue ? q.venue.checkedIn : 0 }}<em>单已核销</em></div>
        <div class="hint">预约 {{ q.venue ? q.venue.total : 0 }} · 爽约 {{ q.venue ? q.venue.noShow : 0 }}</div>
      </div>
      <div class="kpi-card">
        <div class="label">活动签到率</div>
        <div class="value">{{ q.activity ? q.activity.checkinRate : 0 }}<em>%</em></div>
        <div class="hint">活动 {{ q.activity ? q.activity.total : 0 }} 场 · 报名 {{ q.activity ? q.activity.signups : 0 }} 人</div>
      </div>
      <div class="kpi-card">
        <div class="label">意见反馈办结</div>
        <div class="value">{{ q.feedback ? q.feedback.total : 0 }}<em>件</em></div>
        <div class="hint">已回复/办结 {{ q.feedback ? q.feedback.replied : 0 }} · 超时 {{ q.feedback ? q.feedback.overdue : 0 }} · 升级 {{ q.feedback ? q.feedback.escalated : 0 }}</div>
      </div>
    </div>

    <div class="page-card mb16">
      <h2 class="section-title">近 7 天各类业务量</h2>
      <ChartBox :option="trendOption" height="340px" />
    </div>

    <div class="two-col">
      <div class="page-card">
        <h2 class="section-title">超时 / 升级清单</h2>
        <div v-if="!q.alerts || !q.alerts.length" class="empty-tip">暂无超时或升级事项</div>
        <n-table v-else :single-line="false" size="small">
          <thead><tr><th>业务类型</th><th>单号</th><th>当前事项</th><th>级别</th></tr></thead>
          <tbody>
            <tr v-for="(a, i) in q.alerts" :key="i">
              <td>{{ a.type }}</td><td class="num">{{ a.bizNo }}</td><td>{{ a.title }}</td><td><StatusTag :text="a.level" /></td>
            </tr>
          </tbody>
        </n-table>
      </div>
      <div class="page-card">
        <h2 class="section-title">指标说明</h2>
        <n-table :single-line="false" size="small">
          <thead><tr><th>指标</th><th>口径</th></tr></thead>
          <tbody>
            <tr><td>报修超时率</td><td>超时标记为是的报修单 / 报修单总数</td></tr>
            <tr><td>场馆爽约</td><td>开场后 15 分钟未核销自动记爽约并释放时段，累计 3 次限制预约 7 天</td></tr>
            <tr><td>活动签到率</td><td>已签到人数 / 报名成功（含未签到）人数</td></tr>
            <tr><td>跑腿完成</td><td>状态为已完成的跑腿订单数</td></tr>
            <tr><td>反馈超时/升级</td><td>24 小时未受理或 48 小时未回复的反馈单自动标记超时/升级并在看板标红</td></tr>
            <tr><td>满意度</td><td>评分 ≥ 4 星的已展示评价占比，展示前经运营审核</td></tr>
          </tbody>
        </n-table>
      </div>
    </div>
  </div>
</template>
