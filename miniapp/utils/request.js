import { BASE_URL } from './config'

function toLogin() {
  uni.removeStorageSync('token')
  uni.removeStorageSync('user')
  const pages = getCurrentPages()
  const current = pages.length ? pages[pages.length - 1].route : ''
  if (current !== 'pages/login/login') {
    uni.reLaunch({ url: '/pages/login/login' })
  }
}

/**
 * 统一请求：自动携带 Bearer 令牌；code=0 返回 data；401 清理登录态并跳转登录页。
 */
export function request(options) {
  const { url, method = 'GET', data, silent = false } = options
  return new Promise((resolve, reject) => {
    const token = uni.getStorageSync('token')
    uni.request({
      url: BASE_URL + url,
      method,
      data,
      header: {
        'Content-Type': 'application/json; charset=utf-8',
        ...(token ? { Authorization: 'Bearer ' + token } : {})
      },
      success(res) {
        const body = res.data || {}
        if (res.statusCode === 401) {
          if (!silent) uni.showToast({ title: body.msg || '请先登录', icon: 'none' })
          toLogin()
          reject(new Error(body.msg || '未登录'))
          return
        }
        if (body.code === 0) {
          resolve(body.data)
        } else {
          if (!silent) uni.showToast({ title: body.msg || '操作未成功', icon: 'none' })
          reject(new Error(body.msg || '操作未成功'))
        }
      },
      fail(err) {
        if (!silent) uni.showToast({ title: '网络异常，请检查网络后重试', icon: 'none' })
        reject(err)
      }
    })
  })
}

export const api = {
  get: (url, data, opts = {}) => request({ url, method: 'GET', data, ...opts }),
  post: (url, data, opts = {}) => request({ url, method: 'POST', data, ...opts }),
  put: (url, data, opts = {}) => request({ url, method: 'PUT', data, ...opts }),
  del: (url, data, opts = {}) => request({ url, method: 'DELETE', data, ...opts })
}

export function requireLogin() {
  if (!uni.getStorageSync('token')) {
    uni.reLaunch({ url: '/pages/login/login' })
    return false
  }
  return true
}
