<script setup lang="ts">
import { computed, h, reactive, ref } from 'vue'
import { NButton, NSpace } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtTime } from '@/utils/format'

const auth = useAuthStore()
const tableRef = ref<any>(null)
const STATUSES = ['待跟进', '已联系', '已转化', '无效']
const show = ref(false)
const saving = ref(false)
const target = ref<any>(null)
const form = reactive({ status: '已联系', remark: '' })

async function follow(row: any) {
  target.value = row
  form.status = row.status === '待跟进' ? '已联系' : row.status
  form.remark = row.handleRemark || ''
  show.value = true
}

async function saveFollow() {
  saving.value = true
  try {
    await http.post(`/tenant/cms/leads/${target.value.id}/follow`, { status: form.status, remark: form.remark })
    toast('success', '线索跟进状态已更新')
    show.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

async function convert(row: any) {
  try {
    await http.post(`/tenant/cms/leads/${row.id}/convert`, { remark: '由留言线索转为意见反馈单' })
    toast('success', '已转为意见反馈单')
    tableRef.value && tableRef.value.load()
  } catch (e) {}
}

const columns = computed(() => [
  { title: '留言人', key: 'leadName', width: 100 },
  { title: '手机号', key: 'phone', width: 130, render: (r: any) => h('span', { class: 'num' }, r.phone) },
  { title: '类型', key: 'leadType', width: 80 },
  { title: '留言内容', key: 'content', minWidth: 240, ellipsis: { tooltip: true } },
  { title: '来源页面', key: 'sourcePage', width: 110 },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '处理人/备注', key: 'handleRemark', width: 160, ellipsis: { tooltip: true }, render: (r: any) => h('span', r.handleName ? r.handleName + (r.handleRemark ? '：' + r.handleRemark : '') : '—') },
  { title: '关联反馈单', key: 'feedbackId', width: 100, render: (r: any) => h('span', r.feedbackId ? '已转反馈单' : '—') },
  { title: '提交时间', key: 'createdAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  {
    title: '操作', key: 'ops', width: 170, fixed: 'right',
    render: (r: any) => h(NSpace, { size: 2 }, () => [
      h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => follow(r) }, () => '跟进'),
      h(NButton, { size: 'tiny', quaternary: true, type: 'success', disabled: auth.readOnly || !!r.feedbackId, onClick: () => convert(r) }, () => '转反馈单')
    ])
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>门户留言线索</h1>
        <p>门户在线留言提交后自动生成线索并同步进入意见反馈单（待受理）；状态流转：待跟进 → 已联系 → 已转化 / 无效</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="(p: any) => http.get('/tenant/cms/leads', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="姓名 / 手机号 / 内容" clearable size="small" style="width: 200px" />
        <n-select v-model:value="query.status" :options="STATUSES.map((s) => ({ label: s, value: s }))" placeholder="全部状态" clearable size="small" style="width: 130px" />
      </template>
    </DataTable>

    <n-modal v-model:show="show" preset="card" style="width: 520px; max-width: 96vw" title="线索跟进" :mask-closable="false">
      <div class="muted small mb16" v-if="target">{{ target.leadName }} · <span class="num">{{ target.phone }}</span> · {{ target.leadType }}：{{ target.content }}</div>
      <n-form label-placement="top">
        <n-form-item label="跟进状态">
          <n-select v-model:value="form.status" :options="STATUSES.map((s) => ({ label: s, value: s }))" />
        </n-form-item>
        <n-form-item label="跟进备注"><n-input v-model:value="form.remark" type="textarea" :rows="3" :maxlength="300" placeholder="记录联系情况与处理结果" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="saveFollow">保存跟进</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
