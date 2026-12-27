export interface MenuItem {
  label: string
  key: string
  perm?: string
  children?: MenuItem[]
}

/** 学校后台菜单（PC 端；与后端 sys_menu 权限码对应，仅用于前端可见性过滤） */
export const tenantMenus: MenuItem[] = [
  { label: '工作台', key: '/tenant/dashboard', perm: 'dashboard:view' },
  {
    label: '校园服务', key: 'g-service', children: [
      { label: '报修服务', key: '/tenant/repairs', perm: 'repair:view' },
      { label: '场馆预约', key: '/tenant/venues', perm: 'venue:view' },
      { label: '活动报名', key: '/tenant/activities', perm: 'activity:view' },
      { label: '失物招领', key: '/tenant/lost', perm: 'lost:view' },
      { label: '校园闲置', key: '/tenant/flea', perm: 'flea:view' },
      { label: '跑腿代办', key: '/tenant/errand', perm: 'errand:view' },
      { label: '意见反馈', key: '/tenant/feedback', perm: 'feedback:view' },
      { label: '评价与缴费', key: '/tenant/settlement', perm: 'payment:view' }
    ]
  },
  {
    label: '门户内容', key: 'g-cms', children: [
      { label: '内容管理', key: '/tenant/cms/contents', perm: 'cms:manage' },
      { label: '栏目管理', key: '/tenant/cms/categories', perm: 'cms:manage' },
      { label: '单页管理', key: '/tenant/cms/pages', perm: 'cms:manage' },
      { label: '首页轮播', key: '/tenant/cms/banners', perm: 'cms:manage' },
      { label: 'SEO 设置', key: '/tenant/cms/seo', perm: 'cms:manage' },
      { label: '留言线索', key: '/tenant/cms/leads', perm: 'cms:manage' }
    ]
  },
  {
    label: '运营分析', key: 'g-ops', children: [
      { label: '服务质量看板', key: '/tenant/quality', perm: 'dashboard:view' },
      { label: '通知公告', key: '/tenant/notices', perm: 'notice:manage' }
    ]
  },
  {
    label: '系统配置', key: 'g-system', children: [
      { label: '用户管理', key: '/tenant/system/users', perm: 'system:user:manage' },
      { label: '组织单元', key: '/tenant/system/orgs' },
      { label: '角色权限', key: '/tenant/system/roles', perm: 'system:role:manage' },
      { label: '菜单可视化', key: '/tenant/system/menus', perm: 'system:menu:manage' },
      { label: '系统参数', key: '/tenant/system/params', perm: 'system:param:manage' },
      { label: '数据字典', key: '/tenant/system/dicts', perm: 'system:dict:manage' },
      { label: '审计日志', key: '/tenant/system/audits', perm: 'system:audit:view' },
      { label: '登录日志', key: '/tenant/system/login-logs', perm: 'system:audit:view' },
      { label: '对象存储', key: '/tenant/system/storage', perm: 'system:storage:manage' },
      { label: '消息配置', key: '/tenant/system/message', perm: 'system:message:manage' },
      { label: '定时任务与导出', key: '/tenant/system/jobs', perm: 'system:job:view' }
    ]
  },
  { label: '个人中心', key: '/tenant/profile' }
]

/** 平台运营端菜单 */
export const platformMenus: MenuItem[] = [
  { label: '平台工作台', key: '/platform/dashboard', perm: 'platform:dashboard' },
  { label: '学校管理', key: '/platform/tenants', perm: 'platform:tenant:view' },
  { label: '套餐与配额', key: '/platform/plans', perm: 'platform:plan:view' },
  { label: '账单管理', key: '/platform/bills', perm: 'platform:bill:view' },
  { label: '平台参数', key: '/platform/params', perm: 'platform:param:view' },
  { label: '平台审计', key: '/platform/audits', perm: 'platform:audit:view' },
  { label: '账号与角色', key: '/platform/accounts', perm: 'platform:account:manage' },
  { label: '平台公告', key: '/platform/notices', perm: 'platform:notice:manage' },
  { label: '域名与门户', key: '/platform/domains', perm: 'platform:tenant:view' },
  { label: '个人中心', key: '/platform/profile' }
]

/** 依据当前账号权限过滤菜单（无权限码的菜单始终显示） */
export function filterMenus(menus: MenuItem[], permissions: string[]): MenuItem[] {
  const ok = (perm?: string) => !perm || permissions.includes(perm)
  const out: MenuItem[] = []
  for (const m of menus) {
    if (m.children) {
      const kids = m.children.filter((c) => ok(c.perm))
      if (kids.length) out.push({ ...m, children: kids })
    } else if (ok(m.perm)) {
      out.push(m)
    }
  }
  return out
}
