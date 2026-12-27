<script setup lang="ts">
import { computed, h, reactive, ref } from 'vue'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtMoney, fmtTime } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const tab = ref<'payments' | 'evaluations'>('payments')
const payTable = ref<any>(null)
const evalTable = ref<any>(null)
const PAY_STATUS = ['待支付', '已支付', '已退款', '待退款', '已关闭']
const EVAL_STATUS = ['待审核', '已展示', '已隐藏']
const FEE_TYPES = ['报修材料费', '场地费', '押金', '活动费', '跑腿费', '赔偿费']

const refundShow = ref(false)
const hideShow = ref(false)
const saving = ref(false)
const target = ref<any>(null)
const refundForm = reactive({ amount: '', reason: '' })
const hideForm = reactive({ reason: '' })

function openRefund(row: any) {
  target.value = row
  refundForm.amount = row.paidAmount ?? row.amount ?? ''
  refundForm.reason = ''
  refundShow.value = true
}

async function doRefund() {
  if (!refundForm.reason.trim()) return toast('warning', '请填写退款原因')
  saving.value = true
  try {
    await http.post(`/tenant/settlement/payments/${target.value.id}/refund`, { amount: refundForm.amount, reason: refundForm.reason.trim() })
    toast('success', '退款申请已提交（未配置商户号时按记账处理并保留流水）')
    refundShow.value = false
    payTable.value && payTable.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function closePayment(row: any) {
  dialog.warning({
    title: '关闭缴费单', content: '关闭后该缴费单不可再支付，确认关闭？', positiveText: '确认关闭', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.post(`/tenant/settlement/payments/${row.id}/close`, {})
        toast('success', '缴费单已关闭')
        payTable.value && payTable.value.load()
      } catch (e) {}
    }
  })
}

function openHide(row: any) {
  target.value = row
  hideForm.reason = ''
  hideShow.value = true
}

async function doHide() {
  if (!hideForm.reason.trim()) return toast('warning', '请填写隐藏原因')
  saving.value = true
  try {
    await http.post(`/tenant/settlement/evaluations/${target.value.id}/hide`, { reason: hideForm.reason.trim() })
    toast('success', '评价已隐藏并通知评价人')
    hideShow.value = false
    evalTable.value && evalTable.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

const payColumns = computed(() => [
  { title: '缴费单号', key: 'paymentNo', width: 170, render: (r: any) => h('span', { class: 'num' }, r.paymentNo || r.orderNo || ('#' + r.id)) },
  { title: '费用类型', key: 'feeType', width: 110 },
  { title: '关联单据', key: 'bizNo', width: 170, ellipsis: { tooltip: true }, render: (r: any) => h('span', { class: 'num' }, r.bizNo || '—') },
  { title: '缴费人', key: 'userName', width: 100, render: (r: any) => h('span', r.userName || '—') },
  { title: '金额', key: 'amount', width: 110, align: 'right', render: (r: any) => h('span', { class: 'num' }, '¥' + fmtMoney(r.amount)) },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '创建时间', key: 'createdAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  {
    title: '操作', key: 'ops', width: 160, fixed: 'right',
    render: (r: any) => {
      const btns: any[] = []
      if (r.status === '待支付') btns.push(h(NButton, { size: 'tiny', quaternary: true, disabled: auth.readOnly, onClick: () => closePayment(r) }, () => '关闭'))
      if (r.status === '已支付' || r.status === '待退款') btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'warning', disabled: auth.readOnly, onClick: () => openRefund(r) }, () => '退款'))
      if (!btns.length) btns.push(h('span', { class: 'muted small' }, '—'))
      return h(NSpace, { size: 2 }, () => btns)
    }
  }
])

