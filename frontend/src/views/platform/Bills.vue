<script setup lang="ts">
import { computed, h, ref } from 'vue'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtMoney, fmtTime } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const tableRef = ref<any>(null)
const generating = ref(false)
const period = ref('')
const STATUSES = ['待支付', '已支付', '已逾期', '已作废']

function prevMonth() {
  const d = new Date(); d.setMonth(d.getMonth() - 1)
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0')
}
period.value = prevMonth()

async function generate() {
  if (!/^\d{4}-\d{2}$/.test(period.value.trim())) return toast('warning', '请按 YYYY-MM 填写账单周期')
  generating.value = true
  try {
    const res: any = await http.post('/platform/bills/generate', { period: period.value.trim() })
    toast('success', (res && res.message) || '账单已生成')
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    generating.value = false
  }
}

function pay(row: any) {
  dialog.warning({
    title: '确认收款', content: `确认已收到「${row.schoolName || row.tenantName || '学校'}」账单 ${row.billNo} 的款项 ¥${fmtMoney(row.amount)}？确认后账单标记为已支付。`, positiveText: '确认已收款', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.post(`/platform/bills/${row.id}/pay`, { method: '线下转账' })
        toast('success', '账单已标记为已支付')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const columns = computed(() => [
  { title: '账单编号', key: 'billNo', width: 170, render: (r: any) => h('span', { class: 'num' }, r.billNo || ('#' + r.id)) },
  { title: '学校', key: 'schoolName', minWidth: 140, render: (r: any) => h('span', r.schoolName || r.tenantName || ('学校#' + r.tenantId)) },
  { title: '账期', key: 'billPeriod', width: 90, render: (r: any) => h('span', { class: 'num' }, r.billPeriod || '—') },
  { title: '计费项', key: 'billingItem', width: 130, ellipsis: { tooltip: true } },
  { title: '金额', key: 'amount', width: 110, align: 'right', render: (r: any) => h('span', { class: 'num' }, '¥' + fmtMoney(r.amount)) },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '应缴日期', key: 'dueDate', width: 110, render: (r: any) => h('span', { class: 'num' }, r.dueDate || '—') },
  { title: '支付时间', key: 'paidAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.paidAt)) },
  {
    title: '操作', key: 'ops', width: 120, fixed: 'right',
    render: (r: any) => ['待支付', '已逾期'].includes(r.status)
      ? h(NButton, { size: 'tiny', quaternary: true, type: 'success', disabled: auth.readOnly, onClick: () => pay(r) }, () => '标记已收款')
      : h('span', { class: 'muted small' }, '—')
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>账单管理</h1>
        <p>按月生成学校账单（按套餐价格与计费周期折算）；逾期未支付账单由定时任务自动联动学校为「欠费」状态（欠费学校门户仍可访问）</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="(p: any) => http.get('/platform/bills', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="账单号 / 学校" clearable size="small" style="width: 190px" />
        <n-select v-model:value="query.status" :options="STATUSES.map((s) => ({ label: s, value: s }))" placeholder="全部状态" clearable size="small" style="width: 130px" />
      </template>
      <template #toolbar>
        <span class="muted small">生成账期（YYYY-MM）</span>
        <n-space :size="8" align="center" class="write-only">
          <n-input v-model:value="period" size="small" placeholder="2026-11" style="width: 120px" />
          <n-button size="small" type="primary" :loading="generating" :disabled="auth.readOnly" @click="generate">生成账单</n-button>
        </n-space>
      </template>
    </DataTable>
  </div>
</template>
