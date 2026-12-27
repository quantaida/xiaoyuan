<script setup lang="ts">
import { computed, h } from 'vue'
import { http } from '@/api/http'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtTime } from '@/utils/format'

const columns = computed(() => [
  { title: '登录时间', key: 'createdAt', width: 165, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  { title: '账号', key: 'username', width: 120 },
  { title: '登录端', key: 'loginType', width: 110 },
  { title: 'IP 地址', key: 'ip', width: 130, render: (r: any) => h('span', { class: 'num' }, r.ip || '—') },
  { title: '结果', key: 'success', width: 90, render: (r: any) => h(StatusTag, { text: r.success === 1 || r.success === true ? '成功' : '失败' }) },
  { title: '失败原因', key: 'failReason', width: 160, ellipsis: { tooltip: true }, render: (r: any) => h('span', r.failReason || '—') },
  { title: '设备信息', key: 'userAgent', minWidth: 200, ellipsis: { tooltip: true } }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>登录日志</h1>
        <p>记录每次登录的时间、端、IP、结果与失败原因；连续 5 次失败锁定 15 分钟；强制下线请到「个人中心 → 登录记录」操作</p>
      </div>
    </div>
    <DataTable :loader="(p: any) => http.get('/tenant/system/login-logs', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="账号 / IP" clearable size="small" style="width: 180px" />
        <n-select v-model:value="query.success" :options="[{ label: '成功', value: 1 }, { label: '失败', value: 0 }]" placeholder="全部结果" clearable size="small" style="width: 120px" />
      </template>
    </DataTable>
  </div>
</template>
