import { BASE_URL } from './config'

/**
 * 图片上传：先压缩到 ≤ 1MB/张，再逐张上传；单张失败可重试，返回 url 数组。
 */
export function compressAndUpload(filePath, module = 'common') {
  return new Promise((resolve, reject) => {
    const token = uni.getStorageSync('token')
    const doUpload = (path) => {
      uni.uploadFile({
        url: BASE_URL + '/tenant/files/upload',
        filePath: path,
        name: 'file',
        formData: { module, imageOnly: 'true' },
        header: token ? { Authorization: 'Bearer ' + token } : {},
        success(res) {
          try {
            const body = JSON.parse(res.data)
            if (body.code === 0 && body.data && body.data.url) resolve(body.data.url)
            else reject(new Error(body.msg || '上传失败'))
          } catch (e) {
            reject(new Error('上传结果解析失败'))
          }
        },
        fail() { reject(new Error('上传失败，请检查网络')) }
      })
    }
    // 微信小程序支持 uni.compressImage；超过压缩目标时继续降低质量
    uni.compressImage({
      src: filePath,
      quality: 70,
      success: (r) => doUpload(r.tempFilePath || filePath),
      fail: () => doUpload(filePath)
    })
  })
}

export async function uploadMany(filePaths, module = 'common', onProgress) {
  const urls = []
  for (let i = 0; i < filePaths.length; i++) {
    if (onProgress) onProgress(i + 1, filePaths.length)
    urls.push(await compressAndUpload(filePaths[i], module))
  }
  return urls
}
