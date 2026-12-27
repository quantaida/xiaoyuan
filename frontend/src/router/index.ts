import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const routes: RouteRecordRaw[] = [
  { path: '/', redirect: '/tenant/login' },
  { path: '/tenant/login', component: () => import('@/views/LoginTenant.vue'), meta: { public: true, title: '学校登录' } },
  { path: '/platform/login', component: () => import('@/views/LoginPlatform.vue'), meta: { public: true, title: '平台登录' } },
  { path: '/forgot', component: () => import('@/views/ForgotPassword.vue'), meta: { public: true, title: '忘记密码' } },
  { path: '/change-password', component: () => import('@/views/ChangePassword.vue'), meta: { public: true, title: '修改密码' } },
  {
    path: '/tenant',
    component: () => import('@/layouts/AdminLayout.vue'),
    redirect: '/tenant/dashboard',
    children: [
      { path: 'dashboard', component: () => import('@/views/tenant/Dashboard.vue'), meta: { side: 'tenant', title: '工作台' } },
      { path: 'repairs', component: () => import('@/views/tenant/Repairs.vue'), meta: { side: 'tenant', title: '报修服务' } },
      { path: 'venues', component: () => import('@/views/tenant/Venues.vue'), meta: { side: 'tenant', title: '场馆预约' } },
      { path: 'activities', component: () => import('@/views/tenant/Activities.vue'), meta: { side: 'tenant', title: '活动报名' } },
      { path: 'lost', component: () => import('@/views/tenant/Lost.vue'), meta: { side: 'tenant', title: '失物招领' } },
      { path: 'flea', component: () => import('@/views/tenant/Flea.vue'), meta: { side: 'tenant', title: '校园闲置' } },
      { path: 'errand', component: () => import('@/views/tenant/Errand.vue'), meta: { side: 'tenant', title: '跑腿代办' } },
      { path: 'feedback', component: () => import('@/views/tenant/Feedback.vue'), meta: { side: 'tenant', title: '意见反馈' } },
      { path: 'settlement', component: () => import('@/views/tenant/Settlement.vue'), meta: { side: 'tenant', title: '评价与缴费' } },
      { path: 'cms/contents', component: () => import('@/views/tenant/CmsContents.vue'), meta: { side: 'tenant', title: '门户内容管理' } },
      { path: 'cms/categories', component: () => import('@/views/tenant/CmsCategories.vue'), meta: { side: 'tenant', title: '门户栏目管理' } },
      { path: 'cms/pages', component: () => import('@/views/tenant/CmsPages.vue'), meta: { side: 'tenant', title: '门户单页管理' } },
      { path: 'cms/banners', component: () => import('@/views/tenant/CmsBanners.vue'), meta: { side: 'tenant', title: '首页轮播' } },
      { path: 'cms/seo', component: () => import('@/views/tenant/CmsSeo.vue'), meta: { side: 'tenant', title: 'SEO 设置' } },
      { path: 'cms/leads', component: () => import('@/views/tenant/CmsLeads.vue'), meta: { side: 'tenant', title: '留言线索' } },
      { path: 'notices', component: () => import('@/views/tenant/Notices.vue'), meta: { side: 'tenant', title: '通知公告' } },
      { path: 'quality', component: () => import('@/views/tenant/Quality.vue'), meta: { side: 'tenant', title: '服务质量看板' } },
      { path: 'system/users', component: () => import('@/views/tenant/SystemUsers.vue'), meta: { side: 'tenant', title: '用户管理' } },
      { path: 'system/orgs', component: () => import('@/views/tenant/SystemOrgs.vue'), meta: { side: 'tenant', title: '组织单元' } },
      { path: 'system/roles', component: () => import('@/views/tenant/SystemRoles.vue'), meta: { side: 'tenant', title: '角色权限' } },
      { path: 'system/menus', component: () => import('@/views/tenant/SystemMenus.vue'), meta: { side: 'tenant', title: '菜单可视化' } },
      { path: 'system/params', component: () => import('@/views/tenant/SystemParams.vue'), meta: { side: 'tenant', title: '系统参数' } },
      { path: 'system/dicts', component: () => import('@/views/tenant/SystemDicts.vue'), meta: { side: 'tenant', title: '数据字典' } },
      { path: 'system/audits', component: () => import('@/views/tenant/SystemAudits.vue'), meta: { side: 'tenant', title: '审计日志' } },
      { path: 'system/login-logs', component: () => import('@/views/tenant/SystemLoginLogs.vue'), meta: { side: 'tenant', title: '登录日志' } },
      { path: 'system/storage', component: () => import('@/views/tenant/SystemStorage.vue'), meta: { side: 'tenant', title: '对象存储' } },
      { path: 'system/message', component: () => import('@/views/tenant/SystemMessage.vue'), meta: { side: 'tenant', title: '消息配置' } },
      { path: 'system/jobs', component: () => import('@/views/tenant/SystemJobs.vue'), meta: { side: 'tenant', title: '定时任务与导出' } },
      { path: 'profile', component: () => import('@/views/tenant/Profile.vue'), meta: { side: 'tenant', title: '个人中心' } }
    ]
  },
  {
    path: '/platform',
    component: () => import('@/layouts/AdminLayout.vue'),
    redirect: '/platform/dashboard',
    children: [
      { path: 'dashboard', component: () => import('@/views/platform/Dashboard.vue'), meta: { side: 'platform', title: '平台工作台' } },
      { path: 'tenants', component: () => import('@/views/platform/Tenants.vue'), meta: { side: 'platform', title: '学校管理' } },
      { path: 'tenants/:id', component: () => import('@/views/platform/TenantDetail.vue'), meta: { side: 'platform', title: '学校详情' } },
      { path: 'plans', component: () => import('@/views/platform/Plans.vue'), meta: { side: 'platform', title: '套餐与配额' } },
      { path: 'bills', component: () => import('@/views/platform/Bills.vue'), meta: { side: 'platform', title: '账单管理' } },
      { path: 'params', component: () => import('@/views/platform/Params.vue'), meta: { side: 'platform', title: '平台参数' } },
      { path: 'audits', component: () => import('@/views/platform/Audits.vue'), meta: { side: 'platform', title: '平台审计' } },
      { path: 'accounts', component: () => import('@/views/platform/Accounts.vue'), meta: { side: 'platform', title: '账号与角色' } },
      { path: 'notices', component: () => import('@/views/platform/Notices.vue'), meta: { side: 'platform', title: '平台公告' } },
      { path: 'domains', component: () => import('@/views/platform/Domains.vue'), meta: { side: 'platform', title: '域名与门户配置' } },
      { path: 'profile', component: () => import('@/views/tenant/Profile.vue'), meta: { side: 'platform', title: '个人中心' } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/tenant/login' }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  const side = to.meta.side as string | undefined
  if (to.meta.public) {
    if (to.path === '/tenant/login' && auth.isLogged && !auth.platform && !auth.mustChangePwd && !auth.readOnly) return '/tenant/dashboard'
    if (to.path === '/platform/login' && auth.isLogged && auth.platform && !auth.readOnly && !auth.mustChangePwd) return '/platform/dashboard'
    return true
  }
  if (!auth.isLogged) return side === 'platform' ? '/platform/login' : '/tenant/login'
  if (auth.mustChangePwd && to.path !== '/change-password') return '/change-password'
  if (side === 'platform' && !auth.platform) return '/tenant/dashboard'
  if (side === 'tenant' && auth.platform && !auth.readOnly) return '/platform/dashboard'
  if (side === 'platform' && auth.readOnly) return '/tenant/dashboard'
  return true
})

export default router
