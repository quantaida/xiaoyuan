<script setup lang="ts">
import { computed, onMounted, onBeforeUnmount } from 'vue'
import { zhCN, dateZhCN, createDiscreteApi, type GlobalThemeOverrides } from 'naive-ui'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const { message } = createDiscreteApi(['message'])

const brand = computed(() => auth.brandColor || '#1F6FEB')

const themeOverrides = computed<GlobalThemeOverrides>(() => ({
  common: {
    primaryColor: brand.value,
    primaryColorHover: '#1A5FD0',
    primaryColorPressed: '#164FB0',
    primaryColorSuppl: brand.value,
    successColor: '#16A34A',
    warningColor: '#D97706',
    errorColor: '#DC2626',
    infoColor: '#0EA5E9',
    borderRadius: '6px',
    borderRadiusSmall: '4px',
    fontSize: '14px',
    fontFamily: '-apple-system, "PingFang SC", "Microsoft YaHei", "Noto Sans SC", sans-serif'
  },
  Card: { borderRadius: '8px', paddingMedium: '20px' },
  DataTable: { thFontWeight: '600', thColor: '#F8FAFC', tdColorHover: '#F8FAFC' }
}))

function onToast(e: Event) {
  const d = (e as CustomEvent).detail || {}
  const fn = (message as any)[d.type] || message.error
  fn(d.text || '操作未成功', { duration: 3500, keepAliveOnHover: true })
}

onMounted(() => {
  window.addEventListener('campus-toast', onToast)
  document.documentElement.style.setProperty('--c-brand', brand.value)
})
onBeforeUnmount(() => window.removeEventListener('campus-toast', onToast))
</script>

<template>
  <n-config-provider :locale="zhCN" :date-locale="dateZhCN" :theme-overrides="themeOverrides">
    <n-dialog-provider>
      <n-message-provider>
        <router-view />
      </n-message-provider>
    </n-dialog-provider>
  </n-config-provider>
</template>
