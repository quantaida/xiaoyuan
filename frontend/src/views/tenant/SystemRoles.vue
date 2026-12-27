<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import { fmtTime, pageList } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const tableRef = ref<any>(null)
const SCOPES = ['本人', '本组织单元', '本校区', '全校']
const menus = ref<any[]>([])
const show = ref(false)
const grantShow = ref(false)
const saving = ref(false)
const target = ref<any>(null)
const form = reactive<any>({ id: null, roleName: '', dataScope: '本组织单元', remark: '' })
const grantIds = ref<number[]>([])

async function loadMenus() {
  try {
    menus.value = pageList(await http.get('/tenant/system/menus', { terminal: 'PC' }))
  } catch (e) {
    menus.value = []
  }
}
onMounted(loadMenus)

function openCreate() {
  Object.assign(form, { id: null, roleName: '', dataScope: '本组织单元', remark: '' })
  show.value = true
}
function openEdit(row: any) {
  Object.assign(form, { id: row.id, roleName: row.roleName, dataScope: row.dataScope || '本组织单元', remark: row.remark || '' })
  show.value = true
}

async function save() {
  if (!form.roleName.trim()) return toast('warning', '请填写角色名称')
  saving.value = true
  try {
    if (form.id) await http.put(`/tenant/system/roles/${form.id}`, { ...form })
    else await http.post('/tenant/system/roles', { ...form })
    toast('success', '角色已保存')
    show.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function openGrant(row: any) {
  target.value = row
  grantIds.value = (row.menuIds || []).slice()
  grantShow.value = true
}

async function saveGrant() {
  saving.value = true
  try {
    await http.post(`/tenant/system/roles/${target.value.id}/menus`, { menuIds: grantIds.value })
    toast('success', '菜单权限已保存，相关账号重新登录后生效')
    grantShow.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function remove(row: any) {
  dialog.error({
    title: '删除角色', content: `确认删除角色「${row.roleName}」？内置角色或已分配用户的角色会被服务端拦截。`, positiveText: '确认删除', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.del(`/tenant/system/roles/${row.id}`)
        toast('success', '角色已删除')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const grantOptions = computed(() => menus.value.map((m: any) => ({ label: (m.parentId ? '　└ ' : '') + m.menuName + (m.permCode ? '（' + m.permCode + '）' : ''), value: m.id })))

const columns = computed(() => [
  { title: '角色名称', key: 'roleName', width: 150 },
  { title: '数据范围', key: 'dataScope', width: 110 },
  { title: '内置角色', key: 'builtin', width: 100, render: (r: any) => h('span', r.builtin === true || r.builtin === 1 ? '是' : '否') },
  { title: '已授权菜单数', key: 'menuIds', width: 120, align: 'right', render: (r: any) => h('span', { class: 'num' }, (r.menuIds || []).length) },
  { title: '备注', key: 'remark', minWidth: 160, ellipsis: { tooltip: true } },
  { title: '创建时间', key: 'createdAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  {
    title: '操作', key: 'ops', width: 200, fixed: 'right',
    render: (r: any) => h(NSpace, { size: 2 }, () => [
      h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => openEdit(r) }, () => '编辑'),
      h(NButton, { size: 'tiny', quaternary: true, onClick: () => openGrant(r) }, () => '菜单权限'),
      h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly || r.builtin === true || r.builtin === 1, onClick: () => remove(r) }, () => '删除')
    ])
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>角色权限</h1>
        <p>学校端角色与平台端角色两套不混用；菜单权限、按钮权限（权限码）与数据范围（本人 / 本组织单元 / 本校区 / 全校）三层生效</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="(p: any) => http.get('/tenant/system/roles', p)" :columns="columns" :page-size="50">
      <template #toolbar>
        <span class="muted small">内置角色的菜单权限可调整，角色本身不可删除</span>
        <n-button size="small" type="primary" class="write-only" :disabled="auth.readOnly" @click="openCreate">新建角色</n-button>
      </template>
    </DataTable>

    <n-modal v-model:show="show" preset="card" style="width: 520px; max-width: 96vw" :title="form.id ? '编辑角色' : '新建角色'" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="角色名称" required><n-input v-model:value="form.roleName" :maxlength="30" placeholder="仅使用中文业务角色名" /></n-form-item>
        <n-form-item label="数据范围"><n-select v-model:value="form.dataScope" :options="SCOPES.map((s) => ({ label: s, value: s }))" /></n-form-item>
        <n-form-item label="备注"><n-input v-model:value="form.remark" type="textarea" :rows="2" :maxlength="200" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="save">保存角色</n-button>
        </n-space>
      </template>
    </n-modal>

    <n-modal v-model:show="grantShow" preset="card" style="width: 640px; max-width: 96vw" :title="'菜单权限 · ' + (target ? target.roleName : '')" :mask-closable="false">
      <n-checkbox-group v-model:value="grantIds">
        <n-space vertical :size="8" style="max-height: 420px; overflow-y: auto; width: 100%">
          <n-checkbox v-for="o in grantOptions" :key="o.value" :value="o.value" :label="o.label" />
        </n-space>
      </n-checkbox-group>
      <div class="form-hint" style="margin-top: 12px">勾选的菜单及其权限码将授予该角色；未勾选的菜单对角色不可见，对应接口返回 403。</div>
      <template #footer>
        <n-space justify="end">
          <n-button @click="grantShow = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="saveGrant">保存权限</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
