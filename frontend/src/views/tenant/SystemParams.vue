<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { NButton, NSpace } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'

const auth = useAuthStore()
const tableRef = ref<any>(null)
const groups = ref<any[]>([])
const edits = reactive<Record<string, string>>({})
const savingKey = ref('')

async function loader() {
  const res: any = await http.get('/tenant/system/params')
  const list = Array.isArray(res) ? res : (res && res.list) || []
  groups.value = list
  list.forEach((g: any) => (g.items || []).forEach((it: any) => { if (edits[it.paramKey] === undefined) edits[it.paramKey] = '' }))
  return list
}
onMounted(() => { loader().catch(() => {}) })

async function saveGroup(g: any) {
  const items = (g.items || []).filter((it: any) => edits[it.paramKey] !== undefined && String(edits[it.paramKey]).trim() !== '').map((it: any) => ({ paramKey: it.paramKey, paramValue: String(edits[it.paramKey]).trim() }))
  if (!items.length) return toast('warning', '请至少修改一项参数（留空表示不修改）')
  savingKey.value = g.groupName || g.group
  try {
    await http.post('/tenant/system/params', { items })
    toast('success', '参数已保存并即时生效')
    items.forEach((it: any) => { edits[it.paramKey] = '' })
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    savingKey.value = ''
  }
}

const columns = computed(() => [
  { title: '参数名称', key: 'description', minWidth: 200, render: (r: any) => h('div', [h('div', { style: 'font-weight:500' }, r.description || r.paramKey), h('div', { class: 'muted small num' }, r.paramKey)]) },
  { title: '当前值', key: 'paramValue', width: 150, render: (r: any) => h('span', { class: 'num' }, r.masked || r.paramValue === '******' ? '******' : (r.paramValue ?? '—')) },
  {
    title: '新值（留空不修改）', key: 'edit', width: 230,
    render: (r: any) => h('input', {
      class: 'n-input', value: edits[r.paramKey] || '', placeholder: '输入新值后保存本组', disabled: auth.readOnly,
      style: 'width:100%;height:32px;padding:0 10px;border:1px solid #E2E8F0;border-radius:6px;font-size:13px',
      onInput: (e: any) => { edits[r.paramKey] = e.target.value }
    })
  },
  { title: '说明', key: 'valueType', width: 110, render: (r: any) => h('span', { class: 'muted small' }, r.valueType || '文本') }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>系统参数</h1>
        <p>四组参数：报修时限与验收、场馆与爽约、跑腿与反馈、活动与抽成；金额、时限、比例、开关全部取自参数，修改即时生效并留痕；敏感值掩码展示，留空不改</p>
      </div>
    </div>
    <div v-for="g in groups" :key="g.group" class="page-card" style="margin-bottom: 16px">
      <div class="flex-between mb16">
        <h2 class="section-title" style="margin: 0">{{ g.groupName || g.group }}</h2>
        <n-button size="small" type="primary" :loading="savingKey === (g.groupName || g.group)" :disabled="auth.readOnly" @click="saveGroup(g)">保存本组参数</n-button>
      </div>
      <DataTable :key="g.group" :loader="async () => (g.items || [])" :columns="columns" :page-size="100" :immediate="true" />
    </div>
    <div v-if="!groups.length" class="page-card empty-tip">暂无参数配置</div>
  </div>
</template>
