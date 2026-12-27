<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { NButton, NSpace } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import { fmtTime, pageList } from '@/utils/format'

const auth = useAuthStore()
const tableRef = ref<any>(null)
const list = ref<any[]>([])
const show = ref(false)
const saving = ref(false)
const form = reactive<any>({ provider: '', providerName: '', endpoint: '', bucket: '', region: '', domain: '', accessKey: '', secretKey: '', enabled: true })

async function loader() {
  const res: any = await http.get('/tenant/system/storage-configs')
  const rows = pageList(res)
  list.value = rows
  return rows
}
onMounted(() => { loader().catch(() => {}) })

function openEdit(row: any) {
  Object.assign(form, { provider: row.provider, providerName: row.providerName || row.provider, endpoint: row.endpoint || '', bucket: row.bucket || '', region: row.region || '', domain: row.domain || '', accessKey: '', secretKey: '', enabled: row.enabled === 1 })
  show.value = true
}

function payload() {
  return { provider: form.provider, endpoint: form.endpoint, bucket: form.bucket, region: form.region, domain: form.domain, accessKey: form.accessKey, secretKey: form.secretKey, enabled: form.enabled }
}

async function testConn() {
  saving.value = true
  try {
    const res: any = await http.post('/tenant/system/storage-configs/test', payload())
    toast('success', (res && res.message) || '连接测试通过，可保存启用')
  } catch (e) {
    // 连接失败不允许保存：拦截器已提示失败原因
  } finally {
    saving.value = false
  }
}

async function save() {
  saving.value = true
  try {
    await http.post('/tenant/system/storage-configs/save', payload())
    toast('success', '存储配置已保存；密钥留空表示不修改，页面仅掩码展示')
    show.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

const columns = computed(() => [
  { title: '存储驱动', key: 'providerName', width: 130, render: (r: any) => h('span', r.providerName || r.provider) },
  { title: '接入地址', key: 'endpoint', minWidth: 170, ellipsis: { tooltip: true }, render: (r: any) => h('span', r.endpoint || '—') },
  { title: '存储桶 / 目录', key: 'bucket', width: 130, render: (r: any) => h('span', r.bucket || '—') },
  { title: '地域', key: 'region', width: 100, render: (r: any) => h('span', r.region || '—') },
  { title: '访问密钥', key: 'accessKey', width: 150, render: (r: any) => h('span', { class: 'num small' }, r.accessKey || '未配置') },
  { title: '状态', key: 'enabled', width: 90, render: (r: any) => h(StatusTag, { text: r.enabled === 1 ? '启用' : '停用' }) },
  { title: '更新时间', key: 'updatedAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.updatedAt)) },
  {
    title: '操作', key: 'ops', width: 110, fixed: 'right',
    render: (r: any) => h(NSpace, { size: 2 }, () => [
      h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => openEdit(r) }, () => auth.readOnly ? '查看' : '配置')
    ])
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>对象存储</h1>
        <p>5 种存储驱动可切换（本地存储、MinIO、S3、阿里云 OSS、腾讯云 COS）；连接测试失败不允许保存；密钥掩码展示，留空不改动；对象按租户路径 tenants/{租户ID}/ 隔离</p>
      </div>
    </div>
    <DataTable ref="tableRef" :loader="loader" :columns="columns" :page-size="20">
      <template #toolbar><span class="muted small">一次仅启用一种驱动；上传文件由 /api/tenant/files/upload 统一入口处理</span></template>
    </DataTable>

    <n-modal v-model:show="show" preset="card" style="width: 620px; max-width: 96vw" :title="'存储配置 · ' + form.providerName" :mask-closable="false">
      <n-form label-placement="top" :disabled="auth.readOnly">
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="接入地址（Endpoint）"><n-input v-model:value="form.endpoint" placeholder="如 http://127.0.0.1:9000 或 https://oss-cn-hangzhou.aliyuncs.com" /></n-form-item>
          <n-form-item label="存储桶 / 根目录"><n-input v-model:value="form.bucket" placeholder="如 campus 或 /opt/campus/storage" /></n-form-item>
          <n-form-item label="地域（Region）"><n-input v-model:value="form.region" placeholder="选填，如 cn-hangzhou" /></n-form-item>
          <n-form-item label="访问域名（CDN / 自定义）"><n-input v-model:value="form.domain" placeholder="选填，如 https://static.example.edu.cn" /></n-form-item>
          <n-form-item label="AccessKey"><n-input v-model:value="form.accessKey" placeholder="留空表示不修改" autocomplete="off" /></n-form-item>
          <n-form-item label="SecretKey"><n-input v-model:value="form.secretKey" type="password" show-password-on="click" placeholder="留空表示不修改" autocomplete="new-password" /></n-form-item>
        </div>
        <n-form-item label="启用该驱动"><n-switch v-model:value="form.enabled" /></n-form-item>
        <div class="form-hint">建议先点击「测试连接」，测试通过后再保存并启用；切换驱动后历史文件仍保留在原存储中，请先迁移数据。</div>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button :loading="saving" :disabled="auth.readOnly" @click="testConn">测试连接</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="save">保存配置</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
