import axios from 'axios'

const service = axios.create({ baseURL: '/api', timeout: 30000 })

export function toast(type: 'error' | 'success' | 'warning' | 'info', text: string) {
  window.dispatchEvent(new CustomEvent('campus-toast', { detail: { type, text } }))
}

function currentToken(): string {
  try {
    const raw = localStorage.getItem('campus_auth')
    return raw ? JSON.parse(raw).token || '' : ''
  } catch (e) {
    return ''
  }
}

service.interceptors.request.use((cfg) => {
  const t = currentToken()
  if (t) cfg.headers.Authorization = 'Bearer ' + t
  return cfg
})

service.interceptors.response.use(
  (resp) => {
    const r = resp.data
    if (r && typeof r === 'object' && 'code' in r) {
      if (r.code === 0) return r.data
      toast('error', r.msg || '操作未成功，请稍后重试')
      return Promise.reject(new Error(r.msg || '操作未成功'))
    }
    return r
  },
  (err) => {
    const resp = err.response
    const data = resp && resp.data
    const onLogin = location.pathname.endsWith('/login') || location.pathname.endsWith('/forgot')
    const msg = (data && data.msg) || (err.code === 'ECONNABORTED' ? '请求超时，请稍后重试' : '网络异常，请检查网络后重试')
    if (resp && resp.status === 401) {
      if (onLogin) {
        toast('error', msg)
      } else {
        localStorage.removeItem('campus_auth')
        location.href = location.pathname.startsWith('/platform') ? '/platform/login' : '/tenant/login'
      }
    } else {
      toast('error', msg)
    }
    return Promise.reject(new Error(msg))
  }
)

export const http = {
  get: <T = any>(url: string, params?: any) => service.get(url, { params }) as unknown as Promise<T>,
  post: <T = any>(url: string, data?: any) => service.post(url, data ?? {}) as unknown as Promise<T>,
  put: <T = any>(url: string, data?: any) => service.put(url, data ?? {}) as unknown as Promise<T>,
  del: <T = any>(url: string) => service.delete(url) as unknown as Promise<T>,
  upload: <T = any>(url: string, form: FormData) =>
    service.post(url, form, { headers: { 'Content-Type': 'multipart/form-data' } }) as unknown as Promise<T>
}

export default service
