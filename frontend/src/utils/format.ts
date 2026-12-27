export function fmtTime(v: any): string {
  if (!v) return '—'
  return String(v).replace('T', ' ').slice(0, 19)
}

export function fmtDate(v: any): string {
  if (!v) return '—'
  return String(v).replace('T', ' ').slice(0, 10)
}

export function fmtMoney(v: any): string {
  if (v === null || v === undefined || v === '') return '—'
  const n = Number(v)
  return isNaN(n) ? String(v) : n.toFixed(2)
}

export function toBackendTime(ts: any): string | null {
  if (!ts) return null
  const d = new Date(ts)
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

export function toTs(v: any): number | null {
  if (!v) return null
  const t = new Date(String(v).replace(' ', 'T')).getTime()
  return isNaN(t) ? null : t
}

export function pageList(res: any): any[] {
  return Array.isArray(res) ? res : (res && (res.list || res.records || res.rows)) || []
}
