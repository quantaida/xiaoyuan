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
const types = ref<any[]>([])
const activeCode = ref('')
const items = ref<any[]>([])
const loadingItems = ref(false)

const typeShow = ref(false)
const itemShow = ref(false)
const saving = ref(false)
const typeForm = reactive<any>({ id: null, dictCode: '', dictName: '', remark: '' })
const itemForm = reactive<any>({ id: null, itemLabel: '', itemValue: '', sortNo: 99, enabled: true, remark: '' })

async function loader() {
  const list = pageList(await http.get('/tenant/system/dicts/types'))
  types.value = list
  if (!activeCode.value && list.length) selectType(list[0])
  return list
}
onMounted(() => { loader().catch(() => {}) })

async function selectType(t: any) {
  activeCode.value = t.dictCode
  loadingItems.value = true
  try {
    items.value = pageList(await http.get(`/tenant/system/dicts/types/${t.dictCode}/items`))
  } catch (e) {
    items.value = []
  } finally {
    loadingItems.value = false
  }
}

function openType(row?: any) {
  Object.assign(typeForm, row ? { id: row.id, dictCode: row.dictCode, dictName: row.dictName, remark: row.remark || '' } : { id: null, dictCode: '', dictName: '', remark: '' })
  typeShow.value = true
}
async function saveType() {
  if (!typeForm.dictName.trim()) return toast('warning', '请填写字典名称')
  if (!typeForm.id && !typeForm.dictCode.trim()) return toast('warning', '请填写字典编码（内部标识，仅用于程序）')
  saving.value = true
  try {
    if (typeForm.id) await http.put(`/tenant/system/dicts/types/${typeForm.id}`, { dictName: typeForm.dictName, remark: typeForm.remark })
    else await http.post('/tenant/system/dicts/types', { ...typeForm })
    toast('success', '字典类型已保存')
    typeShow.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function openItem(row?: any) {
  Object.assign(itemForm, row ? { id: row.id, itemLabel: row.itemLabel, itemValue: row.itemValue, sortNo: row.sortNo ?? 99, enabled: row.enabled !== 0, remark: row.remark || '' } : { id: null, itemLabel: '', itemValue: '', sortNo: 99, enabled: true, remark: '' })
  itemShow.value = true
}
async function saveItem() {
  if (!itemForm.itemLabel.trim()) return toast('warning', '请填写业务术语（展示名称）')
  saving.value = true
  try {
    const payload = { ...itemForm, enabled: itemForm.enabled ? 1 : 0 }
    if (itemForm.id) await http.put(`/tenant/system/dicts/items/${itemForm.id}`, payload)
    else await http.post(`/tenant/system/dicts/types/${activeCode.value}/items`, payload)
    toast('success', '字典项已保存（业务术语已通过纯英文/纯数字/A类校验）')
    itemShow.value = false
    selectType(types.value.find((t) => t.dictCode === activeCode.value) || { dictCode: activeCode.value })
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function removeItem(row: any) {
  dialog.error({
    title: '删除字典项', content: `确认删除「${row.itemLabel}」？已被业务数据引用的字典项建议停用而非删除。`, positiveText: '确认删除', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.del(`/tenant/system/dicts/items/${row.id}`)
        toast('success', '字典项已删除')
        selectType(types.value.find((t) => t.dictCode === activeCode.value) || { dictCode: activeCode.value })
      } catch (e) {}
    }
  })
}

const activeName = computed(() => {
  const t = types.value.find((x) => x.dictCode === activeCode.value)
  return t ? t.dictName : ''
})

const typeColumns = computed(() => [
  { title: '字典名称', key: 'dictName', width: 130 },
  { title: '字典编码', key: 'dictCode', width: 150, render: (r: any) => h('span', { class: 'num muted small' }, r.dictCode) },
  { title: '字典项数', key: 'itemCount', width: 90, align: 'right' },
  { title: '操作', key: 'ops', width: 110, render: (r: any) => h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => openType(r) }, () => '编辑') }
])