const evalColumns = computed(() => [
  { title: '业务类型', key: 'bizType', width: 110 },
  { title: '关联单号', key: 'bizNo', width: 170, ellipsis: { tooltip: true }, render: (r: any) => h('span', { class: 'num' }, r.bizNo || '—') },
  { title: '评价人', key: 'userName', width: 110, render: (r: any) => h('span', r.userName || '—') },
  { title: '星级', key: 'score', width: 120, render: (r: any) => h('span', { class: 'num', style: 'color:#D97706;letter-spacing:1px' }, '★'.repeat(Number(r.score) || 0) + '☆'.repeat(Math.max(0, 5 - (Number(r.score) || 0)))) },
  { title: '评价内容', key: 'content', minWidth: 220, ellipsis: { tooltip: true } },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '评价时间', key: 'createdAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  {
    title: '操作', key: 'ops', width: 110, fixed: 'right',
    render: (r: any) => r.status !== '已隐藏'
      ? h(NButton, { size: 'tiny', quaternary: true, type: 'warning', disabled: auth.readOnly, onClick: () => openHide(r) }, () => '隐藏')
      : h('span', { class: 'muted small' }, '已隐藏')
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>评价与缴费</h1>
        <p>六类费用可发起收款；未配置微信支付商户号时只记账不收款并给出提示；退款留流水，失败保留待退款并告警；一单只能评价一次，运营隐藏需填写原因并通知</p>
      </div>
    </div>
    <n-tabs v-model:value="tab" type="line" animated>
      <n-tab-pane name="payments" tab="缴费与退款">
        <DataTable ref="payTable" :key="'p'" :loader="(p: any) => http.get('/tenant/settlement/payments', p)" :columns="payColumns" :page-size="10">
          <template #filters="{ query }">
            <n-input v-model:value="query.keyword" placeholder="缴费单号 / 业务单号 / 缴费人" clearable size="small" style="width: 220px" />
            <n-select v-model:value="query.status" :options="PAY_STATUS.map((s) => ({ label: s, value: s }))" placeholder="全部状态" clearable size="small" style="width: 130px" />
            <n-select v-model:value="query.feeType" :options="FEE_TYPES.map((s) => ({ label: s, value: s }))" placeholder="全部费用类型" clearable size="small" style="width: 150px" />
          </template>
        </DataTable>
      </n-tab-pane>
      <n-tab-pane name="evaluations" tab="服务评价">
        <DataTable ref="evalTable" :key="'e'" :loader="(p: any) => http.get('/tenant/settlement/evaluations', p)" :columns="evalColumns" :page-size="10">
          <template #filters="{ query }">
            <n-input v-model:value="query.keyword" placeholder="评价内容 / 单号" clearable size="small" style="width: 200px" />
            <n-select v-model:value="query.status" :options="EVAL_STATUS.map((s) => ({ label: s, value: s }))" placeholder="全部状态" clearable size="small" style="width: 130px" />
          </template>
        </DataTable>
      </n-tab-pane>
    </n-tabs>

    <n-modal v-model:show="refundShow" preset="card" style="width: 520px; max-width: 96vw" title="缴费退款" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="退款金额（元）" required><n-input v-model:value="refundForm.amount" placeholder="不超过实付金额" /></n-form-item>
        <n-form-item label="退款原因" required><n-input v-model:value="refundForm.reason" type="textarea" :rows="3" :maxlength="200" placeholder="请填写退款原因，退款将原路退回并留存流水" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="refundShow = false">取消</n-button>
          <n-button type="warning" :loading="saving" :disabled="auth.readOnly" @click="doRefund">确认退款</n-button>
        </n-space>
      </template>
    </n-modal>

    <n-modal v-model:show="hideShow" preset="card" style="width: 520px; max-width: 96vw" title="隐藏评价" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="隐藏原因" required><n-input v-model:value="hideForm.reason" type="textarea" :rows="3" :maxlength="200" placeholder="隐藏原因将通知评价人" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="hideShow = false">取消</n-button>
          <n-button type="warning" :loading="saving" :disabled="auth.readOnly" @click="doHide">确认隐藏</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
