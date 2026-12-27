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
const tab = ref<'orders' | 'appeals'>('orders')
const orderTable = ref<any>(null)
const appealTable = ref<any>(null)
const STATUSES = ['待接单', '已接单', '已取件', '已送达', '已完成', '已取消']
const handleShow = ref(false)
const saving = ref(false)
const target = ref<any>(null)
const handleForm = reactive({ conclusion: '', responsibility: '接单员责任' })

function cancelOrder(row: any) {
  dialog.warning({
    title: '取消跑腿订单', content: '已取件后取消将记接单员责任并进入申诉流程，确认取消？', positiveText: '确认取消', negativeText: '再想想',
    onPositiveClick: async () => {
      try {
        await http.post(`/tenant/errand/${row.id}/cancel`, { reason: '后台协调取消' })
        toast('success', '订单已取消')
        orderTable.value && orderTable.value.load()
      } catch (e) {}
    }
  })
}

function openHandle(row: any) {
  target.value = row
  handleForm.conclusion = row.conclusion || ''
  handleForm.responsibility = row.responsibility || '接单员责任'
  handleShow.value = true
}

async function doHandle() {
  if (!handleForm.conclusion.trim()) return toast('warning', '请填写申诉处理结论')
  saving.value = true
  try {
    await http.post(`/tenant/errand/appeals/${target.value.id}/handle`, { ...handleForm })
    toast('success', '申诉已处理并通知相关方')
    handleShow.value = false
    appealTable.value && appealTable.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

const orderColumns = computed(() => [
  { title: '跑腿单号', key: 'orderNo', width: 170, render: (r: any) => h('span', { class: 'num' }, r.orderNo || r.errandNo || ('#' + r.id)) },
  { title: '物品', key: 'itemDesc', minWidth: 130, ellipsis: { tooltip: true } },
  { title: '取件地址', key: 'pickupBuilding', width: 160, ellipsis: { tooltip: true }, render: (r: any) => h('span', [r.pickupBuilding, r.pickupDetail].filter(Boolean).join(' ') || '—') },
  { title: '送达地址', key: 'deliveryBuilding', width: 160, ellipsis: { tooltip: true }, render: (r: any) => h('span', [r.deliveryBuilding, r.deliveryDetail].filter(Boolean).join(' ') || '—') },
  { title: '接单员', key: 'courierName', width: 100, render: (r: any) => h('span', r.courierName || '—') },
  { title: '酬金', key: 'errandFee', width: 90, align: 'right', render: (r: any) => h('span', { class: 'num' }, '¥' + fmtMoney(r.errandFee)) },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '下单时间', key: 'createdAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  {
    title: '操作', key: 'ops', width: 110, fixed: 'right',
    render: (r: any) => ['待接单', '已接单', '已取件'].includes(r.status)
      ? h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly, onClick: () => cancelOrder(r) }, () => '取消订单')
      : h('span', { class: 'muted small' }, '—')
  }
])

const appealColumns = computed(() => [
  { title: '申诉编号', key: 'id', width: 90, render: (r: any) => h('span', { class: 'num' }, '#' + r.id) },
  { title: '关联订单', key: 'orderNo', width: 170, render: (r: any) => h('span', { class: 'num' }, r.orderNo || r.errandNo || (r.orderId ? '#' + r.orderId : '—')) },
  { title: '申诉原因', key: 'reason', minWidth: 200, ellipsis: { tooltip: true } },
  { title: '申诉人', key: 'applicantName', width: 100, render: (r: any) => h('span', r.applicantName || '—') },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '处理结论', key: 'conclusion', width: 200, ellipsis: { tooltip: true }, render: (r: any) => h('span', r.conclusion ? (r.conclusion + (r.responsibility ? '（' + r.responsibility + '）' : '')) : '—') },
  { title: '提交时间', key: 'createdAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  {
    title: '操作', key: 'ops', width: 110, fixed: 'right',
    render: (r: any) => (r.status === '待处理' || r.status === '待审核')
      ? h(NButton, { size: 'tiny', quaternary: true, type: 'primary', disabled: auth.readOnly, onClick: () => openHandle(r) }, () => '处理申诉')
      : h('span', { class: 'muted small' }, '已处理')
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>跑腿代办</h1>
        <p>抢单并发只成功一个，未实名不能接单；取件与送达必须上传凭证；结算流水按系统参数「跑腿抽成比例」生成（可为 0）</p>
      </div>
    </div>
    <n-tabs v-model:value="tab" type="line" animated>
      <n-tab-pane name="orders" tab="跑腿订单">
        <DataTable ref="orderTable" :key="'o'" :loader="(p: any) => http.get('/tenant/errand/list', p)" :columns="orderColumns" :page-size="10">
          <template #filters="{ query }">
            <n-input v-model:value="query.keyword" placeholder="单号 / 物品 / 地址" clearable size="small" style="width: 200px" />
            <n-select v-model:value="query.status" :options="STATUSES.map((s) => ({ label: s, value: s }))" placeholder="全部状态" clearable size="small" style="width: 130px" />
          </template>
        </DataTable>
      </n-tab-pane>
      <n-tab-pane name="appeals" tab="申诉处理">
        <DataTable ref="appealTable" :key="'a'" :loader="(p: any) => http.get('/tenant/errand/appeals', p)" :columns="appealColumns" :page-size="10">
          <template #filters="{ query }">
            <n-select v-model:value="query.status" :options="[{ label: '待处理', value: '待处理' }, { label: '已处理', value: '已处理' }]" placeholder="全部状态" clearable size="small" style="width: 130px" />
          </template>
        </DataTable>
      </n-tab-pane>
    </n-tabs>

    <n-modal v-model:show="handleShow" preset="card" style="width: 560px; max-width: 96vw" title="处理跑腿申诉" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="责任认定">
          <n-select v-model:value="handleForm.responsibility" :options="['接单员责任', '下单人责任', '双方无责'].map((s) => ({ label: s, value: s }))" />
        </n-form-item>
        <n-form-item label="处理结论" required><n-input v-model:value="handleForm.conclusion" type="textarea" :rows="3" :maxlength="300" placeholder="请填写申诉处理结论，结论将通知相关方" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="handleShow = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="doHandle">提交处理结论</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
