<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import { pageList } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const tableRef = ref<any>(null)
const rows = ref<any[]>([])
const ORG_TYPES = ['校区', '院系', '班级', '部门']
const show = ref(false)
const saving = ref(false)
const form = reactive<any>({ id: null, orgName: '', orgType: '部门', parentId: 0, sortNo: 0 })

async function loader() {
  const list = pageList(await http.get('/tenant/system/orgs'))
  rows.value = list
  return list
}
onMounted(() => { loader().catch(() => {}) })

const parentOptions = computed(() => [{ label: '顶级组织', value: 0 }, ...rows.value.filter((r) => r.id !== form.id).map((r) => ({ label: r.orgName, value: r.id }))])

function openCreate() {
  Object.assign(form, { id: null, orgName: '', orgType: '部门', parentId: 0, sortNo: 0 })
  show.value = true
}
function openEdit(row: any) {
  Object.assign(form, { id: row.id, orgName: row.orgName, orgType: row.orgType, parentId: row.parentId || 0, sortNo: row.sortNo || 0 })
  show.value = true
}

async function save() {
  if (!form.orgName.trim()) return toast('warning', '请填写组织名称')
  saving.value = true
  try {
    await http.post('/tenant/system/orgs', { ...form })
    toast('success', '组织单元已保存')
    show.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function remove(row: any) {
  dialog.error({
    title: '删除组织单元', content: `确认删除「${row.orgName}」？存在下级组织或成员时会被服务端拦截。`, positiveText: '确认删除', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.del(`/tenant/system/orgs/${row.id}`)
        toast('success', '组织单元已删除')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const columns = computed(() => [
  { title: '组织名称', key: 'orgName', minWidth: 180 },
  { title: '类型', key: 'orgType', width: 100 },
  { title: '层级路径', key: 'path', width: 140, render: (r: any) => h('span', { class: 'num muted' }, r.path || '—') },
  { title: '排序', key: 'sortNo', width: 80, align: 'right' },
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
        <h1>组织单元</h1>
        <p>校区 / 院系 / 班级 / 部门构成组织树，角色数据范围「本组织单元」「本校区」据此过滤可见数据</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="loader" :columns="columns" :page-size="50">
      <template #toolbar>
        <span class="muted small">共 {{ rows.length }} 个组织单元</span>
        <n-button size="small" type="primary" class="write-only" :disabled="auth.readOnly" @click="openCreate">新建组织</n-button>
      </template>
    </DataTable>

    <n-modal v-model:show="show" preset="card" style="width: 520px; max-width: 96vw" :title="form.id ? '编辑组织单元' : '新建组织单元'" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="组织名称" required><n-input v-model:value="form.orgName" :maxlength="40" /></n-form-item>
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="组织类型"><n-select v-model:value="form.orgType" :options="ORG_TYPES.map((t) => ({ label: t, value: t }))" /></n-form-item>
          <n-form-item label="上级组织"><n-select v-model:value="form.parentId" :options="parentOptions" /></n-form-item>
          <n-form-item label="排序值"><n-input-number v-model:value="form.sortNo" :min="0" :max="9999" style="width: 100%" /></n-form-item>
        </div>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="save">保存组织</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
