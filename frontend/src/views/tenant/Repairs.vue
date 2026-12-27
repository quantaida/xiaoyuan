<script setup lang="ts">
import { computed, h, reactive, ref } from 'vue'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtTime, pageList } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const tableRef = ref<any>(null)
const STATUSES = ['待派单', '已派单', '已接单', '维修中', '待料', '待验收', '已完成', '已取消']

const dispatchShow = ref(false)
const returnShow = ref(false)
const saving = ref(false)
const target = ref<any>(null)
const workers = ref<any[]>([])
const dispatchForm = reactive({ workerId: null as number | null, remark: '' })
const returnForm = reactive({ reason: '', photosText: '' })

async function loadWorkers() {
  try {
    const res: any = await http.get('/tenant/repair/workers')
    workers.value = pageList(res)
  } catch (e) {
    workers.value = []
  }
}

async function openDispatch(row: any) {
  target.value = row
  dispatchForm.workerId = null
  dispatchForm.remark = ''
  await loadWorkers()
  dispatchShow.value = true
}

async function doDispatch() {
  if (!dispatchForm.workerId) return toast('warning', '请选择维修师傅')
  saving.value = true
  try {
    await http.post(`/tenant/repair/${target.value.id}/dispatch`, { workerId: dispatchForm.workerId, remark: dispatchForm.remark })
    toast('success', '派单成功，已通知维修师傅')
    dispatchShow.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

async function autoDispatch(row: any) {
  try {
    await http.post(`/tenant/repair/${row.id}/auto-dispatch`, {})
    toast('success', '已自动派单')
    tableRef.value && tableRef.value.load()
  } catch (e) {}
}

async function acceptOrder(row: any) {
  dialog.success({
    title: '验收通过', content: `确认报修单 ${row.orderNo} 验收通过？通过后单据进入已完成。`, positiveText: '确认验收', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.post(`/tenant/repair/${row.id}/accept-order`, { conclusion: '验收通过' })
        toast('success', '验收通过，报修单已完成')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

function openReturn(row: any) {
  target.value = row
  returnForm.reason = ''
  returnForm.photosText = ''
  returnShow.value = true
}

async function doReturn() {
  if (!returnForm.reason.trim()) return toast('warning', '请填写退回返工原因')
  const photos = returnForm.photosText.split(/[\n,，]+/).map((s) => s.trim()).filter(Boolean)
  if (!photos.length) return toast('warning', '退回返工需至少上传/填写 1 张现场照片地址')
  saving.value = true
  try {
    await http.post(`/tenant/repair/${target.value.id}/return`, { reason: returnForm.reason.trim(), photos })
    toast('success', '已退回返工，已通知维修师傅')
    returnShow.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function cancelRow(row: any) {
  dialog.warning({
    title: '取消报修单', content: `确认取消报修单 ${row.orderNo}？取消后不可恢复。`, positiveText: '确认取消', negativeText: '再想想',
    onPositiveClick: async () => {
      try {
        await http.post(`/tenant/repair/${row.id}/cancel`, { reason: '后台取消' })
        toast('success', '报修单已取消')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const columns = computed(() => [
  { title: '报修单号', key: 'orderNo', width: 170, render: (r: any) => h('span', { class: 'num' }, r.orderNo) },
  { title: '故障类型', key: 'faultType', width: 100 },
  { title: '位置', key: 'room', minWidth: 150, ellipsis: { tooltip: true }, render: (r: any) => h('span', [r.building || '', ' ', r.room || ''].join('').trim() || '—') },
  { title: '报修人', key: 'reporterName', width: 100 },
  { title: '维修师傅', key: 'workerName', width: 100, render: (r: any) => h('span', r.workerName || '—') },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '超时', key: 'timeoutFlag', width: 80, render: (r: any) => r.timeoutFlag === 1 ? h(StatusTag, { text: '超时' }) : h('span', { class: 'muted' }, '正常') },
  { title: '提交时间', key: 'createdAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  {
    title: '操作', key: 'ops', width: 250, fixed: 'right',
    render: (r: any) => {
      const btns: any[] = []
      if (r.status === '待派单') {
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'primary', disabled: auth.readOnly, onClick: () => openDispatch(r) }, () => '派单'))
        btns.push(h(NButton, { size: 'tiny', quaternary: true, disabled: auth.readOnly, onClick: () => autoDispatch(r) }, () => '自动派单'))
      }
      if (r.status === '待验收') {
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'success', disabled: auth.readOnly, onClick: () => acceptOrder(r) }, () => '验收通过'))
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'warning', disabled: auth.readOnly, onClick: () => openReturn(r) }, () => '退回返工'))
      }
      if (['待派单', '已派单'].includes(r.status)) btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly, onClick: () => cancelRow(r) }, () => '取消'))
      if (!btns.length) btns.push(h('span', { class: 'muted small' }, '—'))
      return h(NSpace, { size: 2, wrap: true }, () => btns)
    }
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>报修服务</h1>
        <p>状态流转：待派单 → 已派单 → 已接单 → 维修中 →（待料 → 维修中）→ 待验收 → 已完成；越级操作与重复派单由服务端拦截并返回业务提示</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="(p: any) => http.get('/tenant/repair/list', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="单号 / 房间 / 描述" clearable size="small" style="width: 190px" />
        <n-select v-model:value="query.status" :options="STATUSES.map((s) => ({ label: s, value: s }))" placeholder="全部状态" clearable size="small" style="width: 130px" />
        <n-input v-model:value="query.faultType" placeholder="故障类型" clearable size="small" style="width: 130px" />
        <n-select v-model:value="query.overdue" :options="[{ label: '仅看超时', value: 1 }]" placeholder="超时筛选" clearable size="small" style="width: 120px" />
      </template>
    </DataTable>

    <n-modal v-model:show="dispatchShow" preset="card" style="width: 520px; max-width: 96vw" title="派单" :mask-closable="false">
      <div class="muted small mb16" v-if="target">{{ target.orderNo }} · {{ target.faultType }} · {{ target.building }}{{ target.room }}</div>
      <n-form label-placement="top">
        <n-form-item label="维修师傅" required>
          <n-select v-model:value="dispatchForm.workerId" filterable placeholder="请选择维修师傅" :options="workers.map((w: any) => ({ label: (w.realName || w.username || ('师傅' + w.id)) + '（' + (w.workStatus || '在岗') + '）', value: w.id }))" />
        </n-form-item>
        <n-form-item label="派单备注"><n-input v-model:value="dispatchForm.remark" type="textarea" :rows="2" :maxlength="200" placeholder="选填" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="dispatchShow = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="doDispatch">确认派单</n-button>
        </n-space>
      </template>
    </n-modal>

    <n-modal v-model:show="returnShow" preset="card" style="width: 560px; max-width: 96vw" title="退回返工" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="退回原因" required><n-input v-model:value="returnForm.reason" type="textarea" :rows="3" :maxlength="300" placeholder="请说明返工原因，便于师傅整改" /></n-form-item>
        <n-form-item label="现场照片地址" required>
          <n-input v-model:value="returnForm.photosText" type="textarea" :rows="2" placeholder="至少 1 张，多个地址用换行或逗号分隔（来自对象存储 /uploads/…）" />
        </n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="returnShow = false">取消</n-button>
          <n-button type="warning" :loading="saving" :disabled="auth.readOnly" @click="doReturn">确认退回返工</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
