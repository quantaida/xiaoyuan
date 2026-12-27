<script setup lang="ts">
import { computed, h, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { NIcon, type MenuOption } from 'naive-ui'
import { useAuthStore } from '@/stores/auth'
import { tenantMenus, platformMenus, filterMenus, type MenuItem } from '@/config/menus'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const isPlatformSide = computed(() => route.path.startsWith('/platform'))

const menuItems = computed<MenuItem[]>(() => {
  if (auth.readOnly) return tenantMenus
  const base = auth.platform ? platformMenus : tenantMenus
  if (!auth.permissions || !auth.permissions.length) return base
  return filterMenus(base, auth.permissions)
})

function toOptions(items: MenuItem[]): MenuOption[] {
  return items.map((m) => {
    if (m.children) {
      return {
        type: 'group',
        label: m.label,
        key: m.key,
        children: m.children.map((c) => ({ label: c.label, key: c.key }))
      } as MenuOption
    }
    return { label: m.label, key: m.key } as MenuOption
  })
}

const options = computed(() => toOptions(menuItems.value))
const activeKey = computed(() => route.path)

const siderTitle = computed(() => {
  if (auth.readOnly) return (auth.schoolName || '学校门户') + ' · 只读查看'
  if (isPlatformSide.value) return '平台运营中心'
  return auth.schoolName || '校园综合服务平台'
})

const sideLabel = computed(() => (isPlatformSide.value && !auth.readOnly ? '平台运营端' : '学校后台'))

const userOptions = computed(() => {
  const list: any[] = []
  if (!auth.readOnly) list.push({ label: '个人中心', key: 'profile' })
  if (!auth.readOnly) list.push({ label: '修改密码', key: 'password' })
  list.push({ label: auth.readOnly ? '退出只读并重新登录' : '退出登录', key: 'logout' })
  return list
})

function onMenu(key: string) {
  if (key.startsWith('/')) router.push(key)
}

function onUserAction(key: string) {
  if (key === 'profile') router.push(isPlatformSide.value ? '/platform/profile' : '/tenant/profile')
  else if (key === 'password') router.push('/change-password')
  else if (key === 'logout') doLogout()
}

async function doLogout() {
  if (auth.readOnly) {
    await auth.exitReadOnly()
    router.replace('/platform/login')
    return
  }
  const wasPlatform = auth.platform
  await auth.logout()
  router.replace(wasPlatform ? '/platform/login' : '/tenant/login')
}

async function exitReadOnly() {
  await auth.exitReadOnly()
  router.replace('/platform/login')
}

onMounted(async () => {
  if (!auth.token) return
  try {
    await auth.fetchMe()
  } catch (e) {
    // 401 等异常由请求拦截器处理
  }
})
</script>

<template>
  <n-layout class="admin-root" :class="{ 'is-readonly': auth.readOnly }">
    <n-layout has-sider style="height: 100vh">
      <n-layout-sider
        bordered
        collapse-mode="width"
        :width="236"
        :collapsed-width="64"
        :collapsed="false"
        show-trigger="bar"
        :native-scrollbar="false"
        :inverted="isPlatformSide && !auth.readOnly"
        :style="isPlatformSide && !auth.readOnly ? 'background:#0F172A' : ''"
        class="admin-sider"
      >
        <div class="admin-logo" :style="isPlatformSide && !auth.readOnly ? 'color:#fff' : ''">
          <span class="mark" :style="auth.brandColor ? `background:${auth.brandColor}` : ''">校</span>
          <span :title="siderTitle">{{ siderTitle }}</span>
        </div>
        <div class="admin-menu">
          <n-menu
            :value="activeKey"
            :options="options"
            :inverted="isPlatformSide && !auth.readOnly"
            :default-expanded-keys="[]"
            @update:value="onMenu"
          />
        </div>
      </n-layout-sider>

      <n-layout class="admin-main">
        <div v-if="auth.readOnly" class="readonly-banner" role="status">
          <span>{{ auth.readonlyBanner || '当前为平台只读查看，不可操作' }}</span>
          <n-button size="tiny" type="warning" secondary @click="exitReadOnly">退出只读视图</n-button>
        </div>
        <div class="admin-header">
          <div class="crumb">{{ sideLabel }} / {{ route.meta.title || '' }}</div>
          <div class="right">
            <n-tag v-if="auth.readOnly" size="small" type="warning" round>只读模式</n-tag>
            <n-tag v-else-if="isPlatformSide" size="small" type="info" round>平台端</n-tag>
            <n-tag v-else size="small" type="success" round>学校端</n-tag>
            <n-dropdown :options="userOptions" trigger="click" @select="onUserAction">
              <n-button quaternary size="small">
                <span class="brand-dot" :style="{ background: auth.brandColor || '#1F6FEB' }"></span>
                {{ auth.displayName }}
                <span v-if="auth.user && auth.user.userType && auth.user.userType !== auth.displayName" class="muted" style="margin-left: 6px; font-size: 12px">{{ auth.user.userType }}</span>
              </n-button>
            </n-dropdown>
          </div>
        </div>
        <div class="admin-content">
          <div class="admin-content-inner">
            <router-view :key="route.fullPath" />
          </div>
        </div>
      </n-layout>
    </n-layout>
  </n-layout>
</template>
