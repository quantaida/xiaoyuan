<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtTime, pageList } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const tab = ref<'accounts' | 'roles'>('accounts')
const accountTable = ref<any>(null)
const roles = ref<any[]>([])
const show = ref(false)
const saving = ref(false)
const form = reactive<any>({ id: null as number | null, username: '', realName: '', phone: '', email: '', roleIds: [] as number[], status: 1, password: '' })

async function loadRoles() {
  try {
    roles.value = pageList(await http.get('/platform/roles'))
  } catch (e) {
    roles.value = []
  }
}
onMounted(loadRoles)

function openCreate() {
  Object.assign(form, { id: null, username: '', realName: '', phone: '', email: '', roleIds: [], status: 1, password: '' })
  show.value = true
}
function openEdit(row: any) {
  Object.assign(form, { id: row.id, username: row.username, realName: row.realName || '', phone: row.phone || '', email: row.email || '', roleIds: row.roleIds || [], status: row.status ?? 1, password: '' })
  show.value = true
}

async function save() {
  if (!form.username.trim()) return toast('warning', '请填写账号')
  if (!form.realName.trim()) return toast('warning', '请填写姓名')
  if (!form.roleIds.length) return toast('warning', '请至少选择一个平台角色')
  saving.value = true
  try {
    if (form.id) await http.put(`/platform/accounts/${form.id}`, { realName: form.realName, phone: form.phone, email: form.email, status: form.status, roleIds: form.roleIds })
    else await http.post('/platform/accounts', { ...form })
    toast('success', form.id ? '平台账号已更新' : '平台账号已创建；初始口令不在页面回显，首次登录强制修改')
    show.value = false
    accountTable.value && accountTable.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function resetPwd(row: any) {
  dialog.warning({
    title: '重置平台账号密码', content: `确认重置账号「${row.username}」的密码为平台统一初始口令？该账号全部会话立即失效，下次登录强制改密。`, positiveText: '确认重置', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        const res: any = await http.post(`/platform/accounts/${row.id}/reset-password`, {})
        toast('success', (res && res.message) || '密码已重置')
        accountTable.value && accountTable.value.load()
      } catch (e) {}
    }
  })
}

const accountColumns = computed(() => [
  { title: '账号', key: 'username', width: 120 },
  { title: '姓名', key: 'realName', width: 100 },
  { title: '账号类型', key: 'userType', width: 110 },
  { title: '角色', key: 'roleNames', minWidth: 150, render: (r: any) => h('span', (r.roleNames || []).join('、') || '—') },
  { title: '手机号', key: 'phone', width: 120, render: (r: any) => h('span', { class: 'num' }, r.phone || '—') },
  { title: '密码状态', key: 'mustChangePwd', width: 120, render: (r: any) => h(StatusTag, { text: r.mustChangePwd === 1 ? '需修改初始密码' : (r.passwordSet === false ? '未设置' : '已设置') }) },
  { title: '状态', key: 'status', width: 80, render: (r: any) => h(StatusTag, { text: r.status === 1 ? '启用' : '停用' }) },
  { title: '最近登录', key: 'lastLoginAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.lastLoginAt)) },
  {
    title: '操作', key: 'ops', width: 150, fixed: 'right',
    render: (r: any) => h(NSpace, { size: 2 }, () => [
      h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => openEdit(r) }, () => '编辑'),
      h(NButton, { size: 'tiny', quaternary: true, type: 'warning', disabled: auth.readOnly || r.username === 'system', onClick: () => resetPwd(r) }, () => '重置密码')
    ])
  }
])

const roleColumns = computed(() => [
  { title: '角色名称', key: 'roleName', width: 160 },
  { title: '角色标识（内部）', key: 'roleCode', width: 180, render: (r: any) => h('span', { class: 'num muted small' }, r.roleCode) },
  { title: '数据范围', key: 'dataScope', width: 110 },
  { title: '备注', key: 'remark', minWidth: 200, ellipsis: { tooltip: true } },
  { title: '状态', key: 'status', width: 90, render: (r: any) => h(StatusTag, { text: r.status === 1 ? '启用' : '停用' }) }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>账号与角色</h1>
        <p>平台账号仅可登录平台运营端，与学校后台角色两套体系不混用；账号列表不展示密码，重置后为平台统一初始口令并强制首次改密</p>
      </div>
    </div>
    <n-tabs v-model:value="tab" type="line" animated>
      <n-tab-pane name="accounts" tab="平台账号">
        <DataTable ref="accountTable" :key="'acc'" :loader="(p: any) => http.get('/platform/accounts', p)" :columns="accountColumns" :page-size="10">
          <template #filters="{ query }">
            <n-input v-model:value="query.keyword" placeholder="账号 / 姓名 / 手机号" clearable size="small" style="width: 200px" />
          </template>
          <template #toolbar>
            <span class="muted small">平台超管、平台运营、平台财务三类内置角色由系统初始化</span>
            <n-button size="small" type="primary" class="write-only" :disabled="auth.readOnly" @click="openCreate">新增平台账号</n-button>
          </template>
        </DataTable>
      </n-tab-pane>
      <n-tab-pane name="roles" tab="平台角色">
        <DataTable :key="'role'" :loader="async () => pageList(await http.get('/platform/roles'))" :columns="roleColumns" :page-size="20" />
      </n-tab-pane>
    </n-tabs>

    <n-modal v-model:show="show" preset="card" style="width: 600px; max-width: 96vw" :title="form.id ? '编辑平台账号' : '新增平台账号'" :mask-closable="false">
      <n-form label-placement="top">
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="账号" required><n-input v-model:value="form.username" :disabled="!!form.id" placeholder="3–30 位字母、数字或下划线" :maxlength="30" /></n-form-item>
          <n-form-item label="姓名" required><n-input v-model:value="form.realName" :maxlength="30" /></n-form-item>
          <n-form-item label="手机号"><n-input v-model:value="form.phone" :maxlength="11" /></n-form-item>
          <n-form-item label="邮箱"><n-input v-model:value="form.email" :maxlength="60" /></n-form-item>
          <n-form-item v-if="!form.id" label="初始口令（选填）"><n-input v-model:value="form.password" type="password" show-password-on="click" placeholder="留空使用平台统一初始口令（不回显）" autocomplete="new-password" /></n-form-item>
          <n-form-item label="状态"><n-select v-model:value="form.status" :options="[{ label: '启用', value: 1 }, { label: '停用', value: 0 }]" /></n-form-item>
        </div>
        <n-form-item label="平台角色" required>
          <n-select v-model:value="form.roleIds" multiple :options="roles.map((r: any) => ({ label: r.roleName, value: r.id }))" placeholder="请选择平台角色（平台超管 / 平台运营 / 平台财务）" />
        </n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="save">保存账号</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
