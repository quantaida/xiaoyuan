<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const groups = ref<any[]>([])
const edits = reactive<Record<string, string>>({})
const savingKey = ref('')

async function load() {
  try {
    const res: any = await http.get('/platform/params')
    groups.value = Array.isArray(res) ? res : (res && res.list) || []
    groups.value.forEach((g: any) => (g.items || []).forEach((it: any) => { if (edits[it.paramKey] === undefined) edits[it.paramKey] = '' }))
  } catch (e) {
    groups.value = []
  }
}
onMounted(load)

async function saveGroup(g: any) {
  const items = (g.items || []).filter((it: any) => edits[it.paramKey] !== undefined && String(edits[it.paramKey]).trim() !== '' && !it.masked).map((it: any) => ({ paramKey: it.paramKey, paramValue: String(edits[it.paramKey]).trim() }))
  if (!items.length) return toast('warning', '请至少修改一项参数（留空表示不修改）')
  savingKey.value = g.groupName
  try {
    await http.put('/platform/params', { items })
    toast('success', '平台参数已保存并即时生效，改动已写入平台审计')
    items.forEach((it: any) => { edits[it.paramKey] = '' })
    load()
  } catch (e) {
  } finally {
    savingKey.value = ''
  }
}
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>平台参数</h1>
        <p>固定 8 组全局参数：平台基础信息、门户与域名、安全策略、存储与文件、短信与通知、学校与套餐、备份与任务、微信与支付；修改即时生效并写平台审计；敏感值掩码展示且不在此处修改，留空不改</p>
      </div>
    </div>
    <div v-if="!groups.length" class="page-card empty-tip">暂无平台参数</div>
    <div v-for="g in groups" :key="g.group + '-' + g.groupName" class="page-card" style="margin-bottom: 16px">
      <div class="flex-between mb16">
        <h2 class="section-title" style="margin: 0">第 {{ g.group }} 组 · {{ g.groupName }}</h2>
        <n-button size="small" type="primary" :loading="savingKey === g.groupName" :disabled="auth.readOnly" @click="saveGroup(g)">保存本组参数</n-button>
      </div>
      <n-table :single-line="false" size="small">
        <thead><tr><th style="width: 30%">参数名称</th><th style="width: 20%">当前值</th><th>新值（留空不修改）</th></tr></thead>
        <tbody>
          <tr v-for="it in g.items" :key="it.paramKey">
            <td>
              <div style="font-weight: 500">{{ it.description || it.paramKey }}</div>
              <div class="muted small num">{{ it.paramKey }}</div>
            </td>
            <td class="num">
              <span v-if="it.masked" class="muted">******（敏感值，仅掩码展示）</span>
              <span v-else>{{ it.paramValue ?? '—' }}</span>
            </td>
            <td>
              <n-input v-model:value="edits[it.paramKey]" size="small" :disabled="auth.readOnly || it.masked" :placeholder="it.masked ? '敏感参数请通过部署环境变量维护' : '输入新值后保存本组'" />
            </td>
          </tr>
        </tbody>
      </n-table>
    </div>
  </div>
</template>
