<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtTime } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const tableRef = ref<any>(null)
const rows = ref<any[]>([])
const show = ref(false)
const saving = ref(false)
const TEMPLATES = ['列表', '单页', '案例', '相册']

const empty = () => ({ id: null as number | null, categoryName: '', parentId: 0, path: '', boundTemplate: '列表', sortNo: 0, visible: true, isExternal: false, externalUrl: '', seoTitle: '', seoKeywords: '', seoDescription: '' })
const form = reactive<any>(empty())

const parentOptions = computed(() => [{ label: '顶级栏目', value: 0 }, ...rows.value.filter((r) => r.id !== form.id).map((r) => ({ label: r.categoryName, value: r.id }))])

async function loadAll() {
  try {
    rows.value = ((await http.get('/tenant/cms/categories')) || []) as any[]
  } catch (e) {
    rows.value = []
  }
}
onMounted(loadAll)

const loader = async () => {
  const list = ((await http.get('/tenant/cms/categories')) || []) as any[]
  rows.value = list
  return list
}

function openCreate() {
  Object.assign(form, empty())
  show.value = true
}
function openEdit(row: any) {
  Object.assign(form, empty(), row)
  form.visible = row.visible === 1
  form.isExternal = row.isExternal === 1
  show.value = true
}

async function save() {
  if (!form.categoryName.trim()) return toast('warning', '请填写栏目名称')
  saving.value = true
  try {
    await http.post('/tenant/cms/categories', { ...form, visible: form.visible, isExternal: form.isExternal })
    toast('success', '栏目已保存，门户导航即时生效')
    show.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function remove(row: any) {
  dialog.error({
    title: '删除栏目', content: `确认删除栏目「${row.categoryName}」？存在子栏目或内容的栏目不允许删除。`, positiveText: '确认删除', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.del(`/tenant/cms/categories/${row.id}`)
        toast('success', '栏目已删除')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

async function move(row: any, dir: number) {
  const list = rows.value.slice().sort((a, b) => (a.sortNo ?? 0) - (b.sortNo ?? 0) || a.id - b.id)
  const idx = list.findIndex((r) => r.id === row.id)
  const swap = list[idx + dir]
  if (idx < 0 || !swap) return
  const items = list.map((r, i) => ({ id: r.id, parentId: r.parentId || 0, sortNo: i }))
  const a = items.find((x) => x.id === row.id)!
  const b = items.find((x) => x.id === swap.id)!
  const t = a.sortNo; a.sortNo = b.sortNo; b.sortNo = t
  try {
    await http.post('/tenant/cms/categories/sort', { items })
    toast('success', '排序已调整')
    tableRef.value && tableRef.value.load()
  } catch (e) {}
}

const columns = computed(() => [
  { title: '排序', key: 'sortNo', width: 70, align: 'right' },
  { title: '栏目名称', key: 'categoryName', minWidth: 150 },
  { title: '访问路径', key: 'path', width: 150 },
  { title: '绑定模板', key: 'boundTemplate', width: 100 },
  { title: '内容数', key: 'contentCount', width: 80, align: 'right' },
  { title: '是否显示', key: 'visible', width: 100, render: (r: any) => h(StatusTag, { text: r.visible === 1 ? '显示' : '隐藏' }) },
  { title: '外部链接', key: 'isExternal', width: 110, render: (r: any) => r.isExternal === 1 ? h('span', { class: 'num' }, r.externalUrl || '外链') : h('span', { class: 'muted' }, '站内栏目') },
  { title: '创建时间', key: 'createdAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  {
    title: '操作', key: 'ops', width: 230, fixed: 'right',
    render: (r: any) => h(NSpace, { size: 2 }, () => [
      h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => openEdit(r) }, () => '编辑'),
      h(NButton, { size: 'tiny', quaternary: true, disabled: auth.readOnly, onClick: () => move(r, -1) }, () => '上移'),
      h(NButton, { size: 'tiny', quaternary: true, disabled: auth.readOnly, onClick: () => move(r, 1) }, () => '下移'),
      h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly || (r.contentCount || 0) > 0, title: (r.contentCount || 0) > 0 ? '有内容的栏目禁止删除' : '', onClick: () => remove(r) }, () => '删除')
    ])
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>门户栏目管理</h1>
        <p>栏目最多 3 级；隐藏后门户不可见；有内容的栏目禁止删除；保存或排序后自动刷新门户缓存</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="loader" :columns="columns" :page-size="50">
      <template #toolbar>
        <span class="muted small">共 {{ rows.length }} 个栏目</span>
        <n-button size="small" type="primary" class="write-only" :disabled="auth.readOnly" @click="openCreate">新建栏目</n-button>
      </template>
    </DataTable>

    <n-modal v-model:show="show" preset="card" style="width: 720px; max-width: 96vw" :title="form.id ? '编辑栏目' : '新建栏目'" :mask-closable="false">
      <n-form label-placement="top">
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="栏目名称" required><n-input v-model:value="form.categoryName" placeholder="如：通知公告" :maxlength="30" /></n-form-item>
          <n-form-item label="上级栏目"><n-select v-model:value="form.parentId" :options="parentOptions" /></n-form-item>
          <n-form-item label="访问路径"><n-input v-model:value="form.path" placeholder="如 /news；留空自动生成 /c/xxxxx" :maxlength="80" /></n-form-item>
          <n-form-item label="绑定模板"><n-select v-model:value="form.boundTemplate" :options="TEMPLATES.map((t) => ({ label: t, value: t }))" /></n-form-item>
          <n-form-item label="排序值"><n-input-number v-model:value="form.sortNo" :min="0" :max="9999" style="width: 100%" /></n-form-item>
          <div style="display: flex; align-items: center; gap: 24px; padding-top: 28px">
            <n-form-item label="是否显示" style="margin: 0"><n-switch v-model:value="form.visible" /></n-form-item>
            <n-form-item label="外部链接" style="margin: 0"><n-switch v-model:value="form.isExternal" /></n-form-item>
          </div>
        </div>
        <n-form-item v-if="form.isExternal" label="外链地址"><n-input v-model:value="form.externalUrl" placeholder="https://…（仅支持 http/https）" /></n-form-item>
        <n-form-item label="SEO 标题"><n-input v-model:value="form.seoTitle" :maxlength="80" placeholder="选填，列表页标题" /></n-form-item>
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="SEO 关键词"><n-input v-model:value="form.seoKeywords" placeholder="英文逗号分隔" :maxlength="120" /></n-form-item>
          <n-form-item label="SEO 描述"><n-input v-model:value="form.seoDescription" :maxlength="200" /></n-form-item>
        </div>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="save">保存栏目</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
