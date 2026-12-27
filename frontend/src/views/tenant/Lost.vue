<script setup lang="ts">
import { computed, h, ref } from 'vue'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtTime } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const tableRef = ref<any>(null)
const STATUSES = ['待审核', '已发布', '已认领', '已关闭', '已驳回']

async function review(row: any, pass: boolean) {
  const run = async (reason: string) => {
    try {
      await http.post(`/tenant/lost/${row.id}/review`, { pass, reason })
      toast('success', pass ? '审核通过，已发布到门户失物公开页' : '已驳回并通知发布人')
      tableRef.value && tableRef.value.load()
    } catch (e) {}
  }
  if (pass) return run('')
  dialog.warning({ title: '驳回启事', content: '确认驳回该失物招领启事？驳回必须填写原因并通知发布人。', positiveText: '确认驳回', negativeText: '取消', onPositiveClick: () => run('信息不完整或描述不清晰，请补充后重新提交') })
}

function closeRow(row: any) {
  dialog.warning({
    title: '关闭启事', content: '关闭后列表与门户不再展示该启事，确认关闭？', positiveText: '确认关闭', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.post(`/tenant/lost/${row.id}/close`, { reason: '物品已处理' })
        toast('success', '启事已关闭')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const columns = computed(() => [
  { title: '类型', key: 'itemType', width: 90, render: (r: any) => h(StatusTag, { text: r.itemType === '拾物' ? '拾物招领' : r.itemType === '寻物' ? '寻物启事' : r.itemType }) },
  { title: '物品名称', key: 'itemName', minWidth: 140, ellipsis: { tooltip: true } },
  { title: '类别', key: 'category', width: 90 },
  { title: '地点', key: 'location', width: 140, ellipsis: { tooltip: true } },
  { title: '发布人', key: 'publisherName', width: 100 },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '发布时间', key: 'createdAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  {
    title: '操作', key: 'ops', width: 200, fixed: 'right',
    render: (r: any) => {
      const btns: any[] = []
      if (r.status === '待审核') {
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'success', disabled: auth.readOnly, onClick: () => review(r, true) }, () => '通过'))
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly, onClick: () => review(r, false) }, () => '驳回'))
      }
      if (r.status === '已发布') btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'warning', disabled: auth.readOnly, onClick: () => closeRow(r) }, () => '关闭'))
      if (!btns.length) btns.push(h('span', { class: 'muted small' }, '—'))
      return h(NSpace, { size: 2 }, () => btns)
    }
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>失物招领</h1>
        <p>拾物 / 寻物两类启事先审后发，待审核内容门户不可见；认领确认后状态为已认领；关闭启事需填写原因</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="(p: any) => http.get('/tenant/lost/list', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="物品名称 / 地点 / 描述" clearable size="small" style="width: 200px" />
        <n-select v-model:value="query.status" :options="STATUSES.map((s) => ({ label: s, value: s }))" placeholder="全部状态" clearable size="small" style="width: 130px" />
        <n-select v-model:value="query.itemType" :options="[{ label: '拾物招领', value: '拾物' }, { label: '寻物启事', value: '寻物' }]" placeholder="全部类型" clearable size="small" style="width: 130px" />
      </template>
    </DataTable>
  </div>
</template>
