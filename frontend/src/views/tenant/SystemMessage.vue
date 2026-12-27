<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import StatusTag from '@/components/StatusTag.vue'
import { fmtTime, pageList } from '@/utils/format'

const auth = useAuthStore()
const channels = ref<any[]>([])
const templates = ref<any[]>([])
const smsProviders = ref<string[]>([])
const subProviders = ref<string[]>([])
const loading = ref(false)
const show = ref(false)
const saving = ref(false)
const form = reactive<any>({ id: null, nodeCode: '', nodeName: '', channel: '站内信', templateCode: '', templateContent: '', enabled: true })
const NODES = [
  { code: 'repair-dispatched', name: '报修派单' }, { code: 'repair-accepted', name: '报修接单' }, { code: 'repair-finished', name: '报修完工待验收' },
  { code: 'repair-timeout', name: '报修超时提醒' }, { code: 'venue-reviewed', name: '场馆预约审核结果' }, { code: 'activity-reviewed', name: '活动审核结果' },
  { code: 'signup-reviewed', name: '报名审核结果' }, { code: 'errand-progress', name: '跑腿进度' }, { code: 'feedback-replied', name: '反馈回复' }, { code: 'feedback-revisit', name: '反馈回访' }
]
const CHANNELS = ['站内信', '短信', '小程序订阅消息']

async function loadAll() {
  loading.value = true
  try {
    const [c, t] = await Promise.all([http.get('/tenant/system/message-channels'), http.get('/tenant/system/message-templates')])
    channels.value = (c && c.list) || []
    smsProviders.value = (c && c.smsProviders) || []
    subProviders.value = (c && c.subscribeProviders) || []
    templates.value = pageList(t)
  } catch (e) {
  } finally {
    loading.value = false
  }
}
onMounted(loadAll)

function openEdit(ch: any) {
  Object.assign(form, { channelType: ch.channelType, provider: ch.provider || (ch.channelType === '短信' ? 'LOCAL_LOG' : 'LOCAL_LOG'), enabled: ch.enabled === 1, signName: ch.signName || '', templateCode: ch.templateCode || '', configJson: ch.configJson || '', accessKey: '', secretKey: '', testPhone: '' })
  channelEdit.value = true
}
const channelEdit = ref(false)
const channelForm = reactive<any>({})
const channelSaving = ref(false)

function editChannel(ch: any) {
  Object.assign(channelForm, { channelType: ch.channelType, provider: ch.provider, enabled: ch.enabled === 1, signName: ch.signName || '', templateCode: ch.templateCode || '', configJson: ch.configJson || '', accessKey: '', secretKey: '', testPhone: '' })
  channelEdit.value = true
}

function providerOptions(type: string) {
  const list = type === '短信' ? smsProviders.value : subProviders.value
  const names: Record<string, string> = { ALIYUN: '阿里云', TENCENT: '腾讯云', HUAWEI: '华为云', QINIU: '七牛云', LOCAL_LOG: '本地日志（降级，仅写日志 + 站内信）', WECHAT_SUBSCRIBE: '微信订阅消息' }
  return list.map((p) => ({ label: names[p] || p, value: p }))
}

async function testChannel() {
  channelSaving.value = true
  try {
    const res: any = await http.post('/tenant/system/message-channels/test', { ...channelForm })
    toast('success', (res && (res.message || res.result)) || '通道测试已执行，请查看测试记录')
  } catch (e) {
  } finally {
    channelSaving.value = false
  }
}

async function saveChannel() {
  channelSaving.value = true
  try {
    await http.post('/tenant/system/message-channels/save', { ...channelForm, enabled: channelForm.enabled })
    toast('success', '消息通道配置已保存并即时生效')
    channelEdit.value = false
    loadAll()
  } catch (e) {
  } finally {
    channelSaving.value = false
  }
}

function openTemplate(row?: any) {
  Object.assign(form, row ? { id: row.id, nodeCode: row.nodeCode, nodeName: row.nodeName, channel: row.channel, templateCode: row.templateCode || '', templateContent: row.templateContent || '', enabled: row.enabled !== 0 } : { id: null, nodeCode: NODES[0].code, nodeName: NODES[0].name, channel: '站内信', templateCode: '', templateContent: '', enabled: true })
  show.value = true
}

