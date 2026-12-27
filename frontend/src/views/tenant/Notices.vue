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
const form = reactive<any>({ id: null, title: '', content: '', noticeScope: '全校', status: '草稿' })

function openCreate() {
  Object.assign(form, { id: null, title: '', content: '', noticeScope: '全校', status: '草稿' })
  show.value = true
}
function openEdit(row: any) {
  Object.assign(form, { id: row.id, title: row.title, content: row.content, noticeScope: row.noticeScope || '全校', status: row.status || '草稿' })
  show.value = true
}

async function save() {
  if (!form.title.trim()) return toast('warning', '请填写公告标题')
  if (!form.content.trim()) return toast('warning', '请填写公告内容')
  saving.value = true
  try {
    await http.post('/tenant/system/notices', { ...form })
    toast('success', '通知公告已保存')
    show.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row: any) {
  try {
    const next = row.status === '已发布' ? '草稿' : '已发布'
    await http.post(`/tenant/system/notices/${row.id}/status`, { status: next })
    toast('success', next === '已发布' ? '公告已发布，校内用户可见' : '公告已撤回为草稿')
    tableRef.value && tableRef.value.load()
  } catch (e) {}
}

function remove(row: any) {
  dialog.error({
    title: '删除公告', content: `确认删除公告「${row.title}」？`, positiveText: '确认删除', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.del(`/tenant/system/notices/${row.id}`)
        toast('success', '公告已删除')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const columns = computed(() => [
  { title: '公告标题', key: 'title', minWidth: 220, ellipsis: { tooltip: true } },
  { title: '范围', key: 'noticeScope', width: 90 },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '发布时间', key: 'publishAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.publishAt)) },
  { title: '更新时间', key: 'updatedAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.updatedAt)) },
  {
    title: '操作', key: 'ops', width: 200, fixed: 'right',
    render: (r: any) => h(NSpace, { size: 2 }, () => [
      h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => openEdit(r) }, () => '编辑'),
      h(NButton, { size: 'tiny', quaternary: true, disabled: auth.readOnly, onClick: () => toggleStatus(r) }, () => r.status === '已发布' ? '撤回' : '发布'),
      h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly, onClick: () => remove(r) }, () => '删除')
    ])
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>通知公告</h1>
        <p>面向全校或指定范围发布站内通知；公告正文中的脚本标签在保存时自动剔除</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="(p: any) => http.get('/tenant/system/notices', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="公告标题关键词" clearable size="small" style="width: 220px" />
      </template>
      <template #toolbar>
        <span class="muted small">发布后将出现在校内用户站内信与公告列表</span>
        <n-button size="small" type="primary" class="write-only" :disabled="auth.readOnly" @click="openCreate">新建公告</n-button>
      </template>
    </DataTable>

    <n-modal v-model:show="show" preset="card" style="width: 680px; max-width: 96vw" :title="form.id ? '编辑公告' : '新建公告'" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="公告标题" required><n-input v-model:value="form.title" :maxlength="100" show-count /></n-form-item>
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="发布范围"><n-select v-model:value="form.noticeScope" :options="['全校', '教职工', '学生', '后勤部门'].map((s) => ({ label: s, value: s }))" /></n-form-item>
          <n-form-item label="状态"><n-select v-model:value="form.status" :options="[{ label: '草稿', value: '草稿' }, { label: '已发布', value: '已发布' }]" /></n-form-item>
        </div>
        <n-form-item label="公告内容" required><n-input v-model:value="form.content" type="textarea" :rows="8" :maxlength="5000" show-count placeholder="请输入公告正文" /></n-form-item>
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
