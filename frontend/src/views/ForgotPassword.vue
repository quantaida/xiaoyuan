<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { http, toast } from '@/api/http'

const router = useRouter()
const form = reactive({ tenantId: null as number | null, username: '', phone: '', captchaCode: '', captchaId: '' })
const schools = ref<any[]>([])
const captchaImg = ref('')
const sending = ref(false)
const done = ref(false)

async function searchSchools(keyword: string) {
  try {
    const res: any = await http.get('/auth/tenants', { keyword: keyword || undefined, page: 1, size: 50 })
    schools.value = res.list || []
  } catch (e) {
    schools.value = []
  }
}

async function loadCaptcha() {
  try {
    const res: any = await http.get('/auth/captcha', { scope: String(form.tenantId || 0) })
    form.captchaId = res.captchaId
    captchaImg.value = res.image
    form.captchaCode = ''
  } catch (e) {
    captchaImg.value = ''
  }
}

onMounted(() => {
  searchSchools('')
  loadCaptcha()
})

async function submit() {
  if (!form.tenantId) return toast('warning', '请选择学校')
  if (!form.username.trim()) return toast('warning', '请输入账号')
  if (!form.phone.trim()) return toast('warning', '请输入绑定手机号')
  if (!form.captchaCode.trim()) return toast('warning', '请输入图形验证码')
  sending.value = true
  try {
    await http.post('/auth/forgot', {
      tenantId: form.tenantId, username: form.username.trim(), phone: form.phone.trim(),
      captchaId: form.captchaId, captchaCode: form.captchaCode.trim()
    })
    done.value = true
  } catch (e) {
    loadCaptcha()
  } finally {
    sending.value = false
  }
}
</script>

<template>
  <div class="login-wrap" style="--brand:#1F6FEB; align-items:center; justify-content:center; padding: 24px 12px">
    <div class="login-card" style="max-width: 440px">
      <h2>忘记密码</h2>
      <p class="sub">填写账号与绑定手机号，验证通过后由管理员协助重置；为保护账号安全，无论账号是否存在均返回相同提示。</p>
      <n-alert v-if="done" type="success" :bordered="false" style="margin-bottom: 16px">
        如填写的信息与账号匹配，重置申请已提交，请留意学校管理员通知或联系学校服务电话。如未收到，请确认信息后重试。
      </n-alert>
      <n-form v-if="!done" label-placement="top" @submit.prevent="submit">
        <n-form-item label="选择学校">
          <n-select v-model:value="form.tenantId" filterable remote clearable :options="schools.map((s) => ({ label: s.schoolName, value: s.id }))" placeholder="输入学校名称搜索" @search="searchSchools" />
        </n-form-item>
        <n-form-item label="账号">
          <n-input v-model:value="form.username" placeholder="请输入账号" :maxlength="40" />
        </n-form-item>
        <n-form-item label="绑定手机号">
          <n-input v-model:value="form.phone" placeholder="请输入账号绑定的 11 位手机号" :maxlength="11" />
        </n-form-item>
        <n-form-item label="图形验证码">
          <div class="captcha-row">
            <n-input v-model:value="form.captchaCode" placeholder="请输入验证码" :maxlength="6" @keyup.enter="submit" />
            <img v-if="captchaImg" :src="captchaImg" alt="图形验证码，点击刷新" title="点击刷新" @click="loadCaptcha">
          </div>
        </n-form-item>
        <n-button type="primary" block size="large" attr-type="submit" :loading="sending">提交重置申请</n-button>
      </n-form>
      <div class="login-links">
        <router-link to="/tenant/login">返回学校登录</router-link>
        <router-link to="/platform/login">平台登录</router-link>
      </div>
    </div>
  </div>
</template>
