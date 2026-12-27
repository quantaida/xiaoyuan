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
const STATUSES = ['待审核', '在售', '已售出', '已下架', '已驳回']

async function review(row: any, pass: boolean) {
  const run = async (reason: string) => {
    try {
      await http.post(`/tenant/flea/${row.id}/review`, { pass, reason })
      toast('success', pass ? '审核通过，物品已上架' : '已驳回并通知发布人')
      tableRef.value && tableRef.value.load()
    } catch (e) {}
  }
  if (pass) return run('')
  dialog.warning({ title: '驳回闲置物品', content: '确认驳回该闲置物品？驳回原因将通知发布人。', positiveText: '确认驳回', negativeText: '取消', onPositiveClick: () => run('物品信息或图片不符合校内闲置发布规范，请修改后重新提交') })
}

function offShelf(row: any) {
  dialog.warning({
    title: '下架物品', content: '下架后该物品不可再留言与交易，确认下架？', positiveText: '确认下架', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.post(`/tenant/flea/${row.id}/off-shelf`, { reason: '运营下架' })
        toast('success', '物品已下架')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const columns = computed(() => [
  { title: '物品标题', key: 'title', minWidth: 180, ellipsis: { tooltip: true } },
  { title: '分类', key: 'category', width: 100 },
  { title: '成色', key: 'conditionLevel', width: 90 },
  { title: '价格', key: 'price', width: 100, align: 'right', render: (r: any) => h('span', { class: 'num' }, '¥' + fmtMoney(r.price)) },
  { title: '卖家', key: 'sellerName', width: 100, render: (r: any) => h('span', r.sellerName || r.publisherName || '—') },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '发布时间', key: 'createdAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  {
    title: '操作', key: 'ops', width: 190, fixed: 'right',
    render: (r: any) => {
      const btns: any[] = []
      if (r.status === '待审核') {
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'success', disabled: auth.readOnly, onClick: () => review(r, true) }, () => '通过'))
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly, onClick: () => review(r, false) }, () => '驳回'))
      }
      if (['在售', '已售出'].includes(r.status)) btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'warning', disabled: auth.readOnly, onClick: () => offShelf(r) }, () => '下架'))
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
        <h1>校园闲置</h1>
        <p>发布需经审核；违禁词、24 小时发布上限与图片数量由服务端校验；运营可下架违规物品并通知双方；举报处置与违规次数累计在小程序运营端处理</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="(p: any) => http.get('/tenant/flea/list', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="标题 / 描述 / 卖家" clearable size="small" style="width: 200px" />
        <n-select v-model:value="query.status" :options="STATUSES.map((s) => ({ label: s, value: s }))" placeholder="全部状态" clearable size="small" style="width: 130px" />
        <n-input v-model:value="query.category" placeholder="分类" clearable size="small" style="width: 120px" />
      </template>
    </DataTable>
  </div>
</template>
