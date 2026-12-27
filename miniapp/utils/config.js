// 小程序运行配置
// 生产环境请在微信公众平台配置 request 合法域名（https），本地联调可在开发者工具中勾选“不校验合法域名”
const ENV = process.env.NODE_ENV || 'development'

export const BASE_URL = ENV === 'production'
  ? 'https://admin.quantaida.cloud/api'
  : 'http://127.0.0.1:8080/api'

export const CAPTCHA_SCOPE_FALLBACK = '0'

// 10 个角色工作台配置：菜单名称、业务入口与可执行动作均按角色隔离，无权限入口不显示
export const ROLE_WORKBENCH = {
  '学生': { title: '学生服务', entries: ['repair', 'venue', 'activity', 'lost', 'flea', 'errand', 'feedback'] },
  '教职工': { title: '教职工服务', entries: ['repair', 'venue', 'activity', 'lost', 'flea', 'errand', 'feedback'] },
  '校外访客': { title: '访客服务', entries: ['venue', 'lost', 'errand', 'feedback'] },
  '维修师傅': { title: '维修工作台', entries: ['repair-work', 'scan'] },
  '后勤管理员': { title: '后勤管理台', entries: ['repair-work', 'venue-work', 'feedback-work'] },
  '场馆管理员': { title: '场馆工作台', entries: ['venue-work', 'scan'] },
  '活动主办方': { title: '主办方工作台', entries: ['activity-work', 'scan'] },
  '跑腿接单员': { title: '接单员工作台', entries: ['errand-work', 'errand-hall'] },
  '平台运营': { title: '运营工作台', entries: ['lost-review', 'flea-review', 'feedback-work', 'venue-work'] },
  '学校领导': { title: '校领导看板', entries: ['dashboard', 'feedback-work'] },
  '学校管理员': { title: '学校管理台', entries: ['dashboard', 'repair-work', 'venue-work', 'activity-work', 'feedback-work'] }
}

export const ALL_ROLES = Object.keys(ROLE_WORKBENCH)
