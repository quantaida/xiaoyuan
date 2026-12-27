<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import ImageUpload from '@/components/ImageUpload.vue'
import { fmtTime, pageList, toBackendTime, toTs } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const tableRef = ref<any>(null)
const show = ref(false)
const saving = ref(false)
const POSITIONS = ['首页首屏', '首页中部', '侧栏']
const LINK_TYPES = ['无跳转', '站内页面', '栏目', '内容', '外链', '小程序页']

const empty = () => ({ id: null as number | null, position: '首页首屏', title: '', imageUrl: '', linkType: '无跳转', linkValue: '', sortNo: 0, enabled: true, startTime: null as number | null, endTime: null as number | null })
const form = reactive<any>(empty())

async function loader() {
  return pageList(await http.get('/tenant/cms/banners'))
}
onMounted(() => { loader().catch(() => {}) })

function openCreate() {
  Object.assign(form, empty())
  show.value = true
}
function openEdit(row: any) {
  Object.assign(form, empty(), row)
  form.enabled = row.enabled === 1
  form.startTime = toTs(row.startTime)
  form.endTime = toTs(row.endTime)
  show.value = true
}

async function save() {
  if (!form.imageUrl) return toast('warning', '请上传轮播图片')
  if (form.startTime && form.endTime && form.endTime <= form.startTime) return toast('warning', '有效期结束时间必须晚于开始时间')
  saving.value = true
  try {
    await http.post('/tenant/cms/banners', { ...form, startTime: toBackendTime(form.startTime), endTime: toBackendTime(form.endTime) })
    toast('success', '轮播已保存，门户缓存已刷新')
    show.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function remove(row: any) {
  dialog.error({
    title: '删除轮播', content: '删除后首页不再展示该轮播图，确认删除？', positiveText: '确认删除', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.del(`/tenant/cms/banners/${row.id}`)
        toast('success', '轮播已删除')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const linkTypeText: Record<string, string> = { '无跳转': '无跳转', '站内页面': '站内页面', '栏目': '栏目', '内容': '内容', '外链': '外链', '小程序页': '小程序页' }

const columns = computed(() => [
  { title: '位置', key: 'position', width: 100 },
  { title: '图片', key: 'imageUrl', width: 110, render: (r: any) => h('img', { src: r.imageUrl, alt: r.title || '轮播图', style: 'width:84px;height:44px;object-fit:cover;border-radius:4px;border:1px solid #E2E8F0' }) },
  { title: '标题', key: 'title', minWidth: 160, ellipsis: { tooltip: true } },
  { title: '跳转', key: 'linkType', width: 200, ellipsis: { tooltip: true }, render: (r: any) => h('span', (linkTypeText[r.linkType] || r.linkType || '无跳转') + (r.linkValue ? '：' + r.linkValue : '')) },
  { title: '排序', key: 'sortNo', width: 70, align: 'right' },
  { title: '有效期', key: 'startTime', width: 210, render: (r: any) => h('span', { class: 'num small' }, (r.startTime ? fmtTime(r.startTime) : '立即') + ' 至 ' + (r.endTime ? fmtTime(r.endTime) : '长期')) },
  { title: '状态', key: 'enabled', width: 90, render: (r: any) => h(StatusTag, { text: r.enabled === 1 ? '启用' : '停用' }) },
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
        <h1>首页轮播与推荐位</h1>
        <p>按位置与排序值展示；超过有效期的轮播自动不显示；保存或删除后门户缓存立即刷新</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="loader" :columns="columns" :page-size="50">
      <template #toolbar>
        <span class="muted small">首页首屏建议尺寸 1410×600（约 2.35:1）</span>
        <n-button size="small" type="primary" class="write-only" :disabled="auth.readOnly" @click="openCreate">新建轮播</n-button>
      </template>
    </DataTable>

    <n-modal v-model:show="show" preset="card" style="width: 640px; max-width: 96vw" :title="form.id ? '编辑轮播' : '新建轮播'" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="轮播图片" required><ImageUpload v-model:value="form.imageUrl" module="cms" :disabled="auth.readOnly" /></n-form-item>
        <n-form-item label="标题"><n-input v-model:value="form.title" placeholder="展示在首屏 Banner 上的主标题" :maxlength="60" /></n-form-item>
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="展示位置"><n-select v-model:value="form.position" :options="POSITIONS.map((p) => ({ label: p, value: p }))" /></n-form-item>
          <n-form-item label="排序值"><n-input-number v-model:value="form.sortNo" :min="0" :max="9999" style="width: 100%" /></n-form-item>
          <n-form-item label="链接类型"><n-select v-model:value="form.linkType" :options="LINK_TYPES.map((t) => ({ label: t, value: t }))" /></n-form-item>
          <n-form-item label="链接值"><n-input v-model:value="form.linkValue" :disabled="form.linkType === '无跳转'" placeholder="如 /services 或 https://…" /></n-form-item>
          <n-form-item label="生效时间"><n-date-picker v-model:value="form.startTime" type="datetime" clearable style="width: 100%" placeholder="留空为立即生效" /></n-form-item>
          <n-form-item label="失效时间"><n-date-picker v-model:value="form.endTime" type="datetime" clearable style="width: 100%" placeholder="留空为长期有效" /></n-form-item>
        </div>
        <n-form-item label="是否启用"><n-switch v-model:value="form.enabled" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="save">保存轮播</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
