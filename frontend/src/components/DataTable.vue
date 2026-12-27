<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'

const props = defineProps({
  loader: { type: Function, required: true },
  columns: { type: Array as () => any[], required: true },
  params: { type: Object as () => Record<string, any>, default: () => ({}) },
  pageSize: { type: Number, default: 10 },
  rowKey: { type: String, default: 'id' },
  immediate: { type: Boolean, default: true }
})

const data = ref<any[]>([])
const total = ref(0)
const loading = ref(false)
const query = reactive<Record<string, any>>({ page: 1, size: props.pageSize, ...(props.params || {}) })

async function load() {
  loading.value = true
  try {
    const res: any = await props.loader({ ...query })
    const list = Array.isArray(res) ? res : (res && (res.list || res.records || res.rows)) || []
    data.value = list
    total.value = Array.isArray(res) ? res.length : Number(res && res.total != null ? res.total : list.length)
  } catch (e) {
    data.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 1
  load()
}

function reset() {
  Object.keys(query).forEach((k) => {
    if (k === 'page' || k === 'size') return
    query[k] = props.params && props.params[k] !== undefined ? props.params[k] : null
  })
  search()
}

function onPage(p: number) {
  query.page = p
  load()
}

onMounted(() => {
  if (props.immediate) load()
})

defineExpose({ load, search, query, data, total })
</script>

<template>
  <div class="table-card">
    <n-form v-if="$slots.filters" inline :show-feedback="false" class="table-filters" @submit.prevent="search">
      <slot name="filters" :query="query" />
      <n-button attr-type="submit" type="primary" size="small">查询</n-button>
      <n-button size="small" @click="reset">重置</n-button>
    </n-form>
    <div v-if="$slots.toolbar" class="table-toolbar">
      <slot name="toolbar" :reload="load" />
    </div>
    <n-data-table
      remote
      :columns="columns"
      :data="data"
      :loading="loading"
      :row-key="(row: any) => row[rowKey] ?? row.id"
      :bordered="false"
      :single-line="false"
      size="small"
      :scroll-x="960"
    >
      <template #empty>
        <div class="empty-tip">暂无数据，调整筛选条件或稍后再试</div>
      </template>
    </n-data-table>
    <div class="table-pager">
      <span class="total-text">共 {{ total }} 条</span>
      <n-pagination
        v-if="total > query.size"
        :page="query.page"
        :page-size="query.size"
        :item-count="total"
        @update:page="onPage"
      />
    </div>
  </div>
</template>
