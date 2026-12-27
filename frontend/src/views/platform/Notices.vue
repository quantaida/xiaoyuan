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
const show = ref(false)
const saving = ref(false)
const form = reactive<any>({ id: null as number | null, title: '', content: '', noticeScope: '全部学校', status: '已发布' })

function openCreate() {
  Object.assign(form, { id: null, title: '', content: '', noticeScope: '全部学校', status: '已发布' })
  show.value = true
}
function openEdit(row: any) {
  Object.assign(form, { id: row.id, title: row.title, content: row.content, noticeScope: row.noticeScope || '全部学校', status: row.status || '草稿' })
  show.value = true
}

async function save() {
  if (!form.title.trim()) return toast('warning', '请填写公告标题')
  if (!form.content.trim()) return toast('warning', '请填写公告内容')
  saving.value = true
  try {
    if (form.id) await http.put(`/platform/notices/${form.id}`, { ...form })
    else await http.post('/platform/notices', { ...form })
    toast('success', '平台公告已保存')
    show.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function remove(row: any) {
  dialog.error({
    title: '删除平台公告', content: `确认删除公告「${row.title}」？`, positiveText: '确认删除', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.del(`/platform/notices/${row.id}`)
        toast('success', '公告已删除')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const columns = computed(() => [
  { title: '公告标题', key: 'title', minWidth: 220, ellipsis: { tooltip: true } },
  { title: '发布范围', key: 'noticeScope', width: 110 },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '发布时间', key: 'publishAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.publishAt)) },
  { title: '更新时间', key: 'updatedAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.updatedAt)) },
  {
    title: '操作', key: 'ops', width: 140, fixed: 'right',
    render: (r: any) => h(NSpace, { size: 2 }, () => [
      h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => openEdit(r) }, () => '编辑'),
      h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly, onClick: () => remove(r) }, () => '删除')
    ])
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>平台公告</h1>
        <p>面向全部学校或指定范围发布平台级公告（如升级维护、政策调整、续费提醒）</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="(p: any) => http.get('/platform/notices', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="公告标题关键词" clearable size="small" style="width: 220px" />
      </template>
      <template #toolbar>
        <span class="muted small">平台公告与各学校校内公告相互独立</span>
        <n-button size="small" type="primary" class="write-only" :disabled="auth.readOnly" @click="openCreate">新建平台公告</n-button>
      </template>
    </DataTable>

    <n-modal v-model:show="show" preset="card" style="width: 680px; max-width: 96vw" :title="form.id ? '编辑平台公告' : '新建平台公告'" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="公告标题" required><n-input v-model:value="form.title" :maxlength="100" show-count /></n-form-item>
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="发布范围"><n-select v-model:value="form.noticeScope" :options="['全部学校', '试用学校', '付费学校', '仅平台内部'].map((s) => ({ label: s, value: s }))" /></n-form-item>
          <n-form-item label="状态"><n-select v-model:value="form.status" :options="[{ label: '草稿', value: '草稿' }, { label: '已发布', value: '已发布' }]" /></n-form-item>
        </div>
        <n-form-item label="公告内容" required><n-input v-model:value="form.content" type="textarea" :rows="8" :maxlength="5000" show-count /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="save">保存公告</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
