<script setup lang="ts">
import { computed, h, reactive, ref } from 'vue'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtTime } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const tableRef = ref<any>(null)
const STATUSES = ['待受理', '处理中', '已回复', '已回访', '已关闭']
const TYPES = ['设施报修类意见', '服务态度类意见', '收费类意见', '安全类意见', '其他']

const show = ref(false)
const saving = ref(false)
const mode = ref<'reply' | 'revisit' | 'close'>('reply')
const target = ref<any>(null)
const form = reactive({ replyContent: '', satisfaction: '满意', content: '', reason: '' })

function open(row: any, m: 'reply' | 'revisit' | 'close') {
  target.value = row
  mode.value = m
  form.replyContent = ''
  form.satisfaction = '满意'
  form.content = ''
  form.reason = ''
  show.value = true
}

const title = computed(() => (mode.value === 'reply' ? '回复反馈' : mode.value === 'revisit' ? '回访登记' : '关闭反馈'))

async function submit() {
  saving.value = true
  try {
    if (mode.value === 'reply') {
      if (!form.replyContent.trim()) return toast('warning', '请填写回复内容')
      await http.post(`/tenant/feedback/${target.value.id}/reply`, { replyContent: form.replyContent.trim() })
      toast('success', '回复已提交并通知反馈人')
    } else if (mode.value === 'revisit') {
      await http.post(`/tenant/feedback/${target.value.id}/revisit`, { satisfaction: form.satisfaction, content: form.content })
      toast('success', '回访已登记')
    } else {
      if (!form.reason.trim()) return toast('warning', '请填写关闭原因')
      await http.post(`/tenant/feedback/${target.value.id}/close`, { reason: form.reason.trim() })
      toast('success', '反馈已关闭')
    }
    show.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

async function accept(row: any) {
  try {
    await http.post(`/tenant/feedback/${row.id}/accept`, {})
    toast('success', '已受理，进入处理中')
    tableRef.value && tableRef.value.load()
  } catch (e) {}
}

const columns = computed(() => [
  { title: '反馈单号', key: 'feedbackNo', width: 170, render: (r: any) => h('span', { class: 'num' }, r.feedbackNo) },
  { title: '类型', key: 'feedbackType', width: 130 },
  {
    title: '反馈人', key: 'contactName', width: 130,
    render: (r: any) => r.anonymous === 1 ? h('span', [h(StatusTag, { text: '匿名反馈' })]) : h('span', (r.contactName || r.submitterName || '—') + (r.contactPhone ? ' ' + r.contactPhone : ''))
  },
  { title: '内容', key: 'content', minWidth: 220, ellipsis: { tooltip: true } },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '超时/升级', key: 'overdueFlag', width: 110, render: (r: any) => r.escalateFlag === 1 ? h(StatusTag, { text: '已升级' }) : (r.overdueFlag === 1 ? h(StatusTag, { text: '超时' }) : h('span', { class: 'muted small' }, '正常')) },
  { title: '提交时间', key: 'createdAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  {
    title: '操作', key: 'ops', width: 230, fixed: 'right',
    render: (r: any) => {
      const btns: any[] = []
      if (r.status === '待受理') btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'primary', disabled: auth.readOnly, onClick: () => accept(r) }, () => '受理'))
      if (['待受理', '处理中', '已回复'].includes(r.status)) btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'success', disabled: auth.readOnly, onClick: () => open(r, 'reply') }, () => '回复'))
      if (r.status === '已回复') btns.push(h(NButton, { size: 'tiny', quaternary: true, disabled: auth.readOnly, onClick: () => open(r, 'revisit') }, () => '回访'))
      if (r.status !== '已关闭') btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'warning', disabled: auth.readOnly, onClick: () => open(r, 'close') }, () => '关闭'))
      if (!btns.length) btns.push(h('span', { class: 'muted small' }, '—'))
      return h(NSpace, { size: 2, wrap: true }, () => btns)
    }
  }
])

const doClose = () => {
  // 占位：避免未使用变量告警
}
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>意见反馈</h1>
        <p>五步流转：待受理 → 处理中（转办）→ 已回复 → 已回访 → 已关闭；24 小时未受理提醒、48 小时未回复升级主管部门；匿名单身份仅审计可查，调取需双审批</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="(p: any) => http.get('/tenant/feedback/list', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="单号 / 内容 / 联系方式" clearable size="small" style="width: 200px" />
        <n-select v-model:value="query.status" :options="STATUSES.map((s) => ({ label: s, value: s }))" placeholder="全部状态" clearable size="small" style="width: 130px" />
        <n-select v-model:value="query.feedbackType" :options="TYPES.map((s) => ({ label: s, value: s }))" placeholder="全部类型" clearable size="small" style="width: 160px" />
        <n-select v-model:value="query.overdue" :options="[{ label: '仅看超时', value: 1 }]" placeholder="超时" clearable size="small" style="width: 110px" />
      </template>
    </DataTable>

    <n-modal v-model:show="show" preset="card" style="width: 560px; max-width: 96vw" :title="title" :mask-closable="false">
      <div class="muted small mb16" v-if="target">{{ target.feedbackNo }} · {{ target.feedbackType }} · {{ target.status }}</div>
      <n-form v-if="mode === 'reply'" label-placement="top">
        <n-form-item label="回复内容" required><n-input v-model:value="form.replyContent" type="textarea" :rows="5" :maxlength="1000" placeholder="请填写正式回复内容，回复后将通过站内信/短信通知反馈人" /></n-form-item>
      </n-form>
      <n-form v-else-if="mode === 'revisit'" label-placement="top">
        <n-form-item label="满意度"><n-select v-model:value="form.satisfaction" :options="['满意', '基本满意', '不满意'].map((s) => ({ label: s, value: s }))" /></n-form-item>
        <n-form-item label="回访记录"><n-input v-model:value="form.content" type="textarea" :rows="3" :maxlength="500" placeholder="记录回访情况与反馈人意见" /></n-form-item>
      </n-form>
      <n-form v-else label-placement="top">
        <n-form-item label="关闭原因" required><n-input v-model:value="form.reason" type="textarea" :rows="3" :maxlength="255" placeholder="请填写关闭原因" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="submit">{{ mode === 'reply' ? '提交回复' : mode === 'revisit' ? '保存回访' : '确认关闭' }}</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