async function saveTemplate() {
  if (!form.templateContent.trim()) return toast('warning', '请填写模板内容')
  saving.value = true
  try {
    await http.post('/tenant/system/message-templates', { ...form, enabled: form.enabled ? 1 : 0 })
    toast('success', '消息模板已保存；同一节点同一通道仅保留一条模板')
    show.value = false
    loadAll()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

async function removeTemplate(row: any) {
  try {
    await http.del(`/tenant/system/message-templates/${row.id}`)
    toast('success', '模板已删除')
    loadAll()
  } catch (e) {}
}
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>消息配置</h1>
        <p>短信 6 渠道互斥启用（阿里云 / 腾讯云 / 华为云 / 七牛云 / 本地日志）；小程序订阅消息与站内信；密钥掩码展示、留空不改；未启用真实通道时自动降级写日志 + 站内信并在页面提示</p>
      </div>
    </div>

    <div class="page-card mb16">
      <h2 class="section-title">消息通道</h2>
      <n-alert type="info" :bordered="false" style="margin-bottom: 12px">
        当前短信渠道：{{ smsProviders.join(' / ') || '—' }}；订阅消息渠道：{{ subProviders.join(' / ') || '—' }}。同一类型仅允许启用一个通道，未配置真实密钥时请使用「本地日志」降级通道。
      </n-alert>
      <n-table :single-line="false" size="small">
        <thead><tr><th>通道类型</th><th>当前渠道</th><th>启用状态</th><th>签名</th><th>模板编号</th><th>访问密钥</th><th>更新时间</th><th>操作</th></tr></thead>
        <tbody>
          <tr v-for="c in channels" :key="c.id">
            <td>{{ c.channelType }}</td>
            <td><span class="num">{{ c.provider }}</span></td>
            <td><StatusTag :text="c.enabled === 1 ? '启用' : '停用'" /></td>
            <td>{{ c.signName || '—' }}</td>
            <td class="num">{{ c.templateCode || '—' }}</td>
            <td class="num small">{{ c.accessKey || '未配置' }}<span v-if="c.hasSecret"> / ******</span></td>
            <td class="num">{{ fmtTime(c.updatedAt) }}</td>
            <td><n-button size="tiny" secondary type="primary" @click="editChannel(c)">{{ auth.readOnly ? '查看' : '配置' }}</n-button></td>
          </tr>
          <tr v-if="!channels.length"><td colspan="8" class="empty-tip">暂无消息通道配置</td></tr>
        </tbody>
      </n-table>
    </div>

    <div class="page-card">
      <div class="flex-between mb16">
        <h2 class="section-title" style="margin: 0">消息模板（同节点同通道唯一）</h2>
        <n-button size="small" type="primary" :disabled="auth.readOnly" @click="openTemplate()">新增模板</n-button>
      </div>
      <n-table :single-line="false" size="small">
        <thead><tr><th>业务节点</th><th>通道</th><th>模板编号</th><th>模板内容</th><th>状态</th><th>操作</th></tr></thead>
        <tbody>
          <tr v-for="t in templates" :key="t.id">
            <td>{{ t.nodeName }}<span class="muted small num">（{{ t.nodeCode }}）</span></td>
            <td>{{ t.channel }}</td>
            <td class="num">{{ t.templateCode || '—' }}</td>
            <td class="small">{{ t.templateContent }}</td>
            <td><StatusTag :text="t.enabled === 1 ? '启用' : '停用'" /></td>
            <td>
              <n-space :size="4">
                <n-button size="tiny" quaternary type="primary" @click="openTemplate(t)">编辑</n-button>
                <n-button size="tiny" quaternary type="error" :disabled="auth.readOnly" @click="removeTemplate(t)">删除</n-button>
              </n-space>
            </td>
          </tr>
          <tr v-if="!templates.length"><td colspan="6" class="empty-tip">暂无消息模板，点击右上角新增</td></tr>
        </tbody>
      </n-table>
    </div>

    <n-modal v-model:show="channelEdit" preset="card" style="width: 600px; max-width: 96vw" :title="'配置消息通道 · ' + channelForm.channelType" :mask-closable="false">
      <n-form label-placement="top" :disabled="auth.readOnly">
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="通道类型"><n-input :value="channelForm.channelType" disabled /></n-form-item>
          <n-form-item label="服务渠道"><n-select v-model:value="channelForm.provider" :options="providerOptions(channelForm.channelType)" /></n-form-item>
          <n-form-item label="AccessKey"><n-input v-model:value="channelForm.accessKey" placeholder="留空表示不修改" autocomplete="off" /></n-form-item>
          <n-form-item label="SecretKey"><n-input v-model:value="channelForm.secretKey" type="password" show-password-on="click" placeholder="留空表示不修改" autocomplete="new-password" /></n-form-item>
          <n-form-item label="短信签名"><n-input v-model:value="channelForm.signName" placeholder="如：哈尔滨信息工程学院" /></n-form-item>
          <n-form-item label="模板编号"><n-input v-model:value="channelForm.templateCode" placeholder="短信模板 CODE 或订阅消息模板 ID" /></n-form-item>
          <n-form-item label="测试手机号"><n-input v-model:value="channelForm.testPhone" placeholder="测试通道时使用（选填）" /></n-form-item>
          <n-form-item label="启用该通道"><n-switch v-model:value="channelForm.enabled" /></n-form-item>
        </div>
        <n-form-item label="扩展配置（JSON）"><n-input v-model:value="channelForm.configJson" type="textarea" :rows="2" placeholder="选填，如小程序 AppID 等非敏感扩展项" /></n-form-item>
        <div class="form-hint">同一通道类型只能启用一个渠道，启用当前渠道时系统会自动停用其它渠道。</div>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="channelEdit = false">取消</n-button>
          <n-button :loading="channelSaving" :disabled="auth.readOnly" @click="testChannel">测试通道</n-button>
          <n-button type="primary" :loading="channelSaving" :disabled="auth.readOnly" @click="saveChannel">保存并生效</n-button>
        </n-space>
      </template>
    </n-modal>

    <n-modal v-model:show="show" preset="card" style="width: 560px; max-width: 96vw" :title="form.id ? '编辑消息模板' : '新增消息模板'" :mask-closable="false">
      <n-form label-placement="top">
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="业务节点">
            <n-select v-model:value="form.nodeCode" :options="NODES.map((n) => ({ label: n.name, value: n.code }))" @update:value="(v: string) => { form.nodeName = (NODES.find((n) => n.code === v) || {}).name || '' }" />
          </n-form-item>
          <n-form-item label="通道"><n-select v-model:value="form.channel" :options="CHANNELS.map((c) => ({ label: c, value: c }))" /></n-form-item>
          <n-form-item label="模板编号"><n-input v-model:value="form.templateCode" placeholder="短信/订阅消息模板编号，站内信可留空" /></n-form-item>
          <n-form-item label="是否启用"><n-switch v-model:value="form.enabled" /></n-form-item>
        </div>
        <n-form-item label="模板内容" required><n-input v-model:value="form.templateContent" type="textarea" :rows="3" :maxlength="500" placeholder="如：您的报修单 {单号} 已派单给 {师傅}，请留意上门时间。" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="saveTemplate">保存模板</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
