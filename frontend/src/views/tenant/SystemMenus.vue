<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { pageList } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const terminal = ref<'PC' | 'PORTAL' | 'MINIAPP'>('PC')
const flat = ref<any[]>([])
const loading = ref(false)
const saving = ref(false)
const show = ref(false)
const form = reactive<any>({ id: null, parentId: 0, menuName: '', menuType: 'MENU', path: '', component: '', permCode: '', sortNo: 0, visible: true, linkType: '站内页面', linkUrl: '', requiredRole: '' })
const ROLES = ['学生', '教职工', '维修师傅', '后勤管理员', '活动主办方', '跑腿接单员', '平台运营', '学校管理员', '学校领导', '校外访客']
const terminals = [{ label: 'PC 后台导航', value: 'PC' }, { label: '门户导航', value: 'PORTAL' }, { label: '小程序 tabBar', value: 'MINIAPP' }]

async function load() {
  loading.value = true
  try {
    flat.value = pageList(await http.get('/tenant/system/menus', { terminal: terminal.value }))
  } catch (e) {
    flat.value = []
  } finally {
    loading.value = false
  }
}
onMounted(load)

function switchTerminal(t: any) {
  terminal.value = t
  load()
}

// 由平铺列表构建带层级的展示行
const rows = computed(() => {
  const out: any[] = []
  const walk = (parentId: number, depth: number) => {
    flat.value.filter((m) => (m.parentId || 0) === parentId).sort((a, b) => (a.sortNo ?? 0) - (b.sortNo ?? 0)).forEach((m) => {
      out.push({ ...m, _depth: depth })
      walk(m.id, depth + 1)
    })
  }
  walk(0, 0)
  return out
})

const parentOptions = computed(() => [{ label: '顶级菜单', value: 0 }, ...rows.value.filter((r) => r.id !== form.id && r.menuType !== 'BUTTON').map((r) => ({ label: '　'.repeat(r._depth) + r.menuName, value: r.id }))])

function openCreate(parentId = 0) {
  Object.assign(form, { id: null, parentId, menuName: '', menuType: terminal.value === 'MINIAPP' ? 'MENU' : (parentId ? 'MENU' : 'DIR'), path: '', component: '', permCode: '', sortNo: 0, visible: true, linkType: '站内页面', linkUrl: '', requiredRole: terminal.value === 'MINIAPP' ? '学生' : '' })
  show.value = true
}
function openEdit(row: any) {
  Object.assign(form, { id: row.id, parentId: row.parentId || 0, menuName: row.menuName, menuType: row.menuType || 'MENU', path: row.path || '', component: row.component || '', permCode: row.permCode || '', sortNo: row.sortNo ?? 0, visible: row.visible !== 0, linkType: row.linkType || '站内页面', linkUrl: row.linkUrl || '', requiredRole: row.requiredRole || '' })
  show.value = true
}

function saveNode() {
  if (!form.menuName.trim()) return toast('warning', '请填写菜单名称')
  if (terminal.value === 'MINIAPP' && !form.requiredRole) return toast('warning', '小程序端每个菜单必须指定所属角色')
  const node: any = { ...form }
  if (form.id) {
    const i = flat.value.findIndex((m) => m.id === form.id)
    if (i >= 0) flat.value[i] = { ...flat.value[i], ...node }
  } else {
    node.id = -Date.now()
    flat.value.push(node)
  }
  show.value = false
}

function removeNode(row: any) {
  dialog.warning({
    title: '删除菜单', content: `确认删除「${row.menuName}」及其下级菜单？保存后即时生效。`, positiveText: '确认删除', negativeText: '取消',
    onPositiveClick: () => {
      const ids = new Set<number>([row.id])
      let changed = true
      while (changed) {
        changed = false
        flat.value.forEach((m) => { if (ids.has(m.parentId) && !ids.has(m.id)) { ids.add(m.id); changed = true } })
      }
      flat.value = flat.value.filter((m) => !ids.has(m.id))
    }
  })
}

function buildTree(parentId: number): any[] {
  return flat.value.filter((m) => (m.parentId || 0) === parentId).sort((a, b) => (a.sortNo ?? 0) - (b.sortNo ?? 0)).map((m) => ({
    menuName: m.menuName, menuType: m.menuType || 'MENU', path: m.path || '', component: m.component || '', icon: m.icon || '', permCode: m.permCode || '',
    sortNo: m.sortNo ?? 0, visible: m.visible !== 0, linkType: m.linkType || '站内页面', linkUrl: m.linkUrl || '', requiredRole: m.requiredRole || '',
    children: buildTree(m.id)
  }))
}

