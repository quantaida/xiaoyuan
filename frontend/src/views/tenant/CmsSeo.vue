<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const saving = ref(false)
const form = reactive<any>({
  siteName: '', defaultTitle: '', defaultKeywords: '', defaultDescription: '', defaultShareImage: '',
  robotsRule: '', verificationCode: '', analyticsCode: ''
})

async function load() {
  loading.value = true
  try {
    const d: any = await http.get('/tenant/cms/seo')
    Object.assign(form, {
      siteName: d.siteName || '', defaultTitle: d.defaultTitle || '', defaultKeywords: d.defaultKeywords || '',
      defaultDescription: d.defaultDescription || '', defaultShareImage: d.defaultShareImage || '',
      robotsRule: d.robotsRule || '', verificationCode: d.verificationCode || '', analyticsCode: d.analyticsCode || ''
    })
  } catch (e) {
  } finally {
    loading.value = false
  }
}
onMounted(load)

async function save() {
  saving.value = true
  try {
    await http.put('/tenant/cms/seo', { ...form })
    toast('success', 'SEO 设置已保存，门户缓存已刷新')
  } catch (e) {
  } finally {
    saving.value = false
  }
}

async function evict() {
  try {
    await http.post('/tenant/cms/cache/evict', {})
    toast('success', '门户缓存已全量刷新')
  } catch (e) {}
}
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>SEO 与站点设置</h1>
        <p>每页 title、meta description、canonical、OG 输出取自此处；统计代码仅允许白名单来源（百度统计、51.la、Google Tag Manager、Umami、Plausible）</p>
      </div>
      <n-space class="write-only">
        <n-button size="small" :disabled="auth.readOnly" @click="evict">刷新门户缓存</n-button>
      </n-space>
    </div>

    <div class="page-card" style="max-width: 900px">
      <n-form label-placement="top" :disabled="auth.readOnly">
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="站点名称"><n-input v-model:value="form.siteName" :maxlength="40" /></n-form-item>
          <n-form-item label="默认 SEO 标题"><n-input v-model:value="form.defaultTitle" :maxlength="80" placeholder="首页 title，如：哈尔滨信息工程学院 · 校园综合服务平台" /></n-form-item>
          <n-form-item label="默认关键词"><n-input v-model:value="form.defaultKeywords" :maxlength="200" placeholder="多个关键词用英文逗号分隔" /></n-form-item>
          <n-form-item label="默认分享图"><n-input v-model:value="form.defaultShareImage" placeholder="如 /img/banner.svg 或 https://…" /></n-form-item>
        </div>
        <n-form-item label="默认 SEO 描述"><n-input v-model:value="form.defaultDescription" type="textarea" :rows="2" :maxlength="300" /></n-form-item>
        <n-form-item label="robots.txt 规则">
          <n-input v-model:value="form.robotsRule" type="textarea" :rows="5" placeholder="User-agent: *&#10;Disallow: /tenant/&#10;Disallow: /platform/&#10;Disallow: /api/&#10;Allow: /" />
          <div class="form-hint">每行一条；系统会自动追加 Sitemap 地址；后台与接口路径务必保留 Disallow</div>
        </n-form-item>
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="站长验证码（如百度站点验证 meta 值）"><n-input v-model:value="form.verificationCode" :maxlength="120" placeholder="选填" /></n-form-item>
          <n-form-item label="统计代码（script 标签）"><n-input v-model:value="form.analyticsCode" placeholder='如 &lt;script src="https://hm.baidu.com/hm.js?xxx"&gt;&lt;/script&gt;' /></n-form-item>
        </div>
        <div class="form-hint" style="margin-bottom: 16px">统计代码仅接受 https 且来源为 hm.baidu.com / sdk.51.la / www.googletagmanager.com / analytics.umami.is / plausible.io 的脚本，其它内容将被拦截。</div>
        <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="save">保存 SEO 设置</n-button>
      </n-form>
    </div>
  </div>
</template>
