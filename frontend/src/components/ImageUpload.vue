<script setup lang="ts">
import { ref } from 'vue'
import { http } from '@/api/http'

const props = defineProps({
  value: { type: String, default: '' },
  module: { type: String, default: 'common' },
  tip: { type: String, default: '支持 jpg/png/webp，单张不超过 10MB' },
  disabled: { type: Boolean, default: false }
})
const emit = defineEmits(['update:value'])

const inputRef = ref<HTMLInputElement | null>(null)
const uploading = ref(false)

function pick() {
  inputRef.value && inputRef.value.click()
}

async function onChange(e: Event) {
  const file = (e.target as HTMLInputElement).files && (e.target as HTMLInputElement).files![0]
  if (!file) return
  uploading.value = true
  try {
    const form = new FormData()
    form.append('file', file)
    form.append('module', props.module)
    form.append('imageOnly', 'true')
    const res: any = await http.upload('/tenant/files/upload', form)
    emit('update:value', res.url || '')
  } catch (err) {
    // 错误提示由请求拦截器统一处理
  } finally {
    uploading.value = false
    if (inputRef.value) inputRef.value.value = ''
  }
}
</script>

<template>
  <div class="upload-cover">
    <img v-if="value" :src="value" alt="已上传图片">
    <div v-else class="muted small" style="width: 132px; height: 74px; border: 1px dashed var(--n-4); border-radius: 6px; display: flex; align-items: center; justify-content: center">暂无图片</div>
    <div>
      <n-space :size="8" align="center">
        <n-button size="small" :loading="uploading" :disabled="disabled" @click="pick">{{ uploading ? '上传中…' : '上传图片' }}</n-button>
        <n-button v-if="value" size="small" quaternary :disabled="disabled" @click="emit('update:value', '')">移除</n-button>
      </n-space>
      <div class="form-hint">{{ tip }}</div>
    </div>
    <input ref="inputRef" type="file" accept="image/*" style="display: none" @change="onChange">
  </div>
</template>
