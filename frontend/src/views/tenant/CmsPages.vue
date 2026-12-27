<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import RichEditor from '@/components/RichEditor.vue'
import { fmtTime, pageList } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const tableRef = ref<any>(null)
const rows = ref<any[]>([])
const show = ref(false)
const saving = ref(false)

const BUILTIN = ['about', 'contact', 'privacy', 'agreement', 'guide', 'service-hall']
const empty = () => ({ id: null as number | null, pageCode: '', pageName: '', title: '', content: '', seoTitle: '', seoKeywords: '', seoDescription: '', status: '已发布' })
const form = reactive<any>(empty())

async function loader() {
  const list = pageList(await http.get('/tenant/cms/single-pages'))
  rows.value = list
  return list
}
onMounted(() => { loader().catch(() => {}) })

function openEdit(row: any) {
  Object.assign(form, empty(), row)
  show.value = true
}

async function save() {
  if (!form.pageCode.trim()) return toast('warning', '请填写页面编码')
  if (!form.pageName.trim()) return toast('warning', '请填写页面名称')
  saving.value = true
  try {
    await http.post('/tenant/cms/single-pages', { ...form })
    toast('success', '单页已保存')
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
    await http.post(`/tenant/cms/single-pages/${row.id}/status`, { status: next })
    toast('success', next === '已发布' ? '已发布，门户可见' : '已下线/草稿，门户不可见')
    tableRef.value && tableRef.value.load()
  } catch (e) {}
}

function remove(row: any) {
  dialog.error({
    title: '删除单页', content: `确认删除单页「${row.pageName}」？内置单页不可删除。`, positiveText: '确认删除', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.del(`/tenant/cms/single-pages/${row.id}`)
        toast('success', '单页已删除')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const columns = computed(() => [
  { title: '页面名称', key: 'pageName', width: 140 },
  { title: '页面编码', key: 'pageCode', width: 130 },
  { title: '标题', key: 'title', minWidth: 180, ellipsis: { tooltip: true } },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '是否内置', key: 'builtin', width: 100, render: (r: any) => h('span', { class: r.builtin || BUILTIN.includes(r.pageCode) ? '' : 'muted' }, r.builtin || BUILTIN.includes(r.pageCode) ? '内置' : '自定义') },
  { title: '更新时间', key: 'updatedAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.updatedAt)) },
  {
    title: '操作', key: 'ops', width: 200, fixed: 'right',
    render: (r: any) => h(NSpace, { size: 2 }, () => [
      h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => openEdit(r) }, () => '编辑内容'),
      h(NButton, { size: 'tiny', quaternary: true, disabled: auth.readOnly, onClick: () => toggleStatus(r) }, () => r.status === '已发布' ? '下线' : '发布'),
      h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly || r.builtin || BUILTIN.includes(r.pageCode), onClick: () => remove(r) }, () => '删除')
    ])
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>门户单页管理</h1>
        <p>关于我们、联系我们、隐私政策、用户协议、办事指南、服务大厅为内置单页（不可删除）；可另建自定义单页 /p/{页面编码}</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="loader" :columns="columns" :page-size="50">
      <template #toolbar><span class="muted small">共 {{ rows.length }} 个单页；内置单页通过「编辑内容」修改正文</span></template>
    </DataTable>

    <n-modal v-model:show="show" preset="card" style="width: 980px; max-width: 96vw" :title="'编辑单页 · ' + form.pageName" :mask-closable="false">
      <n-form label-placement="top">
        <div style="display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px">
          <n-form-item label="页面编码" required><n-input v-model:value="form.pageCode" placeholder="小写字母、数字、短横线" :disabled="!!form.id" :maxlength="40" /></n-form-item>
          <n-form-item label="页面名称" required><n-input v-model:value="form.pageName" :maxlength="30" /></n-form-item>
          <n-form-item label="状态"><n-select v-model:value="form.status" :options="[{ label: '已发布', value: '已发布' }, { label: '草稿', value: '草稿' }]" /></n-form-item>
        </div>
        <n-form-item label="页面标题" required><n-input v-model:value="form.title" :maxlength="80" /></n-form-item>
        <n-form-item label="正文（富文本，保存与输出两次 XSS 白名单清洗）"><RichEditor v-model:value="form.content" :height="340" /></n-form-item>
        <div style="display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px">
          <n-form-item label="SEO 标题"><n-input v-model:value="form.seoTitle" :maxlength="80" /></n-form-item>
          <n-form-item label="SEO 关键词"><n-input v-model:value="form.seoKeywords" :maxlength="120" /></n-form-item>
          <n-form-item label="SEO 描述"><n-input v-model:value="form.seoDescription" :maxlength="200" /></n-form-item>
        </div>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="save">保存单页</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