async function saveAll() {
  saving.value = true
  try {
    const tree = terminal.value === 'MINIAPP' ? buildTree(0) : buildTree(0)
    const res: any = await http.post('/tenant/system/menus/save', { terminal: terminal.value, tree })
    toast('success', (res && res.message) || '菜单已保存并即时生效')
    await load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

function resetDefault() {
  dialog.warning({
    title: '恢复默认菜单', content: '将把当前终端菜单恢复为系统默认结构，自定义菜单将被覆盖，确认继续？', positiveText: '确认恢复', negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.post('/tenant/system/menus/reset-default', { terminal: terminal.value })
        toast('success', '已恢复默认菜单')
        await load()
      } catch (e) {}
    }
  })
}
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>菜单可视化</h1>
        <p>PC 后台导航 / 门户导航 / 小程序 tabBar 三端菜单可增删改、调整层级与属性，保存即生效并重新生成门户缓存；小程序端每个角色需保持 2–5 个入口</p>
      </div>
      <n-space>
        <n-button size="small" :disabled="auth.readOnly" @click="resetDefault">恢复默认</n-button>
        <n-button size="small" type="primary" :loading="saving" :disabled="auth.readOnly" @click="saveAll">保存当前终端菜单</n-button>
      </n-space>
    </div>

    <div class="page-card">
      <n-tabs :value="terminal" type="line" @update:value="switchTerminal">
        <n-tab v-for="t in terminals" :key="t.value" :name="t.value">{{ t.label }}</n-tab>
      </n-tabs>
      <div class="flex-between mb16">
        <span class="muted small">当前终端：{{ terminals.find((t) => t.value === terminal)?.label }}，共 {{ rows.length }} 个节点；修改后请点击右上角「保存当前终端菜单」</span>
        <n-button size="small" type="primary" secondary class="write-only" :disabled="auth.readOnly" @click="openCreate(0)">新增顶级菜单</n-button>
      </div>
      <n-data-table :columns="[
        { title: '菜单名称', key: 'menuName', minWidth: 220, render: (r: any) => '　'.repeat(r._depth) + r.menuName },
        { title: '类型', key: 'menuType', width: 90, render: (r: any) => r.menuType === 'DIR' ? '目录' : r.menuType === 'BUTTON' ? '按钮' : '菜单' },
        { title: '路由/路径', key: 'path', width: 150 },
        { title: '权限码', key: 'permCode', width: 150 },
        { title: '跳转/角色', key: 'linkUrl', width: 170, ellipsis: { tooltip: true }, render: (r: any) => terminal === 'MINIAPP' ? (r.requiredRole || '—') : ((r.linkType === '外链' ? r.linkUrl : r.path) || '—') },
        { title: '排序', key: 'sortNo', width: 70, align: 'right' },
        { title: '显示', key: 'visible', width: 80, render: (r: any) => r.visible === 0 ? '隐藏' : '显示' },
        { title: '操作', key: 'ops', width: 180, fixed: 'right', render: (r: any) => h(NSpace, { size: 2 }, () => [
          h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => openEdit(r) }, () => '编辑'),
          h(NButton, { size: 'tiny', quaternary: true, disabled: auth.readOnly || r.menuType === 'BUTTON', onClick: () => openCreate(r.id) }, () => '加子项'),
          h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly, onClick: () => removeNode(r) }, () => '删除')
        ]) }
      ]" :data="rows" :loading="loading" :bordered="false" size="small" :row-key="(r: any) => r.id" :max-height="520" virtual-scroll />
    </div>

    <n-modal v-model:show="show" preset="card" style="width: 640px; max-width: 96vw" :title="form.id ? '编辑菜单节点' : '新增菜单节点'" :mask-closable="false">
      <n-form label-placement="top">
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="菜单名称" required><n-input v-model:value="form.menuName" :maxlength="30" /></n-form-item>
          <n-form-item label="上级菜单"><n-select v-model:value="form.parentId" :options="parentOptions" /></n-form-item>
          <n-form-item v-if="terminal !== 'MINIAPP'" label="节点类型"><n-select v-model:value="form.menuType" :options="[{ label: '目录', value: 'DIR' }, { label: '菜单', value: 'MENU' }, { label: '按钮', value: 'BUTTON' }]" /></n-form-item>
          <n-form-item v-if="terminal === 'MINIAPP'" label="所属角色" required><n-select v-model:value="form.requiredRole" :options="ROLES.map((r) => ({ label: r, value: r }))" /></n-form-item>
          <n-form-item v-if="terminal === 'PC'" label="路由路径"><n-input v-model:value="form.path" placeholder="如 /tenant/repairs" /></n-form-item>
          <n-form-item v-if="terminal === 'PC'" label="前端组件"><n-input v-model:value="form.component" placeholder="如 tenant/repairs" /></n-form-item>
          <n-form-item v-if="terminal === 'MINIAPP'" label="页面路径"><n-input v-model:value="form.path" placeholder="如 /pages/hall/repair/index" /></n-form-item>
          <n-form-item v-if="terminal === 'PORTAL'" label="链接路径"><n-input v-model:value="form.path" placeholder="如 /news" /></n-form-item>
          <n-form-item v-if="terminal !== 'MINIAPP'" label="权限码"><n-input v-model:value="form.permCode" placeholder="如 repair:view（按钮/接口共用）" /></n-form-item>
          <n-form-item v-if="terminal === 'PORTAL'" label="链接类型"><n-select v-model:value="form.linkType" :options="['站内页面', '外链'].map((t) => ({ label: t, value: t }))" /></n-form-item>
          <n-form-item v-if="terminal === 'PORTAL' && form.linkType === '外链'" label="外链地址"><n-input v-model:value="form.linkUrl" placeholder="https://…" /></n-form-item>
          <n-form-item label="排序值"><n-input-number v-model:value="form.sortNo" :min="0" :max="9999" style="width: 100%" /></n-form-item>
          <n-form-item v-if="terminal !== 'MINIAPP'" label="是否显示"><n-switch v-model:value="form.visible" /></n-form-item>
        </div>
        <div class="form-hint">PC 后台保存时会以当前树重建导航并自动把新菜单授权给「学校管理员」角色；如需为其他角色开放，请到「角色权限」授予。</div>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="show = false">取消</n-button>
          <n-button type="primary" :disabled="auth.readOnly" @click="saveNode">确定（尚未保存到服务器）</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
