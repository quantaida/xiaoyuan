<script setup lang="ts">
import '@wangeditor/editor/dist/css/style.css'
import { onBeforeUnmount, ref, shallowRef, watch } from 'vue'
import { Editor, Toolbar } from '@wangeditor/editor-for-vue'
import { http } from '@/api/http'

const props = defineProps({
  value: { type: String, default: '' },
  height: { type: String, default: '360px' },
  placeholder: { type: String, default: '请输入正文内容…' }
})
const emit = defineEmits(['update:value'])

const editorRef = shallowRef<any>(null)
const valueHtml = ref(props.value || '')

watch(
  () => props.value,
  (v) => {
    if ((v || '') !== valueHtml.value) valueHtml.value = v || ''
  }
)
watch(valueHtml, (v) => {
  emit('update:value', v)
})

const toolbarConfig = {
  excludeKeys: ['group-video', 'fullScreen', 'insertVideo', 'uploadVideo']
}

const editorConfig: any = {
  placeholder: props.placeholder,
  MENU_CONF: {
    uploadImage: {
      async customUpload(file: File, insertFn: (url: string, alt: string, href: string) => void) {
        const form = new FormData()
        form.append('file', file)
        form.append('module', 'cms')
        form.append('imageOnly', 'true')
        try {
          const res: any = await http.upload('/tenant/files/upload', form)
          if (res && res.url) insertFn(res.url, file.name, res.url)
        } catch (e) {
          // 错误提示由请求拦截器统一弹出
        }
      }
    }
  }
}

function onCreated(editor: any) {
  editorRef.value = editor
}

onBeforeUnmount(() => {
  const e = editorRef.value
  if (e) e.destroy()
})
</script>

<template>
  <div class="editor-wrap">
    <Toolbar class="editor-toolbar" :editor="editorRef" :default-config="toolbarConfig" mode="default" />
    <Editor
      v-model="valueHtml"
      class="editor-body"
      :style="{ height, overflowY: 'hidden' }"
      :default-config="editorConfig"
      mode="default"
      @on-created="onCreated"
    />
  </div>
</template>
