<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()
const form = reactive({ username: '', password: '', captchaCode: '', captchaId: '' })
const captchaImg = ref('')
const captchaLoading = ref(false)
const submitting = ref(false)

async function loadCaptcha() {
  captchaLoading.value = true
  try {
    const res: any = await http.get('/auth/captcha', { scope: '0' })
    form.captchaId = res.captchaId
    captchaImg.value = res.image
    form.captchaCode = ''
  } catch (e) {
    captchaImg.value = ''
  } finally {
    captchaLoading.value = false
  }
}

onMounted(loadCaptcha)

async function submit() {
  if (!form.username.trim()) return toast('warning', '请输入账号')
  if (!form.password) return toast('warning', '请输入密码')
  if (!form.captchaCode.trim()) return toast('warning', '请输入图形验证码')
  submitting.value = true
  try {
    const d = await auth.loginPlatform({
      username: form.username.trim(), password: form.password, captchaId: form.captchaId, captchaCode: form.captchaCode.trim()
    })
    try { await auth.fetchMe() } catch (e) {}
    if (d.mustChangePwd) router.replace('/change-password')
    else router.replace('/platform/dashboard')
  } catch (e) {
    form.captchaCode = ''
    loadCaptcha()
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="login-wrap" style="--brand:#1F6FEB">
    <section class="login-brand platform">
      <div class="logo-line"><span class="logo-mark">平</span><span>校园综合服务平台</span></div>
      <div>
        <h1>平台运营控制台</h1>
        <p>多租户 SaaS 运营：学校开通与续期、套餐与配额、账单、平台参数、域名与门户品牌、平台审计与只读巡检。</p>
        <div class="feats">
          <span>学校管理</span><span>套餐配额</span><span>账单与续期</span><span>平台参数 8 组</span><span>只读查看学校</span><span>平台审计</span>
        </div>
      </div>
      <div class="foot">校园综合服务平台 · 平台运营端（仅平台账号可登录）</div>
    </section>

    <section class="login-panel">
      <div class="login-card">
        <h2>平台运营端登录</h2>
        <p class="sub">平台运营控制台 · 请使用平台账号登录</p>
        <n-form label-placement="top" @submit.prevent="submit">
          <n-form-item label="账号">
            <n-input v-model:value="form.username" placeholder="请输入平台账号" autocomplete="username" :maxlength="40" />
          </n-form-item>
          <n-form-item label="密码">
            <n-input v-model:value="form.password" type="password" show-password-on="click" placeholder="请输入密码" autocomplete="current-password" :maxlength="64" @keyup.enter="submit" />
          </n-form-item>
          <n-form-item label="图形验证码">
            <div class="captcha-row">
              <n-input v-model:value="form.captchaCode" placeholder="请输入验证码" :maxlength="6" @keyup.enter="submit" />
              <img v-if="captchaImg" :src="captchaImg" :class="{ loading: captchaLoading }" alt="图形验证码，点击刷新" title="看不清？点击刷新" @click="loadCaptcha">
              <n-button v-else size="small" secondary :loading="captchaLoading" @click="loadCaptcha">获取验证码</n-button>
            </div>
          </n-form-item>
          <n-button type="primary" block size="large" attr-type="submit" :loading="submitting" style="margin-top: 4px">登 录</n-button>
        </n-form>
        <div class="login-links">
          <router-link to="/tenant/login">学校管理后台入口</router-link>
          <span class="muted">仅限平台运营人员使用</span>
        </div>
      </div>
    </section>
  </div>
</template>
