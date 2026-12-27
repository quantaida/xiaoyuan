<script setup lang="ts">
import { computed, h, onMounted, ref } from 'vue'
import { http } from '@/api/http'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtTime, pageList } from '@/utils/format'

const tenants = ref<any[]>([])
onMounted(async () => {
  try { tenants.value = pageList(await http.get('/platform/tenants/options')) } catch (e) {}
})

const columns = computed(() => [
  { title: '操作时间', key: 'createdAt', width: 165, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  { title: '操作人', key: 'operatorName', width: 110 },
  { title: '归属学校', key: 'tenantName', width: 130, render: (r: any) => h('span', r.tenantName || (r.tenantId === 0 ? '平台' : '学校#' + r.tenantId)) },
  { title: '模块', key: 'module', width: 110 },
  { title: '动作', key: 'action', width: 130 },
  { title: '对象', key: 'target', width: 130, ellipsis: { tooltip: true }, render: (r: any) => h('span', [r.target || '', r.targetId || ''].filter(Boolean).join(' #') || '—') },
  { title: '变更前', key: 'beforeValue', minWidth: 130, ellipsis: { tooltip: true }, render: (r: any) => h('span', { class: 'muted small' }, r.beforeValue || r.detail || '—') },
  { title: '变更后', key: 'afterValue', minWidth: 130, ellipsis: { tooltip: true }, render: (r: any) => h('span', { class: 'small' }, r.afterValue || '—') },
  { title: 'IP', key: 'ip', width: 120, render: (r: any) => h('span', { class: 'num' }, r.ip || '—') },
  { title: '结果', key: 'result', width: 80, render: (r: any) => h(StatusTag, { text: r.result || '成功' }) }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>平台审计</h1>
        <p>记录平台端操作（开通/编辑/停用学校、套餐、账单、平台参数、门户品牌、只读查看等）与学校侧安全审计；可按学校、模块与时间筛选，只读不可修改</p>
      </div>
    </div>
    <DataTable :loader="(p: any) => http.get('/platform/audits', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="操作人 / 对象 / 内容" clearable size="small" style="width: 180px" />
        <n-select v-model:value="query.tenantId" :options="tenants.map((t: any) => ({ label: t.schoolName, value: t.id }))" placeholder="全部学校" clearable filterable size="small" style="width: 160px" />
        <n-input v-model:value="query.module" placeholder="模块" clearable size="small" style="width: 120px" />
        <n-input v-model:value="query.startDate" placeholder="开始日期 yyyy-MM-dd" clearable size="small" style="width: 155px" />
        <n-input v-model:value="query.endDate" placeholder="结束日期 yyyy-MM-dd" clearable size="small" style="width: 155px" />
      </template>
    </DataTable>
  </div>
</template>
