<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'

const auth = useAuthStore()
const router = useRouter()
const dialog = useDialog()
const tableRef = ref<any>(null)
const me = ref<any>({ user: {}, roles: [], permissions: [] })
const loginPath = computed(() => (auth.platform && !auth.readOnly ? '/platform/login' : '/tenant/login'))

const profile = reactive({ realName: '', phone: '', email: '', language: '简体中文', theme: '浅色' })
const savingProfile = ref(false)
const pwd = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const savingPwd = ref(false)

async function loadMe() {
  try {
    const res: any = await http.get('/auth/me')
    me.value = res || {}
    const u = res.user || {}
    profile.realName = u.realName || ''
    profile.phone = u.phone || ''
    profile.email = u.email || ''
    profile.language = u.language || '简体中文'
    profile.theme = u.theme || '浅色'
  } catch (e) {
    // 拦截器已提示
  }
}

async function saveProfile() {
  if (!profile.realName.trim()) return toast('warning', '请填写姓名')
  if (profile.phone && !/^1\d{10}$/.test(profile.phone)) return toast('warning', '请填写正确的 11 位手机号')
  savingProfile.value = true
  try {
    await http.put('/auth/profile', { ...profile })
    toast('success', '个人信息已保存')
    await auth.fetchMe()
    await loadMe()
  } catch (e) {
  } finally {
    savingProfile.value = false
  }
}

async function savePwd() {
  if (!pwd.oldPassword) return toast('warning', '请输入原密码')
  if (!pwd.newPassword) return toast('warning', '请输入新密码')
  if (pwd.newPassword !== pwd.confirmPassword) return toast('warning', '两次输入的新密码不一致')
  savingPwd.value = true
  try {
    await auth.changePassword({ oldPassword: pwd.oldPassword, newPassword: pwd.newPassword })
    toast('success', '密码修改成功，请使用新密码重新登录')
    auth.clear()
    router.replace(loginPath.value)
  } catch (e) {
  } finally {
    savingPwd.value = false
  }
}

const logColumns = computed(() => [
  { title: '登录时间', key: 'createdAt', width: 170 },
  { title: '登录端', key: 'loginType', width: 110 },
  { title: 'IP 地址', key: 'ip', width: 140 },
  { title: '结果', key: 'success', width: 100, render: (row: any) => h(StatusTagComp, { text: row.success === 1 || row.success === true ? '成功' : '失败' }) },
  { title: '失败原因', key: 'failReason', ellipsis: { tooltip: true } },
  { title: '浏览器/设备', key: 'userAgent', ellipsis: { tooltip: true } },
  {
    title: '操作', key: 'ops', width: 120, render: (row: any) => h(NSpace, { size: 4 }, () => [
      h(NButton, { size: 'tiny', type: 'error', secondary: true, disabled: auth.readOnly, onClick: () => kick(row) }, () => '强制下线')
    ])
  }
])

import StatusTagComp from '@/components/StatusTag.vue'

function kick(row: any) {
  dialog.warning({
    title: '强制下线',
    content: '将立即使该登录会话失效，用户需重新登录。确认继续？',
    positiveText: '确认下线',
    negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await http.post(`/auth/login-logs/${row.id}/kick`, {})
        toast('success', '已强制下线该会话')
        tableRef.value && tableRef.value.load()
      } catch (e) {}
    }
  })
}

onMounted(async () => {
  await loadMe()
  auth.fetchMe().catch(() => {})
})
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>个人中心</h1>
        <p>基本信息、安全设置与登录记录；修改密码后全部会话失效并强制重新登录</p>
      </div>
    </div>

    <div class="two-col mb16">
      <div class="page-card">
        <h2 class="section-title">基本信息</h2>
        <n-form label-placement="left" label-width="90" :disabled="auth.readOnly">
          <n-form-item label="账号"><n-input :value="me.user ? me.user.username : ''" disabled /></n-form-item>
          <n-form-item label="角色">
            <n-space :size="6" align="center">
              <n-tag v-for="r in me.roles || me.user?.roleNames || []" :key="r" size="small" type="info">{{ r }}</n-tag>
              <span v-if="!(me.roles || []).length && !(me.user?.roleNames || []).length" class="muted">—</span>
            </n-space>
          </n-form-item>
          <n-form-item label="姓名"><n-input v-model:value="profile.realName" placeholder="请输入姓名" :maxlength="30" /></n-form-item>
          <n-form-item label="手机号"><n-input v-model:value="profile.phone" placeholder="11 位手机号" :maxlength="11" /></n-form-item>
          <n-form-item label="邮箱"><n-input v-model:value="profile.email" placeholder="用于接收通知（选填）" :maxlength="60" /></n-form-item>
          <n-form-item label="语言">
            <n-select v-model:value="profile.language" :options="[{ label: '简体中文', value: '简体中文' }]" />
          </n-form-item>
          <n-form-item label="主题">
            <n-select v-model:value="profile.theme" :options="[{ label: '浅色', value: '浅色' }, { label: '深色', value: '深色' }]" />
          </n-form-item>
          <n-form-item label=" ">
            <n-button type="primary" :loading="savingProfile" :disabled="auth.readOnly" @click="saveProfile">保存基本信息</n-button>
          </n-form-item>
        </n-form>
      </div>

      <div class="page-card">
        <h2 class="section-title">安全设置</h2>
        <n-alert v-if="auth.readOnly" type="warning" :bordered="false" style="margin-bottom: 12px">只读查看模式下不可修改密码，请退出只读视图后使用平台账号登录修改。</n-alert>
        <n-form label-placement="left" label-width="90" :disabled="auth.readOnly">
          <n-form-item label="原密码"><n-input v-model:value="pwd.oldPassword" type="password" show-password-on="click" placeholder="请输入原密码" :maxlength="64" /></n-form-item>
          <n-form-item label="新密码"><n-input v-model:value="pwd.newPassword" type="password" show-password-on="click" placeholder="8–32 位，至少三类字符" :maxlength="32" /></n-form-item>
          <n-form-item label="确认密码"><n-input v-model:value="pwd.confirmPassword" type="password" show-password-on="click" placeholder="再次输入新密码" :maxlength="32" /></n-form-item>
          <n-form-item label=" ">
            <n-button type="warning" :loading="savingPwd" :disabled="auth.readOnly" @click="savePwd">修改密码并重新登录</n-button>
          </n-form-item>
        </n-form>
        <div class="form-hint" style="margin-top: 8px">密码要求：8–32 位；大写字母、小写字母、数字、符号至少三类；不含账号名；不含连续 3 位重复字符；不与最近 3 次使用的密码相同。</div>
      </div>
    </div>

    <div class="flex-between mb16" style="margin-bottom: 12px">
      <h2 class="section-title" style="margin: 0">登录记录</h2>
    </div>
    <DataTable ref="tableRef" :loader="(p: any) => http.get('/auth/login-logs', p)" :columns="logColumns" :page-size="10" />
  </div>
</template>
