// 表单草稿暂存：断网或退出页面后再次进入可恢复
export function saveDraft(key, data) {
  try {
    uni.setStorageSync('draft:' + key, JSON.stringify({ data, savedAt: Date.now() }))
  } catch (e) {}
}

export function loadDraft(key) {
  try {
    const raw = uni.getStorageSync('draft:' + key)
    if (!raw) return null
    return JSON.parse(raw)
  } catch (e) {
    return null
  }
}

export function clearDraft(key) {
  try {
    uni.removeStorageSync('draft:' + key)
  } catch (e) {}
}
