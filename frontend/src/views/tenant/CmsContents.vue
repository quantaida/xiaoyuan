<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { NButton, NSpace, NTag, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import RichEditor from '@/components/RichEditor.vue'
import ImageUpload from '@/components/ImageUpload.vue'
import { fmtTime, toBackendTime, toTs } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const tableRef = ref<any>(null)
const categories = ref<any[]>([])
const catOptions = computed(() => categories.value.filter((c) => !c.isExternal).map((c) => ({ label: c.categoryName, value: c.id })))
const STATUSES = ['草稿', '待审核', '定时发布', '已发布', '已下线', '已驳回']

const editorShow = ref(false)
const saving = ref(false)
const versionsShow = ref(false)
const versions = ref<any[]>([])
const versionTarget = ref<any>(null)
const previewShow = ref(false)
const previewData = ref<any>({})

const emptyForm = () => ({
  id: null as number | null, categoryId: null as number | null, title: '', summary: '', coverImage: '', content: '',
  author: '', source: '', topFlag: false, sortNo: 0, seoTitle: '', seoKeywords: '', seoDescription: '', status: '',
  schedule: false, scheduledAt: null as number | null, scheduleText: ''
})
const form = reactive<any>(emptyForm())

async function loadCats() {
  try {
    categories.value = (await http.get('/tenant/cms/categories')) || []
  } catch (e) {
    categories.value = []
  }
}
onMounted(loadCats)

function openCreate() {
  Object.assign(form, emptyForm())
  editorShow.value = true
}

async function openEdit(row: any) {
  try {
    const d: any = await http.get(`/tenant/cms/contents/${row.id}`)
    Object.assign(form, emptyForm())
    Object.keys(form).forEach((k) => {
      if (d[k] !== undefined && d[k] !== null) form[k] = d[k]
    })
    form.topFlag = d.topFlag === 1
    form.schedule = false
    form.scheduledAt = toTs(d.scheduledAt)
    form.scheduleText = d.scheduledAt ? fmtTime(d.scheduledAt) : ''
    editorShow.value = true
  } catch (e) {
    // 拦截器已提示
  }
}

async function doSave(submitAfter = false) {
  if (!form.title.trim()) return toast('warning', '请填写内容标题')
  if (!form.categoryId) return toast('warning', '请选择所属栏目')
  saving.value = true
  try {
    const payload: any = {
      id: form.id, categoryId: form.categoryId, title: form.title.trim(), summary: form.summary, coverImage: form.coverImage,
      content: form.content, author: form.author, source: form.source, topFlag: form.topFlag, sortNo: Number(form.sortNo) || 0,
      seoTitle: form.seoTitle, seoKeywords: form.seoKeywords, seoDescription: form.seoDescription,
      schedule: form.schedule, scheduledAt: form.schedule ? toBackendTime(form.scheduledAt) : null
    }
    const res: any = await http.post('/tenant/cms/contents', payload)
    toast('success', '内容已保存')
    if (submitAfter && res.id) {
      await http.post(`/tenant/cms/contents/${res.id}/submit`, {})
      toast('success', '已提交审核')
    }
    editorShow.value = false
    tableRef.value && tableRef.value.load()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function action(row: any, type: string) {
  try {
    if (type === 'submit') {
      await http.post(`/tenant/cms/contents/${row.id}/submit`, {})
      toast('success', '已提交审核')
    } else if (type === 'publish') {
      await http.post(`/tenant/cms/contents/${row.id}/publish`, {})
      toast('success', '已发布，门户缓存已刷新')
    } else if (type === 'offline') {
      await http.post(`/tenant/cms/contents/${row.id}/offline`, { reason: '后台手动下线' })
      toast('success', '已下线，门户不再展示')
    } else if (type === 'copy') {
      await http.post(`/tenant/cms/contents/${row.id}/copy`, {})
      toast('success', '已复制为草稿')
    }
    tableRef.value && tableRef.value.load()
  } catch (e) {}
}

async function review(row: any, pass: boolean) {
  const run = async (reason: string) => {
    try {
      await http.post(`/tenant/cms/contents/${row.id}/review`, { pass, reason })
      toast('success', pass ? '审核通过，内容已发布并刷新门户缓存' : '已驳回并通知作者')
      tableRef.value && tableRef.value.load()
    } catch (e) {}
  }
  if (pass) return run('')
  dialog.warning({
    title: '驳回内容', content: '驳回必须填写原因，作者修改后可重新提交审核。确认驳回？', positiveText: '确认驳回', negativeText: '取消',
    onPositiveClick: () => run('内容不符合发布规范，请修改后重新提交')
  })
}

function confirmAction(row: any, type: string, title: string, content: string) {
  dialog.warning({
    title, content, positiveText: '确认', negativeText: '取消',
    onPositiveClick: () => action(row, type)
  })
}

function removeRow(row: any) {
  dialog.error({
    title: '删除内容', content: `确认删除《${row.title}》？删除后不可恢复，历史版本仍保留。`, positiveText: '确认删除', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.del(`/tenant/cms/contents/${row.id}`)
        toast('success', '内容已删除')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

async function openVersions(row: any) {
  versionTarget.value = row
  try {
    versions.value = (await http.get(`/tenant/cms/contents/${row.id}/versions`)) || []
    versionsShow.value = true
  } catch (e) {}
}

async function rollback(v: any) {
  dialog.warning({
    title: '版本回滚', content: `确认回滚到 V${v.versionNo}？当前内容将保存为新版本。`, positiveText: '确认回滚', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.post(`/tenant/cms/contents/${versionTarget.value.id}/versions/${v.id}/rollback`, {})
        toast('success', '已回滚')
        versionsShow.value = false
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

async function openPreview(row: any) {
  try {
    previewData.value = (await http.get(`/tenant/cms/contents/${row.id}/preview`)) || {}
    previewShow.value = true
  } catch (e) {}
}

const columns = computed(() => [
  {
    title: '标题', key: 'title', minWidth: 240, ellipsis: { tooltip: true },
    render: (row: any) => h('span', [row.topFlag === 1 ? h(NTag, { size: 'tiny', type: 'warning', bordered: false, style: 'margin-right:6px' }, () => '置顶') : null, row.title])
  },
  { title: '栏目', key: 'categoryName', width: 120, ellipsis: { tooltip: true } },
  { title: '状态', key: 'status', width: 100, render: (row: any) => h(StatusTag, { text: row.status }) },
  { title: '定时/发布时间', key: 'publishedAt', width: 160, render: (row: any) => h('span', { class: 'num' }, row.status === '定时发布' ? fmtTime(row.scheduledAt) : fmtTime(row.publishedAt)) },
  { title: '阅读', key: 'viewCount', width: 70, align: 'right' },
  { title: '更新时间', key: 'updatedAt', width: 160, render: (row: any) => h('span', { class: 'num' }, fmtTime(row.updatedAt)) },
  {
    title: '操作', key: 'ops', width: 300, fixed: 'right',
    render: (row: any) => {
      const btns: any[] = []
      const dis = auth.readOnly
      btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => openEdit(row) }, () => '编辑'))
      if (['草稿', '已驳回', '已下线', '定时发布'].includes(row.status)) btns.push(h(NButton, { size: 'tiny', quaternary: true, disabled: dis, onClick: () => action(row, 'submit') }, () => '提交审核'))
      if (row.status === '待审核') {
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'success', disabled: dis, onClick: () => review(row, true) }, () => '审核通过'))
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: dis, onClick: () => review(row, false) }, () => '驳回'))
      }
      if (['草稿', '已驳回', '已下线', '定时发布'].includes(row.status)) btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'success', disabled: dis, onClick: () => confirmAction(row, 'publish', '发布内容', '发布后门户立即可见（定时发布内容将立即发布），确认发布？') }, () => '发布'))
      if (row.status === '已发布') btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'warning', disabled: dis, onClick: () => confirmAction(row, 'offline', '下线内容', '下线后门户不再展示该内容，确认下线？') }, () => '下线'))
      btns.push(h(NButton, { size: 'tiny', quaternary: true, onClick: () => openVersions(row) }, () => '版本'))
      btns.push(h(NButton, { size: 'tiny', quaternary: true, onClick: () => openPreview(row) }, () => '预览'))
      btns.push(h(NButton, { size: 'tiny', quaternary: true, disabled: dis, onClick: () => action(row, 'copy') }, () => '复制'))
      btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: dis, onClick: () => removeRow(row) }, () => '删除'))
      return h(NSpace, { size: 2, wrap: true }, () => btns)
    }
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>门户内容管理</h1>
        <p>内容新增（草稿）→ 提交审核 → 审核通过即发布 → 门户可见；草稿 / 已下线 / 定时发布可直接发布；驳回需填写原因；下线或修改已发布内容后自动刷新门户缓存</p>
      </div>
    </div>

    <DataTable ref="tableRef" :loader="(p: any) => http.get('/tenant/cms/contents', p)" :columns="columns" :page-size="10">
      <template #filters="{ query }">
        <n-input v-model:value="query.keyword" placeholder="标题 / 摘要关键词" clearable size="small" style="width: 200px" />
        <n-select v-model:value="query.categoryId" :options="catOptions" placeholder="全部栏目" clearable size="small" style="width: 160px" />
        <n-select v-model:value="query.status" :options="STATUSES.map((s) => ({ label: s, value: s }))" placeholder="全部状态" clearable size="small" style="width: 130px" />
      </template>
      <template #toolbar>
        <span class="muted small">共 {{ categories.length }} 个栏目；定时发布内容由定时任务每分钟扫描发布</span>
        <n-space :size="8" class="write-only">
          <n-button size="small" type="primary" :disabled="auth.readOnly" @click="openCreate">新建内容</n-button>
        </n-space>
      </template>
    </DataTable>

    <n-modal v-model:show="editorShow" preset="card" style="width: 980px; max-width: 96vw" :title="form.id ? '编辑内容' : '新建内容'" :mask-closable="false">
      <n-form label-placement="top">
        <div style="display: grid; grid-template-columns: 2fr 1fr; gap: 16px">
          <div>
            <n-form-item label="标题" required><n-input v-model:value="form.title" placeholder="请输入内容标题" :maxlength="100" show-count /></n-form-item>
            <n-form-item label="摘要"><n-input v-model:value="form.summary" type="textarea" :rows="2" placeholder="列表页展示的摘要，建议 60 字以内" :maxlength="200" /></n-form-item>
          </div>
          <div>
            <n-form-item label="所属栏目" required><n-select v-model:value="form.categoryId" :options="catOptions" placeholder="请选择栏目" /></n-form-item>
            <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
              <n-form-item label="作者"><n-input v-model:value="form.author" placeholder="选填" /></n-form-item>
              <n-form-item label="来源"><n-input v-model:value="form.source" placeholder="如：学校发布" /></n-form-item>
            </div>
          </div>
        </div>
        <n-form-item label="封面图"><ImageUpload v-model:value="form.coverImage" module="cms" :disabled="auth.readOnly" /></n-form-item>
        <n-form-item label="正文（WangEditor 5 富文本，脚本等危险标签将按白名单清洗）">
          <RichEditor v-model:value="form.content" :height="360" />
        </n-form-item>
        <div style="display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px">
          <n-form-item label="置顶"><n-switch v-model:value="form.topFlag" /></n-form-item>
          <n-form-item label="排序值"><n-input-number v-model:value="form.sortNo" :min="0" :max="9999" style="width: 100%" /></n-form-item>
          <n-form-item label="定时发布"><n-switch v-model:value="form.schedule" /></n-form-item>
          <n-form-item label="定时发布时间">
            <n-date-picker v-model:value="form.scheduledAt" type="datetime" :disabled="!form.schedule" style="width: 100%" />
          </n-form-item>
        </div>
        <n-collapse>
          <n-collapse-item title="SEO 设置（选填）" name="seo">
            <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
              <n-form-item label="SEO 标题"><n-input v-model:value="form.seoTitle" :maxlength="80" /></n-form-item>
              <n-form-item label="SEO 关键词"><n-input v-model:value="form.seoKeywords" placeholder="多个关键词用英文逗号分隔" :maxlength="120" /></n-form-item>
            </div>
            <n-form-item label="SEO 描述"><n-input v-model:value="form.seoDescription" type="textarea" :rows="2" :maxlength="200" /></n-form-item>
          </n-collapse-item>
        </n-collapse>
      </n-form>
      <template #footer>
        <div class="flex-between">
          <span class="muted small">{{ form.status ? '当前状态：' + form.status : '新建内容保存后为草稿状态' }}{{ form.scheduleText ? '（已设定时：' + form.scheduleText + '）' : '' }}</span>
          <n-space>
            <n-button @click="editorShow = false">取消</n-button>
            <n-button type="primary" secondary :loading="saving" :disabled="auth.readOnly" @click="doSave(false)">保存</n-button>
            <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="doSave(true)">保存并提交审核</n-button>
          </n-space>
        </div>
      </template>
    </n-modal>

    <n-modal v-model:show="versionsShow" preset="card" style="width: 680px; max-width: 96vw" :title="'版本历史 · ' + (versionTarget ? versionTarget.title : '')">
      <div v-if="!versions.length" class="empty-tip">暂无历史版本</div>
      <n-table v-else :single-line="false" size="small">
        <thead><tr><th>版本</th><th>标题</th><th>保存时间</th><th>操作</th></tr></thead>
        <tbody>
          <tr v-for="v in versions" :key="v.id">
            <td class="num">V{{ v.versionNo }}</td>
            <td>{{ v.title }}</td>
            <td class="num">{{ fmtTime(v.createdAt) }}</td>
            <td><n-button size="tiny" type="primary" secondary :disabled="auth.readOnly" @click="rollback(v)">回滚到此版本</n-button></td>
          </tr>
        </tbody>
      </n-table>
    </n-modal>

    <n-modal v-model:show="previewShow" preset="card" style="width: 780px; max-width: 96vw" :title="'内容预览 · ' + (previewData.title || '')">
      <div class="muted small mb16">{{ previewData.categoryName }} · 状态：{{ previewData.status }} · 输出前已经过 XSS 白名单二次清洗</div>
      <h2 style="margin: 0 0 12px; font-size: 20px">{{ previewData.title }}</h2>
      <div class="article-preview" style="line-height: 1.9; font-size: 15px" v-html="previewData.content"></div>
    </n-modal>
  </div>
</template>
