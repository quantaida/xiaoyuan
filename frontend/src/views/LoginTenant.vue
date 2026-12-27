<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()

const PALETTE = ['#1F6FEB', '#0E7490', '#7C3AED', '#0F766E', '#B45309', '#BE123C']
const form = reactive({ tenantId: null as number | null, username: '', password: '', captchaCode: '', captchaId: '', rememberMe: true })
const schools = ref<any[]>([])
const schoolLoading = ref(false)
const captchaImg = ref('')
const captchaLoading = ref(false)
const submitting = ref(false)
const agreed = ref(false)
const agreeModal = ref(false)
const agreeType = ref<'agreement' | 'privacy'>('agreement')

const brandColor = computed(() => {
  const id = Number(form.tenantId || 0)
  return auth.brandColor || PALETTE[id % PALETTE.length]
})
const schoolName = computed(() => {
  const s = schools.value.find((x) => x.id === form.tenantId)
  return s ? s.schoolName : ''
})

async function searchSchools(keyword: string) {
  schoolLoading.value = true
  try {
    const res: any = await http.get('/auth/tenants', { keyword: keyword || undefined, page: 1, size: 50 })
    schools.value = res.list || []
  } catch (e) {
    schools.value = []
  } finally {
    schoolLoading.value = false
  }
}

async function loadCaptcha() {
  if (!form.tenantId) return
  captchaLoading.value = true
  try {
    const res: any = await http.get('/auth/captcha', { scope: String(form.tenantId) })
    form.captchaId = res.captchaId
    captchaImg.value = res.image
    form.captchaCode = ''
  } catch (e) {
    captchaImg.value = ''
  } finally {
    captchaLoading.value = false
  }
}

watch(
  () => form.tenantId,
  (v) => {
    if (v) loadCaptcha()
  }
)

onMounted(() => searchSchools(''))

