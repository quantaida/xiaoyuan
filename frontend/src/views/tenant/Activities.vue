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
const tableRef = ref<any>(null)
const STATUSES = ['草稿', '待审核', '报名中', '报名截止', '进行中', '已结束', '已取消', '已驳回']
const saveShow = ref(false)
const saving = ref(false)
const form = reactive<any>({ id: null, activityName: '', location: '', quota: 50, fee: 0, description: '', coverImage: '' })

function openCreate() {
  Object.assign(form, { id: null, activityName: '', location: '', quota: 50, fee: 0, description: '', coverImage: '' })
  saveShow.value = true
}

async function saveActivity() {
  if (!form.activityName.trim()) return toast('warning', '请填写活动名称')
  if (!form.location) return toast('warning', '请填写活动地点')
  saving.value = true
  try {
    const res: any = await http.post('/tenant/activity/save', { ...form, startTime: form.startTimeText || null, endTime: form.endTimeText || null, signupDeadline: form.deadlineText || null, needReview: 0, allowCompanion: 0 })
    toast('success', '活动已保存为草稿，请提交审核')
    saveShow.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

async function review(row: any, pass: boolean) {
  const run = async (reason: string) => {
    try {
      await http.post(`/tenant/activity/${row.id}/review`, { pass, reason })
      toast('success', pass ? '活动审核通过，进入报名中' : '已驳回活动')
      tableRef.value && tableRef.value.load()
    } catch (e) {}
  }
  if (pass) return run('')
  dialog.warning({ title: '驳回活动', content: '确认驳回该活动？驳回后通知主办方修改。', positiveText: '确认驳回', negativeText: '取消', onPositiveClick: () => run('活动信息不完整，请修改后重新提交') })
}

async function submitReview(row: any) {
  try {
    await http.post(`/tenant/activity/${row.id}/submit`, {})
    toast('success', '已提交审核')
    tableRef.value && tableRef.value.load()
  } catch (e) {}
}

function cancelActivity(row: any) {
  dialog.warning({
    title: '取消活动', content: '取消后全部报名单转为已取消并全额退费，确认取消该活动？', positiveText: '确认取消活动', negativeText: '再想想',
    onPositiveClick: async () => {
      try {
        await http.post(`/tenant/activity/${row.id}/cancel`, { reason: '主办方取消活动' })
        toast('success', '活动已取消并通知报名人')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const columns = computed(() => [
  { title: '活动名称', key: 'activityName', minWidth: 180, ellipsis: { tooltip: true } },
  { title: '地点', key: 'location', width: 130, ellipsis: { tooltip: true } },
  { title: '开始时间', key: 'startTime', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.startTime)) },
  { title: '名额', key: 'quota', width: 110, render: (r: any) => h('span', { class: 'num' }, (r.signupCount ?? 0) + ' / ' + (r.quota ?? 0)) },
  { title: '费用', key: 'fee', width: 90, align: 'right', render: (r: any) => h('span', { class: 'num' }, Number(r.fee || 0) > 0 ? '¥' + fmtMoney(r.fee) : '免费') },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  {
    title: '操作', key: 'ops', width: 250, fixed: 'right',
    render: (r: any) => {
      const btns: any[] = []
      if (r.status === '待审核') {
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'success', disabled: auth.readOnly, onClick: () => review(r, true) }, () => '通过'))
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly, onClick: () => review(r, false) }, () => '驳回'))
      }
      if (['草稿', '已驳回'].includes(r.status)) btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'primary', disabled: auth.readOnly, onClick: () => submitReview(r) }, () => '提交审核'))
      if (['报名中', '报名截止', '进行中', '待审核'].includes(r.status)) btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'warning', disabled: auth.readOnly, onClick: () => cancelActivity(r) }, () => '取消活动'))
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
        <h1>活动报名</h1>
        <p>活动审核通过后进入报名中；报名截止必须晚于活动开始；预计参与超过 300 人未上传安全预案不能提交审核；取消活动将全额退费并通知每位报名人</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="(p: any) => http.get('/tenant/activity/list', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="活动名称 / 地点" clearable size="small" style="width: 200px" />
        <n-select v-model:value="query.status" :options="STATUSES.map((s) => ({ label: s, value: s }))" placeholder="全部状态" clearable size="small" style="width: 130px" />
      </template>
      <template #toolbar>
        <span class="muted small">报名名单审核、扫码签到、取消活动审核在小程序主办方工作台办理</span>
        <n-button size="small" type="primary" class="write-only" :disabled="auth.readOnly" @click="openCreate">新建活动</n-button>
      </template>
    </DataTable>

    <n-modal v-model:show="saveShow" preset="card" style="width: 680px; max-width: 96vw" title="新建活动" :mask-closable="false">
      <n-form label-placement="top">
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="活动名称" required><n-input v-model:value="form.activityName" :maxlength="60" /></n-form-item>
          <n-form-item label="活动地点" required><n-input v-model:value="form.location" :maxlength="80" /></n-form-item>
          <n-form-item label="开始时间（yyyy-MM-dd HH:mm:ss）"><n-input v-model:value="form.startTimeText" placeholder="2026-12-30 14:00:00" /></n-form-item>
          <n-form-item label="结束时间（yyyy-MM-dd HH:mm:ss）"><n-input v-model:value="form.endTimeText" placeholder="2026-12-30 16:00:00" /></n-form-item>
          <n-form-item label="报名截止（yyyy-MM-dd HH:mm:ss）"><n-input v-model:value="form.deadlineText" placeholder="2026-12-29 18:00:00" /></n-form-item>
          <n-form-item label="名额"><n-input-number v-model:value="form.quota" :min="1" style="width: 100%" /></n-form-item>
          <n-form-item label="费用（元，0 为免费）"><n-input-number v-model:value="form.fee" :min="0" :precision="2" style="width: 100%" /></n-form-item>
        </div>
        <n-form-item label="活动介绍"><n-input v-model:value="form.description" type="textarea" :rows="4" :maxlength="1000" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="saveShow = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="saveActivity">保存草稿</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
