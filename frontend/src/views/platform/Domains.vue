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
const tenants = ref<any[]>([])
const activeTenant = ref<number>(0)

const addShow = ref(false)
const certShow = ref(false)
const saving = ref(false)
const savingCfg = ref(false)
const target = ref<any>(null)
const addForm = reactive<any>({ tenantId: null as number | null, domain: '', domainType: '二级域名' })
const certForm = reactive<any>({ certStatus: '已签发', certExpireDate: '' })
const cfg = reactive<any>({ logo: '', brandColor: '#1F6FEB', schoolName: '', contactPhone: '', contactEmail: '', address: '', icpNo: '', seoTitle: '', seoKeywords: '', seoDescription: '' })

onMounted(async () => {
  try {
    tenants.value = pageList(await http.get('/platform/tenants/options'))
  } catch (e) {
    tenants.value = []
  }
})

async function loader(p: any) {
  return pageList(await http.get('/platform/domains', { tenantId: activeTenant.value || undefined }))
}

function openAdd() {
  Object.assign(addForm, { tenantId: tenants.value.length ? tenants.value[0].id : null, domain: '', domainType: '二级域名' })
  addShow.value = true
}
async function addDomain() {
  if (!addForm.tenantId) return toast('warning', '请选择归属学校')
  if (!addForm.domain.trim()) return toast('warning', '请填写域名')
  saving.value = true
  try {
    await http.post('/platform/domains', { ...addForm, domain: addForm.domain.trim().toLowerCase() })
    toast('success', '域名已登记；需完成校验并启用后门户才会按该域名解析')
    addShow.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function verify(row: any) {
  dialog.warning({
    title: '域名校验', content: `确认域名「${row.domain}」已完成 DNS 解析校验（TXT 记录值：${row.verifyValue || '—'}）？校验通过并启用后门户才会解析到该校。`, positiveText: '校验通过', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.post(`/platform/domains/${row.id}/verify`, { verified: true })
        toast('success', '域名校验通过')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

function openCert(row: any) {
  target.value = row
  certForm.certStatus = row.certStatus || '已签发'
  certForm.certExpireDate = row.certExpireDate || ''
  certShow.value = true
}
async function saveCert() {
  if (!certForm.certExpireDate) return toast('warning', '请填写证书到期日（自定义域名逐域名登记）')
  saving.value = true
  try {
    await http.post(`/platform/domains/${target.value.id}/cert`, { certStatus: certForm.certStatus, certExpireDate: certForm.certExpireDate })
    toast('success', '证书信息已登记，请同步更新 deploy/domains-registry.csv')
    certShow.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function removeDomain(row: any) {
  dialog.error({
    title: '删除域名', content: `确认删除域名「${row.domain}」？删除后门户不再按该域名解析。`, positiveText: '确认删除', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.del(`/platform/domains/${row.id}`)
        toast('success', '域名已删除')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

const columns = computed(() => [
  { title: '域名', key: 'domain', minWidth: 190 },
  { title: '归属学校', key: 'schoolName', width: 130, render: (r: any) => h('span', r.schoolName || r.tenantName || ('学校#' + r.tenantId)) },
  { title: '类型', key: 'domainType', width: 100 },
  { title: '校验状态', key: 'verifyStatus', width: 110, render: (r: any) => h(StatusTag, { text: r.verifyStatus || '待校验' }) },
  { title: '证书状态', key: 'certStatus', width: 110, render: (r: any) => h(StatusTag, { text: r.certStatus || '未登记' }) },
  { title: '证书到期日', key: 'certExpireDate', width: 120, render: (r: any) => h('span', { class: 'num' }, r.certExpireDate || '—') },
  { title: '启用', key: 'enabled', width: 80, render: (r: any) => h(StatusTag, { text: r.enabled === 1 ? '启用' : '停用' }) },
  {
    title: '操作', key: 'ops', width: 200, fixed: 'right',
    render: (r: any) => h(NSpace, { size: 2 }, () => [
      h(NButton, { size: 'tiny', quaternary: true, type: 'primary', disabled: auth.readOnly || r.verifyStatus === '通过', onClick: () => verify(r) }, () => '校验'),
      h(NButton, { size: 'tiny', quaternary: true, disabled: auth.readOnly, onClick: () => openCert(r) }, () => '登记证书'),
      h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly, onClick: () => removeDomain(r) }, () => '删除')
    ])
  }
])

async function loadCfg() {
  try {
    const d: any = await http.get('/platform/portal-config', { tenantId: activeTenant.value || 0 })
    Object.assign(cfg, { logo: '', brandColor: '#1F6FEB', schoolName: '', contactPhone: '', contactEmail: '', address: '', icpNo: '', seoTitle: '', seoKeywords: '', seoDescription: '' }, d || {})
  } catch (e) {}
}

async function saveCfg() {
  savingCfg.value = true
  try {
    await http.put('/platform/portal-config', { ...cfg, tenantId: activeTenant.value || 0 })
    toast('success', '门户品牌配置已保存；对应门户缓存已刷新')
  } catch (e) {
  } finally {
    savingCfg.value = false
  }
}

function onTenantChange() {
  tableRef.value && tableRef.value.search()
  loadCfg()
}
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>域名与门户配置</h1>
        <p>平台/学校门户按 Host 取品牌与内容：二级域名由通配符证书覆盖，自定义域名逐域名签发并在下方登记到期日；未校验或停用的域名不解析，重复域名被拒绝且不暴露他校名称</p>
      </div>
    </div>

    <div class="page-card mb16">
      <div class="flex-between mb16">
        <n-space align="center">
          <span class="muted">按归属学校筛选：</span>
          <n-select v-model:value="activeTenant" :options="[{ label: '全部学校', value: 0 }, ...tenants.map((t: any) => ({ label: t.schoolName, value: t.id }))]" style="width: 200px" size="small" @update:value="onTenantChange" />
        </n-space>
        <n-button size="small" type="primary" class="write-only" :disabled="auth.readOnly" @click="openAdd">登记域名</n-button>
      </div>
      <DataTable ref="tableRef" :loader="loader" :columns="columns" :page-size="20">
        <template #toolbar>
          <span class="muted small">通配符证书 *.quantaida.cloud 覆盖 www / admin / 学校二级域名；自定义域名需在宝塔逐域名签证书并登记到期日</span>
        </template>
      </DataTable>
    </div>

    <div class="page-card">
      <div class="flex-between mb16">
        <h2 class="section-title" style="margin: 0">门户品牌配置（{{ activeTenant ? (tenants.find((t: any) => t.id === activeTenant) || {}).schoolName : '平台门户' }}）</h2>
        <n-space>
          <n-button size="small" @click="loadCfg">读取当前配置</n-button>
          <n-button size="small" type="primary" :loading="savingCfg" :disabled="auth.readOnly" @click="saveCfg">保存门户品牌</n-button>
        </n-space>
      </div>
      <n-form label-placement="top" :disabled="auth.readOnly">
        <div style="display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px">
          <n-form-item label="门户名称"><n-input v-model:value="cfg.schoolName" :maxlength="40" /></n-form-item>
          <n-form-item label="品牌主色">
            <div class="flex gap8" style="width: 100%">
              <input v-model="cfg.brandColor" type="color" style="width: 42px; height: 34px; padding: 0; border: 1px solid var(--n-3); border-radius: 6px; background: #fff">
              <n-input v-model:value="cfg.brandColor" placeholder="#1F6FEB" :maxlength="9" />
            </div>
          </n-form-item>
          <n-form-item label="Logo 地址"><n-input v-model:value="cfg.logo" placeholder="/img/logo.svg 或 https://…" /></n-form-item>
          <n-form-item label="服务电话"><n-input v-model:value="cfg.contactPhone" :maxlength="30" /></n-form-item>
          <n-form-item label="联系邮箱"><n-input v-model:value="cfg.contactEmail" :maxlength="60" /></n-form-item>
          <n-form-item label="办公地址"><n-input v-model:value="cfg.address" :maxlength="80" /></n-form-item>
          <n-form-item label="ICP 备案号"><n-input v-model:value="cfg.icpNo" placeholder="展示在门户底部" :maxlength="40" /></n-form-item>
          <n-form-item label="SEO 标题"><n-input v-model:value="cfg.seoTitle" :maxlength="80" /></n-form-item>
          <n-form-item label="SEO 关键词"><n-input v-model:value="cfg.seoKeywords" :maxlength="200" /></n-form-item>
        </div>
        <n-form-item label="SEO 描述"><n-input v-model:value="cfg.seoDescription" type="textarea" :rows="2" :maxlength="300" /></n-form-item>
      </n-form>
    </div>

    <n-modal v-model:show="addShow" preset="card" style="width: 520px; max-width: 96vw" title="登记学校域名" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="归属学校" required><n-select v-model:value="addForm.tenantId" :options="tenants.map((t: any) => ({ label: t.schoolName, value: t.id }))" /></n-form-item>
        <n-form-item label="域名" required><n-input v-model:value="addForm.domain" placeholder="如 portal.example.edu.cn（不含协议与路径）" :maxlength="100" /></n-form-item>
        <n-form-item label="域名类型"><n-select v-model:value="addForm.domainType" :options="['二级域名', '自定义域名'].map((s) => ({ label: s, value: s }))" /></n-form-item>
        <div class="form-hint">同一域名只能归属一所学校，重复登记会被拒绝且不会提示已归属的学校名称。</div>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="addShow = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="addDomain">确认登记</n-button>
        </n-space>
      </template>
    </n-modal>

    <n-modal v-model:show="certShow" preset="card" style="width: 480px; max-width: 96vw" title="登记证书信息" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="证书状态"><n-select v-model:value="certForm.certStatus" :options="['已签发', '待续期', '已过期', '未登记'].map((s) => ({ label: s, value: s }))" /></n-form-item>
        <n-form-item label="证书到期日" required><n-input v-model:value="certForm.certExpireDate" placeholder="yyyy-MM-dd，如 2027-12-27" /></n-form-item>
        <div class="form-hint">自定义域名逐域名签发证书，请确保证书路径与 nginx 配置一致，并在 deploy/domains-registry.csv 同步登记到期日与负责人。</div>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="certShow = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="saveCert">保存证书信息</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