async function submit() {
  if (!form.tenantId) return toast('warning', '请先选择学校')
  if (!form.username.trim()) return toast('warning', '请输入账号')
  if (!form.password) return toast('warning', '请输入密码')
  if (!form.captchaCode.trim()) return toast('warning', '请输入图形验证码')
  if (!agreed.value) return toast('warning', '请先阅读并同意用户协议与隐私政策')
  submitting.value = true
  try {
    const d = await auth.loginTenant({
      tenantId: form.tenantId, schoolName: schoolName.value, brandColor: brandColor.value,
      username: form.username.trim(), password: form.password, captchaId: form.captchaId, captchaCode: form.captchaCode.trim(), rememberMe: form.rememberMe
    })
    try { await auth.fetchMe() } catch (e) {}
    if (d.mustChangePwd) router.replace('/change-password')
    else router.replace('/tenant/dashboard')
  } catch (e) {
    form.captchaCode = ''
    if (form.tenantId) loadCaptcha()
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="login-wrap" :style="{ '--brand': brandColor }">
    <section class="login-brand">
      <div class="logo-line"><span class="logo-mark">校</span><span>校园综合服务平台</span></div>
      <div>
        <h1>{{ schoolName || '让校园服务更简单' }}</h1>
        <p>报修、场馆、活动、失物、闲置、跑腿与意见反馈，一个入口办理；后勤学工在一个工作台处理全部单据。</p>
        <div class="feats">
          <span>报修服务</span><span>场馆预约</span><span>活动报名</span><span>失物招领</span><span>校园闲置</span><span>跑腿代办</span><span>意见反馈</span>
        </div>
      </div>
      <div class="foot">校园综合服务平台 · 学校管理后台</div>
    </section>

    <section class="login-panel">
      <div class="login-card">
        <h2>学校管理后台</h2>
        <p class="sub">{{ schoolName ? schoolName + ' 管理后台' : '请选择学校后登录' }}</p>
        <n-form label-placement="top" @submit.prevent="submit">
          <n-form-item label="选择学校">
            <n-select
              v-model:value="form.tenantId"
              filterable
              remote
              clearable
              :options="schools.map((s) => ({ label: s.schoolName, value: s.id }))"
              :loading="schoolLoading"
              placeholder="输入学校名称搜索并选择"
              @search="searchSchools"
            />
          </n-form-item>
          <n-form-item label="账号">
            <n-input v-model:value="form.username" placeholder="请输入账号" autocomplete="username" :maxlength="40" />
          </n-form-item>
          <n-form-item label="密码">
            <n-input v-model:value="form.password" type="password" show-password-on="click" placeholder="请输入密码" autocomplete="current-password" :maxlength="64" @keyup.enter="submit" />
          </n-form-item>
          <n-form-item label="图形验证码">
            <div class="captcha-row">
              <n-input v-model:value="form.captchaCode" placeholder="请输入验证码" :maxlength="6" :disabled="!form.tenantId" @keyup.enter="submit" />
              <img
                v-if="form.tenantId && captchaImg"
                :src="captchaImg"
                :class="{ loading: captchaLoading }"
                alt="图形验证码，点击刷新"
                title="看不清？点击刷新"
                @click="loadCaptcha"
              >
              <n-button v-else size="small" secondary :disabled="!form.tenantId" :loading="captchaLoading" @click="loadCaptcha">获取验证码</n-button>
            </div>
          </n-form-item>
          <div style="margin-bottom: 16px; display: flex; flex-direction: column; gap: 8px">
            <n-checkbox v-model:checked="form.rememberMe" size="small">记住账号</n-checkbox>
            <n-space :size="4" align="center" :wrap="true">
              <n-checkbox v-model:checked="agreed" size="small">我已阅读并同意</n-checkbox>
              <a href="javascript:void(0)" style="font-size: 13px; white-space: nowrap" @click="agreeType = 'agreement'; agreeModal = true">《用户协议》</a>
              <span class="muted">与</span>
              <a href="javascript:void(0)" style="font-size: 13px; white-space: nowrap" @click="agreeType = 'privacy'; agreeModal = true">《隐私政策》</a>
            </n-space>
          </div>
          <n-button type="primary" block size="large" attr-type="submit" :loading="submitting" :disabled="!form.tenantId || !agreed">登 录</n-button>
        </n-form>
        <div class="login-links">
          <router-link to="/platform/login">平台运营入口</router-link>
          <router-link to="/forgot">忘记密码？</router-link>
        </div>
      </div>
    </section>

    <n-modal v-model:show="agreeModal" preset="card" style="max-width: 560px" :title="agreeType === 'agreement' ? '用户协议' : '隐私政策'">
      <div v-if="agreeType === 'agreement'" class="small" style="line-height: 1.9">
        <p>欢迎使用校园综合服务平台。本平台仅用于学校报修、场馆预约、活动报名、失物招领、校园闲置、跑腿代办与意见反馈等校园服务事项。</p>
        <p>您应使用真实身份信息注册并妥善保管账号密码，不得利用平台从事违法违规活动或发布不良信息。平台有权对违规内容进行审核、下架并保留追责权利。</p>
        <p>平台内涉及费用的服务按学校公示标准执行，支付与退款遵循微信支付及学校财务相关规定。</p>
      </div>
      <div v-else class="small" style="line-height: 1.9">
        <p>我们仅收集提供服务所必需的信息：账号、姓名、手机号、所属组织单元，以及您提交的业务单据内容与照片。</p>
        <p>您的手机号在列表、导出与消息中按规则脱敏展示；身份信息与宿舍房间信息按数据范围可见，跨组织单元不可见。</p>
        <p>未经您同意，我们不会向第三方提供您的个人信息，法律法规另有规定或学校管理需要的除外。</p>
      </div>
      <template #footer>
        <n-space justify="end">
          <n-button @click="agreeModal = false">关闭</n-button>
          <n-button type="primary" @click="agreed = true; agreeModal = false">我已阅读并同意</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
