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
const tableRef = ref<any>(null)
const USER_TYPES = ['学生', '教职工', '校外访客', '维修师傅', '场馆管理员', '活动主办方', '跑腿接单员', '平台运营', '学校领导', '后勤管理员']
const roles = ref<any[]>([])
const orgs = ref<any[]>([])
const show = ref(false)
const saving = ref(false)

const empty = () => ({ id: null as number | null, username: '', realName: '', userType: '教职工', phone: '', email: '', orgId: null as number | null, studentNo: '', certified: false, roleIds: [] as number[], status: 1 })
const form = reactive<any>(empty())

async function loadOptions() {
  try {
    const [r, o] = await Promise.all([http.get('/tenant/system/roles/options'), http.get('/tenant/system/orgs')])
    roles.value = pageList(r)
    orgs.value = pageList(o)
  } catch (e) {}
}
onMounted(loadOptions)

function openCreate() {
  Object.assign(form, empty())
  show.value = true
}
function openEdit(row: any) {
  Object.assign(form, empty(), {
    id: row.id, username: row.username, realName: row.realName || '', userType: row.userType || '教职工', phone: row.phone || '',
    email: row.email || '', orgId: row.orgId ?? null, studentNo: row.studentNo || '', certified: row.certified === 1, roleIds: row.roleIds || [], status: row.status ?? 1
  })
  show.value = true
}

async function save() {
  if (!form.username.trim()) return toast('warning', '请填写账号')
  if (!form.realName.trim()) return toast('warning', '请填写姓名')
  saving.value = true
  try {
    if (form.id) {
      await http.put(`/tenant/system/users/${form.id}`, { ...form, certified: form.certified ? 1 : 0 })
    } else {
      await http.post('/tenant/system/users', { ...form, certified: form.certified ? 1 : 0 })
    }
    toast('success', form.id ? '用户信息已更新' : '账号已创建，初始口令为学校统一初始口令，首次登录强制改密')
    show.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function resetPwd(row: any) {
  dialog.warning({
    title: '重置登录密码', content: `确认将账号「${row.username}」的密码重置为学校统一初始口令？重置后该账号全部会话立即失效，下次登录必须修改密码。`, positiveText: '确认重置', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        const res: any = await http.post(`/tenant/system/users/${row.id}/reset-password`, {})
        toast('success', (res && res.message) || '密码已重置')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const columns = computed(() => [
  { title: '账号', key: 'username', width: 120 },
  { title: '姓名', key: 'realName', width: 100 },
  { title: '账号类型', key: 'userType', width: 110 },
  { title: '手机号', key: 'phone', width: 130, render: (r: any) => h('span', { class: 'num' }, r.phone || '—') },
  { title: '组织单元', key: 'orgName', width: 120, render: (r: any) => h('span', r.orgName || '—') },
  { title: '角色', key: 'roleNames', minWidth: 140, render: (r: any) => h('span', (r.roleNames || []).join('、') || '—') },
  { title: '密码状态', key: 'passwordSet', width: 110, render: (r: any) => h(StatusTag, { text: r.mustChangePwd === 1 ? '需修改初始密码' : (r.passwordSet === false ? '未设置' : '已设置') }) },
  { title: '认证', key: 'certified', width: 80, render: (r: any) => h(StatusTag, { text: r.certified === 1 ? '已实名' : '未实名' }) },
  { title: '状态', key: 'status', width: 80, render: (r: any) => h(StatusTag, { text: r.status === 1 ? '启用' : '停用' }) },
  { title: '创建时间', key: 'createdAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  {
    title: '操作', key: 'ops', width: 140, fixed: 'right',
    render: (r: any) => h(NSpace, { size: 2 }, () => [
      h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => openEdit(r) }, () => '编辑'),
      h(NButton, { size: 'tiny', quaternary: true, type: 'warning', disabled: auth.readOnly, onClick: () => resetPwd(r) }, () => '重置密码')
    ])
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>用户管理</h1>
        <p>账号列表不展示密码列，仅显示密码设置状态；初始口令与重置口令均不在页面和接口中回显；角色与数据范围决定可见单据</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="(p: any) => http.get('/tenant/system/users', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="账号 / 姓名 / 手机号" clearable size="small" style="width: 200px" />
        <n-select v-model:value="query.userType" :options="USER_TYPES.map((s) => ({ label: s, value: s }))" placeholder="全部账号类型" clearable size="small" style="width: 150px" />
      </template>
      <template #toolbar>
        <span class="muted small">对账与导出按当前账号角色数据范围过滤，手机号自动脱敏</span>
        <n-button size="small" type="primary" class="write-only" :disabled="auth.readOnly" @click="openCreate">新增用户</n-button>
      </template>
    </DataTable>

    <n-modal v-model:show="show" preset="card" style="width: 720px; max-width: 96vw" :title="form.id ? '编辑用户' : '新增用户'" :mask-closable="false">
      <n-form label-placement="top">
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="账号" required><n-input v-model:value="form.username" :disabled="!!form.id" placeholder="3–30 位字母、数字或下划线" :maxlength="30" /></n-form-item>
          <n-form-item label="姓名" required><n-input v-model:value="form.realName" :maxlength="30" /></n-form-item>
          <n-form-item label="账号类型" required><n-select v-model:value="form.userType" :options="USER_TYPES.map((s) => ({ label: s, value: s }))" /></n-form-item>
          <n-form-item label="手机号"><n-input v-model:value="form.phone" :maxlength="11" placeholder="11 位手机号" /></n-form-item>
          <n-form-item label="邮箱"><n-input v-model:value="form.email" :maxlength="60" /></n-form-item>
          <n-form-item label="所属组织单元"><n-select v-model:value="form.orgId" clearable :options="orgs.map((o: any) => ({ label: o.orgName, value: o.id }))" /></n-form-item>
          <n-form-item label="学号 / 工号"><n-input v-model:value="form.studentNo" :maxlength="30" /></n-form-item>
          <n-form-item label="状态"><n-select v-model:value="form.status" :options="[{ label: '启用', value: 1 }, { label: '停用', value: 0 }]" /></n-form-item>
        </div>
        <n-form-item label="分配角色">
          <n-select v-model:value="form.roleIds" multiple :options="roles.map((r: any) => ({ label: r.roleName || r.label, value: r.id }))" placeholder="请选择角色（决定菜单权限与数据范围）" />
        </n-form-item>
        <n-form-item label="实名认证"><n-switch v-model:value="form.certified" /></n-form-item>
        <div v-if="!form.id" class="form-hint">新建账号的初始口令为学校统一初始口令，不在页面回显；首次登录强制修改密码。</div>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="save">保存用户</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
