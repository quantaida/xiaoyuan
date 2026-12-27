<script setup lang="ts">
import { computed, h, ref } from 'vue'
import { http } from '@/api/http'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtTime } from '@/utils/format'

const tab = ref<'jobs' | 'exports'>('jobs')
const jobTable = ref<any>(null)
const expTable = ref<any>(null)

const jobColumns = computed(() => [
  { title: '任务名称', key: 'jobName', width: 140 },
  { title: '分组', key: 'jobGroup', width: 110 },
  { title: '状态', key: 'status', width: 90, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '开始时间', key: 'startedAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.startedAt)) },
  { title: '结束时间', key: 'finishedAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.finishedAt)) },
  { title: '耗时(ms)', key: 'durationMs', width: 90, align: 'right' },
  { title: '执行说明', key: 'detail', minWidth: 160, ellipsis: { tooltip: true } },
  { title: '失败原因', key: 'failReason', minWidth: 160, ellipsis: { tooltip: true }, render: (r: any) => h('span', { class: r.failReason ? 'small' : 'muted' }, r.failReason || '—') }
])

const expColumns = computed(() => [
  { title: '任务编号', key: 'taskNo', width: 170, render: (r: any) => h('span', { class: 'num' }, r.taskNo || ('#' + r.id)) },
  { title: '模块', key: 'module', width: 110 },
  { title: '文件名', key: 'fileName', minWidth: 200, ellipsis: { tooltip: true }, render: (r: any) => h('span', r.fileName || '—') },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '行数', key: 'rowCount', width: 90, align: 'right', render: (r: any) => h('span', { class: 'num' }, r.rowCount ?? r.totalRows ?? '—') },
  { title: '创建时间', key: 'createdAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  { title: '完成时间', key: 'finishedAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.finishedAt)) }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>定时任务与导出任务</h1>
        <p>定时任务按未归档学校分片执行，单校失败不影响其他学校，每次执行记录状态、耗时与失败原因；导出超过 5000 条自动转异步，完成后站内信通知下载</p>
      </div>
    </div>
    <n-tabs v-model:value="tab" type="line" animated>
      <n-tab-pane name="jobs" tab="定时任务执行记录">
        <DataTable ref="jobTable" :key="'j'" :loader="(p: any) => http.get('/tenant/system/job-logs', p)" :columns="jobColumns" :page-size="10">
          <template #filters="{ query }">
            <n-input v-model:value="query.jobName" placeholder="任务名称" clearable size="small" style="width: 180px" />
            <n-select v-model:value="query.status" :options="[{ label: '成功', value: '成功' }, { label: '失败', value: '失败' }]" placeholder="全部状态" clearable size="small" style="width: 120px" />
          </template>
          <template #toolbar>
            <span class="muted small">任务清单：报修超时扫描、场馆核销/爽约扫描、活动结束与签到统计、跑腿自动完成、反馈超时与升级、缴费单关闭、门户定时发布、异步导出执行、学校到期提醒、逾期账单联动欠费</span>
          </template>
        </DataTable>
      </n-tab-pane>
      <n-tab-pane name="exports" tab="异步导出任务">
        <DataTable ref="expTable" :key="'e'" :loader="(p: any) => http.get('/tenant/system/export-tasks', p)" :columns="expColumns" :page-size="10" />
      </n-tab-pane>
    </n-tabs>
  </div>
</template>
