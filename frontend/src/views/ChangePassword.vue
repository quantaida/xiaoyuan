<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()
const form = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const submitting = ref(false)

const isPlatform = computed(() => auth.platform)
const loginPath = computed(() => (isPlatform.value && !auth.readOnly ? '/platform/login' : '/tenant/login'))

const strength = computed(() => {
  const p = form.newPassword
  if (!p) return { level: 0, text: '请输入新密码' }
  let kinds = 0
  if (/[A-Z]/.test(p)) kinds++
  if (/[a-z]/.test(p)) kinds++
  if (/\d/.test(p)) kinds++
  if (/[^A-Za-z0-9]/.test(p)) kinds++
  if (p.length < 8 || kinds < 3) return { level: 1, text: '强度不足：需 8–32 位且包含大小写字母、数字、符号中至少三类' }
  if (p.length >= 12 && kinds === 4) return { level: 3, text: '强度良好' }
  return { level: 2, text: '强度中等' }
})

async function submit() {
  if (!form.oldPassword) return toast('warning', '请输入原密码')
  if (!form.newPassword) return toast('warning', '请输入新密码')
  if (form.newPassword !== form.confirmPassword) return toast('warning', '两次输入的新密码不一致')
  if (form.newPassword === form.oldPassword) return toast('warning', '新密码不能与原密码相同')
  submitting.value = true
  try {
    await auth.changePassword({ oldPassword: form.oldPassword, newPassword: form.newPassword })
    toast('success', '密码修改成功，请使用新密码重新登录')
    auth.clear()
    router.replace(loginPath.value)
  } catch (e) {
    // 错误文案已由拦截器提示
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="login-wrap" style="--brand:#1F6FEB; align-items:center; justify-content:center; padding: 24px 12px">
    <div class="login-card" style="max-width: 460px">
      <h2>修改密码</h2>
      <p class="sub">
        {{ auth.mustChangePwd ? '首次登录或安全策略要求，请先修改初始密码后再继续使用。' : '定期修改密码有助于保护账号安全，修改后所有会话将失效并需重新登录。' }}
      </p>
      <n-alert v-if="auth.mustChangePwd" type="warning" :bordered="false" style="margin-bottom: 16px">
        未修改初始密码前无法访问其他功能。新密码需 8–32 位，包含大写字母、小写字母、数字、符号中至少三类，不能包含账号名、不能有连续 3 位重复字符，且不能与最近 3 次使用过的密码相同。
      </n-alert>
      <n-form label-placement="top" @submit.prevent="submit">
        <n-form-item label="原密码">
          <n-input v-model:value="form.oldPassword" type="password" show-password-on="click" placeholder="请输入当前密码（初始密码见学校/平台管理员通知）" autocomplete="current-password" :maxlength="64" />
        </n-form-item>
        <n-form-item label="新密码">
          <n-input v-model:value="form.newPassword" type="password" show-password-on="click" placeholder="8–32 位，至少三类字符" autocomplete="new-password" :maxlength="32" />
        </n-form-item>
        <div v-if="form.newPassword" class="form-hint" :style="{ marginTop: '-8px', marginBottom: '12px', color: strength.level === 1 ? 'var(--c-danger)' : strength.level === 2 ? 'var(--c-warning)' : 'var(--c-success)' }">
          {{ strength.text }}
        </div>
        <n-form-item label="确认新密码">
          <n-input v-model:value="form.confirmPassword" type="password" show-password-on="click" placeholder="请再次输入新密码" autocomplete="new-password" :maxlength="32" @keyup.enter="submit" />
        </n-form-item>
        <n-button type="primary" block size="large" attr-type="submit" :loading="submitting">确认修改并重新登录</n-button>
      </n-form>
      <div class="login-links">
        <router-link :to="loginPath">返回登录页</router-link>
        <span class="muted">{{ auth.displayName }}</span>
      </div>
    </div>
  </div>
</template>
