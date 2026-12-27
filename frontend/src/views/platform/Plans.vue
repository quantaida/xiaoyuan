<script setup lang="ts">
import { computed, h, reactive, ref } from 'vue'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtMoney, pageList } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const tableRef = ref<any>(null)
const show = ref(false)
const saving = ref(false)
const empty = () => ({ id: null as number | null, planName: '', price: 0, billingCycle: '年', modules: '', seatLimit: 500, miniappLimit: 1, storageLimitGb: 20, smsLimit: 1000, apiLimit: 100000, trialEnabled: 0, status: 1 })
const form = reactive<any>(empty())

async function loader() {
  return pageList(await http.get('/platform/plans'))
}

function openCreate() {
  Object.assign(form, empty())
  show.value = true
}
function openEdit(row: any) {
  Object.assign(form, empty(), row)
  form.trialEnabled = row.trialEnabled === 1 ? 1 : 0
  form.status = row.status ?? 1
  show.value = true
}

async function save() {
  if (!form.planName.trim()) return toast('warning', '请填写套餐名称')
  saving.value = true
  try {
    const payload = { ...form, price: Number(form.price) || 0 }
    if (form.id) await http.put(`/platform/plans/${form.id}`, payload)
    else await http.post('/platform/plans', payload)
    toast('success', '套餐已保存')
    show.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function remove(row: any) {
  dialog.error({
    title: '删除套餐', content: `确认删除套餐「${row.planName}」？已有学校使用的套餐会被服务端拦截。`, positiveText: '确认删除', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.del(`/platform/plans/${row.id}`)
        toast('success', '套餐已删除')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const columns = computed(() => [
  { title: '套餐名称', key: 'planName', width: 120 },
  { title: '价格（元）', key: 'price', width: 110, align: 'right', render: (r: any) => h('span', { class: 'num' }, '¥' + fmtMoney(r.price)) },
  { title: '计费周期', key: 'billingCycle', width: 90 },
  { title: '适用模块', key: 'modules', minWidth: 180, ellipsis: { tooltip: true } },
  { title: '席位', key: 'seatLimit', width: 80, align: 'right' },
  { title: '小程序', key: 'miniappLimit', width: 80, align: 'right' },
  { title: '存储(GB)', key: 'storageLimitGb', width: 90, align: 'right' },
  { title: '短信(条)', key: 'smsLimit', width: 90, align: 'right' },
  { title: '接口(次)', key: 'apiLimit', width: 100, align: 'right' },
  { title: '状态', key: 'status', width: 90, render: (r: any) => h(StatusTag, { text: r.status === 1 ? '启用' : '停用' }) },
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
        <h1>套餐与配额</h1>
        <p>套餐定义价格、计费周期与五类配额（席位 / 小程序数 / 存储 / 短信 / 接口调用）；学校开通与续期时按套餐写入上限</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="loader" :columns="columns" :page-size="20">
      <template #toolbar>
        <span class="muted small">五类配额各自超限都会被拦截并提示升级套餐</span>
        <n-button size="small" type="primary" class="write-only" :disabled="auth.readOnly" @click="openCreate">新建套餐</n-button>
      </template>
    </DataTable>

    <n-modal v-model:show="show" preset="card" style="width: 700px; max-width: 96vw" :title="form.id ? '编辑套餐' : '新建套餐'" :mask-closable="false">
      <n-form label-placement="top">
        <div style="display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px">
          <n-form-item label="套餐名称" required><n-input v-model:value="form.planName" :maxlength="30" /></n-form-item>
          <n-form-item label="价格（元）"><n-input-number v-model:value="form.price" :min="0" :precision="2" style="width: 100%" /></n-form-item>
          <n-form-item label="计费周期"><n-select v-model:value="form.billingCycle" :options="['月', '季', '年', '一次性'].map((s) => ({ label: s, value: s }))" /></n-form-item>
          <n-form-item label="席位上限"><n-input-number v-model:value="form.seatLimit" :min="1" style="width: 100%" /></n-form-item>
          <n-form-item label="小程序数上限"><n-input-number v-model:value="form.miniappLimit" :min="0" style="width: 100%" /></n-form-item>
          <n-form-item label="存储上限（GB）"><n-input-number v-model:value="form.storageLimitGb" :min="0" style="width: 100%" /></n-form-item>
          <n-form-item label="短信上限（条）"><n-input-number v-model:value="form.smsLimit" :min="0" style="width: 100%" /></n-form-item>
          <n-form-item label="接口调用上限"><n-input-number v-model:value="form.apiLimit" :min="0" style="width: 100%" /></n-form-item>
          <n-form-item label="允许试用"><n-switch v-model:value="form.trialEnabled" :checked-value="1" :unchecked-value="0" /></n-form-item>
        </div>
        <n-form-item label="适用模块"><n-input v-model:value="form.modules" :maxlength="200" placeholder="如：报修、场馆、活动、失物、闲置、跑腿、反馈、门户 CMS" /></n-form-item>
        <n-form-item label="状态"><n-select v-model:value="form.status" :options="[{ label: '启用', value: 1 }, { label: '停用', value: 0 }]" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="save">保存套餐</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
