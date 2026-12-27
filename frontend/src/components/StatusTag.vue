<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps({ text: { type: [String, Number], default: '' } })

const POSITIVE = ['已完成', '已通过', '已发布', '已回复', '已回访', '已核销', '已送达', '已认领', '已转化', '正常', '成功', '已支付', '已展示', '已启用', '已结束', '已取件', '已选中']
const WARNING = ['待审核', '待确认', '待验收', '待派单', '待受理', '待跟进', '待支付', '待评价', '试用', '即将到期', '待料', '待回访', '待审核发布']
const INFO = ['待接单', '待处理', '待回复', '待审核发布', '待受理', '待派单', '待验收', '待确认', '待评价', '待支付', '待跟进', '待审核', '待回访', '待料']
const PRIMARY = ['维修中', '进行中', '处理中', '使用中', '已派单', '已接单', '已预约', '已取件', '报名中', '已联系', '已通知', '已提交']
const DANGER = ['已驳回', '已爽约', '已关闭', '已取消', '失败', '逾期', '欠费', '停用', '已过期', '无效', '已下线', '已超时', '违规', '已冻结', '退回', '驳回']

const cls = computed(() => {
  const t = String(props.text || '')
  if (!t) return 'is-default'
  if (t.includes('驳回') || t.includes('取消') || t.includes('失败') || t.includes('逾期') || t.includes('欠费') || t.includes('停用') || t.includes('过期') || t.includes('下线') || t.includes('无效') || t.includes('爽约') || t.includes('关闭')) return 'is-danger'
  if (t.includes('待') || t.includes('审核') || t.includes('试用') || t.includes('即将')) return 'is-warning'
  if (t.includes('完成') || t.includes('通过') || t.includes('发布') || t.includes('成功') || t.includes('正常') || t.includes('已回复') || t.includes('已回访') || t.includes('已支付') || t.includes('已核销') || t.includes('已送达') || t.includes('已认领') || t.includes('已转化') || t.includes('已结束') || t.includes('已展示') || t.includes('启用')) return 'is-success'
  if (t.includes('中') || t.includes('已派单') || t.includes('已接单') || t.includes('已预约') || t.includes('已取件') || t.includes('已联系') || t.includes('报名中')) return 'is-primary'
  if (DANGER.includes(t)) return 'is-danger'
  if (WARNING.includes(t)) return 'is-warning'
  if (INFO.includes(t)) return 'is-info'
  if (POSITIVE.includes(t)) return 'is-success'
  if (PRIMARY.includes(t)) return 'is-primary'
  return 'is-default'
})
</script>

<template>
  <span class="status-pill" :class="cls"><i></i>{{ text === '' || text === null || text === undefined ? '—' : text }}</span>
</template>
