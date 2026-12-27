<script setup lang="ts">
import { computed, h } from 'vue'
import { http } from '@/api/http'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtTime } from '@/utils/format'

const columns = computed(() => [
  { title: '操作时间', key: 'createdAt', width: 165, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  { title: '操作人', key: 'operatorName', width: 110, render: (r: any) => h('span', r.operatorName || '系统') },
  { title: '模块', key: 'module', width: 110 },
  { title: '动作', key: 'action', width: 130 },
  { title: '操作对象', key: 'target', width: 140, ellipsis: { tooltip: true }, render: (r: any) => h('span', [r.target || '', r.targetId || ''].filter(Boolean).join(' #') || '—') },
  { title: '变更前', key: 'beforeValue', minWidth: 150, ellipsis: { tooltip: true }, render: (r: any) => h('span', { class: 'muted small' }, r.beforeValue || r.detail || '—') },
  { title: '变更后', key: 'afterValue', minWidth: 150, ellipsis: { tooltip: true }, render: (r: any) => h('span', { class: 'small' }, r.afterValue || '—') },
  { title: 'IP 地址', key: 'ip', width: 130, render: (r: any) => h('span', { class: 'num' }, r.ip || '—') },
  { title: '结果', key: 'result', width: 90, render: (r: any) => h(StatusTag, { text: r.result || '成功' }) }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>审计日志</h1>
        <p>只读；记录谁在何时改了什么前后值、IP 与结果，不记录口令等敏感信息；学校审计与平台审计分离，留存不少于 180 天</p>
      </div>
    </div>
    <DataTable :loader="(p: any) => http.get('/tenant/system/audits', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="操作人 / 对象 / 内容" clearable size="small" style="width: 190px" />
        <n-input v-model:value="query.module" placeholder="模块（如 门户管理）" clearable size="small" style="width: 150px" />
        <n-input v-model:value="query.startDate" placeholder="开始日期 yyyy-MM-dd" clearable size="small" style="width: 160px" />
        <n-input v-model:value="query.endDate" placeholder="结束日期 yyyy-MM-dd" clearable size="small" style="width: 160px" />
      </template>
    </DataTable>
  </div>
</template>
