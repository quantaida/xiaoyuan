<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtTime } from '@/utils/format'

const auth = useAuthStore()
const router = useRouter()
const dialog = useDialog()
const tableRef = ref<any>(null)
const STATUSES = ['试用', '正常', '欠费', '停用', '到期']
const plans = ref<any[]>([])
const show = ref(false)
const saving = ref(false)
const renewShow = ref(false)
const target = ref<any>(null)
const form = reactive<any>({ schoolName: '', planId: null, schoolType: '本科院校', city: '', contactName: '', contactPhone: '', remark: '' })
const renewForm = reactive<any>({ mode: '正式', months: 12 })

onMounted(async () => {
  try { plans.value = (await http.get('/platform/plans')) || [] } catch (e) {}
})

function openCreate() {
  Object.assign(form, { schoolName: '', planId: plans.value.length ? plans.value[0].id : null, schoolType: '本科院校', city: '', contactName: '', contactPhone: '', remark: '' })
  show.value = true
}

async function createTenant() {
  if (!form.schoolName.trim()) return toast('warning', '请填写学校名称')
  if (!form.planId) return toast('warning', '请选择套餐')
  if (!form.contactName.trim()) return toast('warning', '请填写联系人')
  if (!/^1\d{10}$/.test(form.contactPhone || '')) return toast('warning', '请填写正确的 11 位联系人手机号')
  saving.value = true
  try {
    const res: any = await http.post('/platform/tenants', { ...form })
    toast('success', '学校已开通：默认角色、菜单、参数、字典、门户与存储目录已初始化' + (res && res.adminUsername ? '；管理员账号 ' + res.adminUsername : ''))
    show.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function openRenew(row: any) {
  target.value = row
  renewForm.mode = '正式'
  renewForm.months = 12
  renewShow.value = true
}

async function doRenew() {
  saving.value = true
  try {
    await http.post(`/platform/tenants/${target.value.id}/renew`, { mode: renewForm.mode, months: Number(renewForm.months) || 12 })
    toast('success', '续期成功')
    renewShow.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

async function enterReadOnly(row: any) {
  try {
    await auth.enterReadOnly(row.id, row.schoolName)
    router.push('/tenant/dashboard')
  } catch (e) {}
}

function changeStatus(row: any, action: string, label: string) {
  dialog.warning({
    title: label, content: `确认对「${row.schoolName}」执行${label}？该操作会写入平台审计日志。`, positiveText: '确认', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.post(`/platform/tenants/${row.id}/${action}`, {})
        toast('success', label + '成功')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

function removeTenant(row: any) {
  dialog.error({
    title: '删除学校', content: `确认删除「${row.schoolName}」？业务数据将归档、平台留痕，不影响其他学校；校园门户将暂停。`, positiveText: '确认删除', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.del(`/platform/tenants/${row.id}`)
        toast('success', '学校已删除并归档')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const columns = computed(() => [
  { title: '学校名称', key: 'schoolName', minWidth: 160, render: (r: any) => h('a', { href: 'javascript:void(0)', onClick: () => router.push('/platform/tenants/' + r.id) }, r.schoolName) },
  { title: '学校编码', key: 'tenantCode', width: 150, render: (r: any) => h('span', { class: 'num muted small' }, r.tenantCode) },
  { title: '套餐', key: 'planName', width: 100 },
  { title: '状态', key: 'status', width: 90, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '到期日', key: 'expireDate', width: 120, render: (r: any) => h('span', { class: 'num' }, r.expireDate || r.trialEndDate || '—') },
  { title: '联系人', key: 'contactName', width: 130, render: (r: any) => h('span', [r.contactName || '', r.contactPhone || ''].filter(Boolean).join(' ') || '—') },
  { title: '席位上限', key: 'seatLimit', width: 90, align: 'right' },
  {
    title: '操作', key: 'ops', width: 330, fixed: 'right',
    render: (r: any) => h(NSpace, { size: 2, wrap: true }, () => {
      const btns: any[] = []
      btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => router.push('/platform/tenants/' + r.id) }, () => '详情'))
      btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'info', disabled: r.status === '停用' || r.status === '到期', onClick: () => enterReadOnly(r) }, () => '只读查看'))
      btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'success', disabled: auth.readOnly, onClick: () => openRenew(r) }, () => '续期'))
      if (r.status === '停用') btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'warning', disabled: auth.readOnly, onClick: () => changeStatus(r, 'enable', '恢复学校') }, () => '恢复'))
      else btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'warning', disabled: auth.readOnly, onClick: () => changeStatus(r, 'disable', '停用学校') }, () => '停用'))
      btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly, onClick: () => removeTenant(r) }, () => '删除'))
      return btns
    })
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>学校管理</h1>
        <p>开通学校自动初始化默认角色、菜单、参数、字典、门户与存储目录；停用后学校无法登录（数据仍可导出）；只读查看进入学校后台不产生任何写操作</p>
      </div>
      <n-button size="small" type="primary" :disabled="auth.readOnly" @click="openCreate">开通学校</n-button>
    </div>
    <DataTable ref="tableRef" :loader="(p: any) => http.get('/platform/tenants', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="学校名称 / 编码 / 联系人" clearable size="small" style="width: 210px" />
        <n-select v-model:value="query.status" :options="STATUSES.map((s) => ({ label: s, value: s }))" placeholder="全部状态" clearable size="small" style="width: 130px" />
      </template>
    </DataTable>

    <n-modal v-model:show="show" preset="card" style="width: 700px; max-width: 96vw" title="开通学校" :mask-closable="false">
      <n-form label-placement="top">
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="学校名称" required><n-input v-model:value="form.schoolName" placeholder="学校全称，用于门户与后台展示" :maxlength="60" /></n-form-item>
          <n-form-item label="套餐" required><n-select v-model:value="form.planId" :options="plans.map((p: any) => ({ label: p.planName + '（' + p.billingCycle + '，¥' + p.price + '）', value: p.id }))" placeholder="请选择套餐" /></n-form-item>
          <n-form-item label="学校类型"><n-select v-model:value="form.schoolType" :options="['本科院校', '高职高专', '中职学校', '其他'].map((s) => ({ label: s, value: s }))" /></n-form-item>
          <n-form-item label="所在城市"><n-input v-model:value="form.city" placeholder="如：杭州" :maxlength="30" /></n-form-item>
          <n-form-item label="联系人" required><n-input v-model:value="form.contactName" placeholder="学校对接人姓名" :maxlength="30" /></n-form-item>
          <n-form-item label="联系人手机号" required><n-input v-model:value="form.contactPhone" placeholder="11 位手机号" :maxlength="11" /></n-form-item>
        </div>
        <n-form-item label="备注"><n-input v-model:value="form.remark" type="textarea" :rows="2" :maxlength="200" /></n-form-item>
        <div class="form-hint">开通后自动生成学校编码、默认学校管理员账号（初始口令不在页面回显，首次登录强制修改）以及示范门户栏目、单页、轮播与导航。</div>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="createTenant">确认开通</n-button>
        </n-space>
      </template>
    </n-modal>

    <n-modal v-model:show="renewShow" preset="card" style="width: 480px; max-width: 96vw" title="学校续期" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="续期类型"><n-select v-model:value="renewForm.mode" :options="[{ label: '正式（付费周期）', value: '正式' }, { label: '试用', value: '试用' }]" /></n-form-item>
        <n-form-item label="续期月数"><n-input-number v-model:value="renewForm.months" :min="1" :max="120" style="width: 100%" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="renewShow = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="doRenew">确认续期</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
