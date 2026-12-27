<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import ChartBox from '@/components/ChartBox.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtMoney } from '@/utils/format'

const auth = useAuthStore()
const router = useRouter()
const s = ref<any>({})
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    s.value = (await http.get('/platform/dashboard/stats')) || {}
  } catch (e) {
  } finally {
    loading.value = false
  }
}
onMounted(load)

const trendOption = computed(() => {
  const rows: any[] = s.value.revenueTrend || []
  return {
    tooltip: { trigger: 'axis' },
    grid: { left: 60, right: 20, top: 30, bottom: 30 },
    xAxis: { type: 'category', data: rows.map((r) => r.month || r.period || r.name || ''), axisLine: { lineStyle: { color: '#CBD5E1' } }, axisLabel: { color: '#64748B' } },
    yAxis: { type: 'value', splitLine: { lineStyle: { color: '#E2E8F0' } }, axisLabel: { color: '#64748B' } },
    series: [{ name: '实收金额（元）', type: 'bar', barMaxWidth: 28, itemStyle: { color: '#1F6FEB', borderRadius: [4, 4, 0, 0] }, data: rows.map((r) => Number(r.paid ?? r.amount ?? r.revenue ?? 0)) }]
  }
})

const statusOption = computed(() => {
  const data = [
    { name: '试用', value: s.value.trialTenants || 0, itemStyle: { color: '#D97706' } },
    { name: '正常', value: s.value.normalTenants || 0, itemStyle: { color: '#16A34A' } },
    { name: '欠费', value: s.value.arrearsTenants || 0, itemStyle: { color: '#DC2626' } },
    { name: '停用', value: s.value.disabledTenants || 0, itemStyle: { color: '#94A3B8' } },
    { name: '到期', value: s.value.expiredTenants || 0, itemStyle: { color: '#64748B' } }
  ]
  return {
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, textStyle: { color: '#64748B' } },
    series: [{ type: 'pie', radius: ['42%', '68%'], center: ['50%', '44%'], label: { show: false }, data }],
    color: ['#D97706', '#16A34A', '#DC2626', '#94A3B8', '#64748B']
  }
})
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>平台工作台</h1>
        <p>平台运营总览：只展示学校汇总与收入数据，不展示报修单与学生明细；进入学校请使用「只读查看」</p>
      </div>
      <n-button size="small" :loading="loading" @click="load">刷新</n-button>
    </div>

    <div class="kpi-grid">
      <div class="kpi-card">
        <div class="label">学校总数（未归档）</div>
        <div class="value">{{ s.totalTenants || 0 }}<em>所</em></div>
        <div class="hint">活跃（试用/正常/欠费）{{ s.activeTenants || 0 }} 所 · 停用 {{ s.disabledTenants || 0 }} · 到期 {{ s.expiredTenants || 0 }}</div>
      </div>
      <div class="kpi-card">
        <div class="label">试用转化率</div>
        <div class="value">{{ s.trialConversionRate || 0 }}<em>%</em></div>
        <div class="hint">试用 {{ s.trialTenants || 0 }} 所 · 正常付费 {{ s.normalTenants || 0 }} 所 · 欠费 {{ s.arrearsTenants || 0 }} 所</div>
      </div>
      <div class="kpi-card">
        <div class="label">近期实收金额</div>
        <div class="value">¥{{ fmtMoney(s.recentRevenue || 0) }}</div>
        <div class="hint">来自已支付账单；未支付 {{ s.unpaidBills || 0 }} 笔 · 逾期 {{ s.overdueBills || 0 }} 笔</div>
      </div>
      <div class="kpi-card">
        <div class="label">即将到期学校</div>
        <div class="value">{{ (s.expiringTenants || []).length }}<em>所</em></div>
        <div class="hint">30 天内到期或试用结束的学校，请及时跟进续期</div>
      </div>
    </div>

    <div class="two-col mb16">
      <div class="page-card">
        <h2 class="section-title">收入趋势</h2>
        <ChartBox :option="trendOption" height="300px" />
      </div>
      <div class="page-card">
        <h2 class="section-title">学校状态分布</h2>
        <ChartBox :option="statusOption" height="300px" />
      </div>
    </div>

    <div class="page-card">
      <div class="flex-between mb16">
        <h2 class="section-title" style="margin: 0">即将到期学校</h2>
        <n-button size="small" secondary type="primary" @click="router.push('/platform/tenants')">全部学校</n-button>
      </div>
      <div v-if="!(s.expiringTenants || []).length" class="empty-tip">近 30 天暂无到期或试用结束的学校</div>
      <n-table v-else :single-line="false" size="small">
        <thead><tr><th>学校名称</th><th>状态</th><th>套餐</th><th>到期日</th><th>联系人</th><th>操作</th></tr></thead>
        <tbody>
          <tr v-for="t in s.expiringTenants" :key="t.id">
            <td>{{ t.schoolName }}</td>
            <td><StatusTag :text="t.status" /></td>
            <td>{{ t.planName || '—' }}</td>
            <td class="num">{{ t.expireDate || t.trialEndDate || '—' }}</td>
            <td>{{ t.contactName || '—' }} {{ t.contactPhone || '' }}</td>
            <td><n-button size="tiny" secondary type="primary" @click="router.push('/platform/tenants/' + t.id)">查看详情</n-button></td>
          </tr>
        </tbody>
      </n-table>
      <div v-if="auth.readOnly" class="form-hint" style="margin-top: 8px">只读查看模式</div>
    </div>
  </div>
</template>