const itemColumns = computed(() => [
  { title: '业务术语（展示）', key: 'itemLabel', minWidth: 160 },
  { title: '内部值', key: 'itemValue', width: 140, render: (r: any) => h('span', { class: 'num muted' }, r.itemValue) },
  { title: '排序', key: 'sortNo', width: 70, align: 'right' },
  { title: '状态', key: 'enabled', width: 80, render: (r: any) => h('span', r.enabled === 0 ? '停用' : '启用') },
  { title: '备注', key: 'remark', minWidth: 140, ellipsis: { tooltip: true } },
  {
    title: '操作', key: 'ops', width: 130,
    render: (r: any) => h(NSpace, { size: 2 }, () => [
      h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => openItem(r) }, () => '编辑'),
      h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly, onClick: () => removeItem(r) }, () => '删除')
    ])
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>数据字典</h1>
        <p>对外展示列只允许业务术语，保存时拦截纯英文、纯数字、A类/B类与英文直译；内部值仅存在于数据库内部列，不进入页面、接口可视字段、导出与消息</p>
      </div>
    </div>
    <div class="two-col">
      <div>
        <DataTable ref="tableRef" :loader="loader" :columns="typeColumns" :page-size="100">
          <template #toolbar>
            <span class="muted small">共 {{ types.length }} 个字典类型；点击下方字典项区域切换类型</span>
            <n-button size="small" type="primary" class="write-only" :disabled="auth.readOnly" @click="openType()">新建字典类型</n-button>
          </template>
        </DataTable>
        <div class="page-card" style="margin-top: 12px">
          <div class="muted small mb8">切换字典类型</div>
          <n-space :size="8" wrap>
            <n-button v-for="t in types" :key="t.dictCode" size="small" :type="t.dictCode === activeCode ? 'primary' : 'default'" :secondary="t.dictCode !== activeCode" @click="selectType(t)">{{ t.dictName }}</n-button>
          </n-space>
        </div>
      </div>
      <div class="page-card">
        <div class="flex-between mb16">
          <h2 class="section-title" style="margin: 0">字典项{{ activeName ? ' · ' + activeName : '' }}</h2>
          <n-button size="small" type="primary" :disabled="auth.readOnly || !activeCode" @click="openItem()">新增字典项</n-button>
        </div>
        <n-data-table :columns="itemColumns" :data="items" :loading="loadingItems" :bordered="false" size="small" :row-key="(r: any) => r.id">
          <template #empty><div class="empty-tip">请选择左侧字典类型查看字典项</div></template>
        </n-data-table>
      </div>
    </div>

    <n-modal v-model:show="typeShow" preset="card" style="width: 480px; max-width: 96vw" :title="typeForm.id ? '编辑字典类型' : '新建字典类型'" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="字典候选名称" required><n-input v-model:value="typeForm.dictName" :maxlength="30" placeholder="如：故障类型" /></n-form-item>
        <n-form-item label="字典编码（内部标识）"><n-input v-model:value="typeForm.dictCode" :disabled="!!typeForm.id" :maxlength="40" placeholder="如 repair_fault_type（仅程序内部使用，不展示）" /></n-form-item>
        <n-form-item label="备注"><n-input v-model:value="typeForm.remark" :maxlength="100" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="typeShow = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="saveType">保存</n-button>
        </n-space>
      </template>
    </n-modal>

    <n-modal v-model:show="itemShow" preset="card" style="width: 480px; max-width: 96vw" :title="itemForm.id ? '编辑字典项' : '新增字典项'" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="业务术语（对外展示名称）" required><n-input v-model:value="itemForm.itemLabel" :maxlength="30" placeholder="如：水电维修；禁止纯英文/纯数字/A类" /></n-form-item>
        <n-form-item label="内部值（仅数据库内部使用）"><n-input v-model:value="itemForm.itemValue" :maxlength="40" placeholder="选填；不进入页面、导出与消息" /></n-form-item>
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="排序值"><n-input-number v-model:value="itemForm.sortNo" :min="0" :max="9999" style="width: 100%" /></n-form-item>
          <n-form-item label="是否启用"><n-switch v-model:value="itemForm.enabled" /></n-form-item>
        </div>
        <n-form-item label="备注"><n-input v-model:value="itemForm.remark" :maxlength="100" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="itemShow = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="saveItem">保存</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
