<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import StatusTag from '@/components/StatusTag.vue'
import { fmtMoney, fmtTime } from '@/utils/format'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const d = ref<any>({})
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    d.value = (await http.get(`/platform/tenants/${route.params.id}`)) || {}
  } catch (e) {
  } finally {
    loading.value = false
  }
}
onMounted(load)

async function enterReadOnly() {
  try {
    await auth.enterReadOnly(Number(route.params.id), d.value.schoolName)
    router.push('/tenant/dashboard')
  } catch (e) {}
}

async function resetAdmin() {
  try {
    const res: any = await http.post(`/platform/tenants/${route.params.id}/reset-admin-password`, {})
    toast('success', (res && res.message) || '学校管理员密码已重置为学校统一初始口令，下次登录强制修改')
  } catch (e) {}
}
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>学校详情 · {{ d.schoolName || '' }}</h1>
        <p>仅展示学校汇总、套餐配额与到期信息，不展示报修单、报名单与学生明细；查看校内数据请进入只读视图</p>
      </div>
      <n-space>
        <n-button size="small" @click="router.push('/platform/tenants')">返回列表</n-button>
        <n-button size="small" type="info" secondary :disabled="d.status === '停用' || d.status === '到期'" @click="enterReadOnly">只读查看学校</n-button>
        <n-button size="small" type="warning" secondary :disabled="auth.readOnly" @click="resetAdmin">重置管理员密码</n-button>
      </n-space>
    </div>

    <div class="page-card mb16">
      <div class="flex-between mb16">
        <h2 class="section-title" style="margin: 0">基础信息</h2>
        <StatusTag :text="d.status || '—'" />
      </div>
      <div class="desc-grid">
        <div class="item"><div class="k">学校名称</div><div class="v">{{ d.schoolName || '—' }}</div></div>
        <div class="item"><div class="k">学校编码（租户编码）</div><div class="v num">{{ d.tenantCode || '—' }}</div></div>
        <div class="item"><div class="k">学校类型 / 城市</div><div class="v">{{ d.schoolType || '—' }} · {{ d.city || '—' }}</div></div>
        <div class="item"><div class="k">联系人</div><div class="v">{{ d.contactName || '—' }} {{ d.contactPhone || '' }}</div></div>
        <div class="item"><div class="k">套餐</div><div class="v">{{ d.planName || '—' }}</div></div>
        <div class="item"><div class="k">到期日 / 试用截止</div><div class="v num">{{ d.expireDate || '—' }} / {{ d.trialEndDate || '—' }}</div></div>
        <div class="item"><div class="k">创建时间</div><div class="v num">{{ fmtTime(d.createdAt) }}</div></div>
        <div class="item"><div class="k">最近续期</div><div class="v num">{{ fmtTime(d.renewTime || d.lastRenewAt) }}</div></div>
        <div class="item"><div class="k">备注</div><div class="v">{{ d.remark || '—' }}</div></div>
      </div>
    </div>

    <div class="page-card mb16">
      <h2 class="section-title">套餐与配额</h2>
      <n-table :single-line="false" size="small">
        <thead><tr><th>配额项</th><th>上限</th><th>已用</th><th>说明</th></tr></thead>
        <tbody>
          <tr><td>席位（账号数）</td><td class="num">{{ d.seatLimit ?? '—' }}</td><td class="num">{{ d.seatUsed ?? d.userCount ?? '—' }}</td><td>超出后新增账号被拦截并提示升级套餐</td></tr>
          <tr><td>小程序数</td><td class="num">{{ d.miniappLimit ?? '—' }}</td><td class="num">{{ d.miniappUsed ?? '—' }}</td><td>每校默认 1 个学校小程序</td></tr>
          <tr><td>存储（GB）</td><td class="num">{{ d.storageLimitGb ?? '—' }}</td><td class="num">{{ d.storageUsedGb ?? '—' }}</td><td>对象存储 tenants/{租户ID}/ 路径用量</td></tr>
          <tr><td>短信（条）</td><td class="num">{{ d.smsLimit ?? '—' }}</td><td class="num">{{ d.smsUsed ?? '—' }}</td><td>短信通道发送计数</td></tr>
          <tr><td>接口调用（次）</td><td class="num">{{ d.apiLimit ?? '—' }}</td><td class="num">{{ d.apiUsed ?? '—' }}</td><td>月度接口调用配额</td></tr>
        </tbody>
      </n-table>
    </div>

    <div class="page-card" v-if="d.apps || d.domains || d.portal">
      <h2 class="section-title">门户与域名</h2>
      <div class="desc-grid">
        <div class="item"><div class="k">门户地址</div><div class="v num">{{ d.portalUrl || (d.tenantCode ? 'https://' + d.tenantCode + '.quantaida.cloud' : '—') }}</div></div>
        <div class="item"><div class="k">已登记域名</div><div class="v">{{ (d.domains || []).map((x: any) => x.domain).join('、') || '—' }}</div></div>
        <div class="item"><div class="k">门户品牌色</div><div class="v">{{ d.portal ? d.portal.brandColor : '—' }}</div></div>
      </div>
    </div>
  </div>
</template>
