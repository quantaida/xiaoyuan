import { defineStore } from 'pinia'
import { http } from '@/api/http'

const KEY = 'campus_auth'

function load(): any {
  try {
    return JSON.parse(localStorage.getItem(KEY) || 'null') || {}
  } catch (e) {
    return {}
  }
}

export const useAuthStore = defineStore('auth', {
  state: () => {
    const s = load()
    return {
      token: s.token || '',
      platform: !!s.platform,
      readOnly: !!s.readOnly,
      mustChangePwd: !!s.mustChangePwd,
      tenantId: s.tenantId ?? null,
      schoolName: s.schoolName || '',
      brandColor: s.brandColor || '',
      user: s.user || null,
      roles: s.roles || [],
      permissions: s.permissions || [],
      readonlyBanner: s.readonlyBanner || '',
      readonlyTenantId: s.readonlyTenantId ?? null
    }
  },
  getters: {
    isLogged: (s) => !!s.token,
    displayName: (s) => (s.user && (s.user.realName || s.user.username)) || '未登录'
  },
  actions: {
    persist() {
      const data = {
        token: this.token, platform: this.platform, readOnly: this.readOnly, mustChangePwd: this.mustChangePwd,
        tenantId: this.tenantId, schoolName: this.schoolName, brandColor: this.brandColor, user: this.user,
        roles: this.roles, permissions: this.permissions, readonlyBanner: this.readonlyBanner, readonlyTenantId: this.readonlyTenantId
      }
      localStorage.setItem(KEY, JSON.stringify(data))
    },
    applyMe(me: any) {
      if (me.user) this.user = me.user
      this.mustChangePwd = !!me.mustChangePwd
      this.roles = me.roles || []
      this.permissions = me.permissions || []
      this.platform = !!me.platform
      this.readOnly = !!me.readOnly
      if (me.tenantId !== undefined && me.tenantId !== null) this.tenantId = me.tenantId
      this.persist()
    },
    async loginTenant(payload: any) {
      const d = await http.post('/auth/tenant/login', payload)
      this.token = d.token
      this.platform = false
      this.readOnly = false
      this.mustChangePwd = !!d.mustChangePwd
      this.user = d.user
      this.tenantId = payload.tenantId
      this.schoolName = payload.schoolName || ''
      this.brandColor = payload.brandColor || ''
      this.readonlyBanner = ''
      this.readonlyTenantId = null
      this.persist()
      return d
    },
    async loginPlatform(payload: any) {
      const d = await http.post('/auth/platform/login', payload)
      this.token = d.token
      this.platform = true
      this.readOnly = false
      this.mustChangePwd = !!d.mustChangePwd
      this.user = d.user
      this.tenantId = 0
      this.schoolName = '平台运营中心'
      this.brandColor = ''
      this.readonlyBanner = ''
      this.readonlyTenantId = null
      this.persist()
      return d
    },
    async fetchMe() {
      const me = await http.get('/auth/me')
      this.applyMe(me)
      return me
    },
    async changePassword(payload: any) {
      return http.post('/auth/change-password', payload)
    },
    async enterReadOnly(tenantId: number, tenantName?: string) {
      const d = await http.post(`/platform/tenants/${tenantId}/readonly`, {})
      this.token = d.token
      this.readOnly = true
      this.mustChangePwd = false
      this.platform = true
      this.tenantId = d.tenantId
      this.readonlyTenantId = d.tenantId
      this.readonlyBanner = d.banner || '当前为平台只读查看，不可操作'
      this.schoolName = tenantName || d.tenantName || ''
      this.persist()
      return d
    },
    async exitReadOnly() {
      try {
        await http.post('/platform/view/exit', {})
      } catch (e) {
        // 退出后只读令牌即失效，忽略异常直接回登录页
      }
      this.clear()
    },
    async logout() {
      try {
        await http.post('/auth/logout', {})
      } catch (e) {
        // 忽略退出异常
      }
      this.clear()
    },
    clear() {
      localStorage.removeItem(KEY)
      this.token = ''
      this.user = null
      this.roles = []
      this.permissions = []
      this.platform = false
      this.readOnly = false
      this.mustChangePwd = false
      this.tenantId = null
      this.schoolName = ''
      this.brandColor = ''
      this.readonlyBanner = ''
      this.readonlyTenantId = null
    }
  }
})
