<script setup lang="ts">
import { computed, h, reactive, ref } from 'vue'
import { NButton, NSpace, useDialog } from 'naive-ui'
import { http, toast } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import DataTable from '@/components/DataTable.vue'
import StatusTag from '@/components/StatusTag.vue'
import ImageUpload from '@/components/ImageUpload.vue'
import { fmtDate, fmtMoney, fmtTime, pageList } from '@/utils/format'

const auth = useAuthStore()
const dialog = useDialog()
const tab = ref<'bookings' | 'venues'>('bookings')
const venueTable = ref<any>(null)
const bookingTable = ref<any>(null)
const BOOKING_STATUS = ['待审核', '已预约', '使用中', '已完成', '已爽约', '已取消', '已驳回']

const venueShow = ref(false)
const slotShow = ref(false)
const saving = ref(false)
const target = ref<any>(null)
const venueForm = reactive<any>({ id: null, venueName: '', venueType: '体育馆', campusName: '主校区', capacity: 50, basePrice: 100, deposit: 0, openTime: '08:00', closeTime: '22:00', coverImage: '', description: '', status: '开放预约' })
const slotForm = reactive<any>({ startDate: null as number | null, endDate: null as number | null, startTime: '08:00', endTime: '22:00', durationMinutes: 60, price: 100, deposit: 0 })

function openVenue(row?: any) {
  Object.assign(venueForm, { id: null, venueName: '', venueType: '体育馆', campusName: '主校区', capacity: 50, basePrice: 100, deposit: 0, openTime: '08:00', closeTime: '22:00', coverImage: '', description: '', status: '开放预约' }, row || {})
  venueShow.value = true
}

async function saveVenue() {
  if (!venueForm.venueName.trim()) return toast('warning', '请填写场馆名称')
  saving.value = true
  try {
    await http.post('/tenant/venue/save', { ...venueForm })
    toast('success', '场馆已保存')
    venueShow.value = false
    venueTable.value && venueTable.value.load()
  } catch (e) {
  } finally {
    saving.value = false
  }
}

async function changeStatus(row: any, status: string) {
  try {
    await http.post(`/tenant/venue/${row.id}/status`, { status })
    toast('success', '场馆状态已更新为「' + status + '」')
    venueTable.value && venueTable.value.load()
  } catch (e) {}
}

function openSlots(row: any) {
  target.value = row
  const today = new Date(); const end = new Date(); end.setDate(end.getDate() + 6)
  Object.assign(slotForm, { startDate: today.getTime(), endDate: end.getTime(), startTime: row.openTime || '08:00', endTime: row.closeTime || '22:00', durationMinutes: 60, price: row.basePrice ?? 0, deposit: row.deposit ?? 0 })
  slotShow.value = true
}

function dstr(ts: number | null) {
  if (!ts) return null
  const d = new Date(ts); const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

async function doGenerate() {
  if (!slotForm.startDate || !slotForm.endDate) return toast('warning', '请选择放号起止日期')
  saving.value = true
  try {
    const res: any = await http.post(`/tenant/venue/${target.value.id}/generate-slots`, {
      startDate: dstr(slotForm.startDate), endDate: dstr(slotForm.endDate), startTime: slotForm.startTime, endTime: slotForm.endTime,
      durationMinutes: Number(slotForm.durationMinutes), price: slotForm.price, deposit: slotForm.deposit
    })
    toast('success', '已生成时段：' + (res && res.message ? res.message : '成功'))
    slotShow.value = false
  } catch (e) {
  } finally {
    saving.value = false
  }
}

async function reviewBooking(row: any, pass: boolean) {
  const run = async (reason: string) => {
    try {
      await http.post(`/tenant/venue/bookings/${row.id}/review`, { pass, reason })
      toast('success', pass ? '审核通过，已通知预约人' : '已驳回')
      bookingTable.value && bookingTable.value.load()
    } catch (e) {}
  }
  if (pass) return run('')
  dialog.warning({
    title: '驳回预约', content: '确认驳回该场馆预约？驳回后将释放时段并通知预约人。', positiveText: '确认驳回', negativeText: '取消',
    onPositiveClick: () => run('不符合场馆使用规定')
  })
}

async function bookingAction(row: any, type: string) {
  try {
    if (type === 'checkin') await http.post(`/tenant/venue/bookings/${row.id}/checkin`, {})
    else if (type === 'finish') await http.post(`/tenant/venue/bookings/${row.id}/finish`, {})
    else if (type === 'cancel') await http.post(`/tenant/venue/bookings/${row.id}/cancel`, { reason: '后台取消' })
    else if (type === 'no-show') await http.post(`/tenant/venue/bookings/${row.id}/no-show`, {})
    toast('success', '操作成功')
    bookingTable.value && bookingTable.value.load()
  } catch (e) {}
}

const venueColumns = computed(() => [
  { title: '场馆名称', key: 'venueName', minWidth: 150 },
  { title: '类型', key: 'venueType', width: 100 },
  { title: '校区', key: 'campusName', width: 100 },
  { title: '容量', key: 'capacity', width: 80, align: 'right' },
  { title: '基础价格', key: 'basePrice', width: 100, align: 'right', render: (r: any) => h('span', { class: 'num' }, '¥' + fmtMoney(r.basePrice)) },
  { title: '押金', key: 'deposit', width: 90, align: 'right', render: (r: any) => h('span', { class: 'num' }, '¥' + fmtMoney(r.deposit)) },
  { title: '开放时间', key: 'openTime', width: 120, render: (r: any) => h('span', { class: 'num' }, (r.openTime || '') + '–' + (r.closeTime || '')) },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  {
    title: '操作', key: 'ops', width: 250, fixed: 'right',
    render: (r: any) => h(NSpace, { size: 2, wrap: true }, () => [
      h(NButton, { size: 'tiny', quaternary: true, type: 'primary', onClick: () => openVenue(r) }, () => '编辑'),
      h(NButton, { size: 'tiny', quaternary: true, disabled: auth.readOnly || r.status === '开放预约', onClick: () => changeStatus(r, '开放预约') }, () => '开放预约'),
      h(NButton, { size: 'tiny', quaternary: true, disabled: auth.readOnly || r.status === '暂停开放', onClick: () => changeStatus(r, '暂停开放') }, () => '暂停开放'),
      h(NButton, { size: 'tiny', quaternary: true, disabled: auth.readOnly, onClick: () => openSlots(r) }, () => '按周放号')
    ])
  }
])

const bookingColumns = computed(() => [
  { title: '预约单号', key: 'bookingNo', width: 170, render: (r: any) => h('span', { class: 'num' }, r.bookingNo) },
  { title: '场馆', key: 'venueName', minWidth: 130 },
  { title: '预约人', key: 'userName', width: 100 },
  { title: '使用日期', key: 'slotDate', width: 110, render: (r: any) => h('span', { class: 'num' }, fmtDate(r.slotDate)) },
  { title: '时段', key: 'startTime', width: 130, render: (r: any) => h('span', { class: 'num' }, (r.startTime || '') + '–' + (r.endTime || '')) },
  { title: '金额', key: 'payableAmount', width: 90, align: 'right', render: (r: any) => h('span', { class: 'num' }, '¥' + fmtMoney(r.payableAmount ?? r.totalAmount ?? r.price)) },
  { title: '状态', key: 'status', width: 100, render: (r: any) => h(StatusTag, { text: r.status }) },
  { title: '提交时间', key: 'createdAt', width: 160, render: (r: any) => h('span', { class: 'num' }, fmtTime(r.createdAt)) },
  {
    title: '操作', key: 'ops', width: 250, fixed: 'right',
    render: (r: any) => {
      const btns: any[] = []
      if (r.status === '待审核') {
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'success', disabled: auth.readOnly, onClick: () => reviewBooking(r, true) }, () => '通过'))
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'error', disabled: auth.readOnly, onClick: () => reviewBooking(r, false) }, () => '驳回'))
      }
      if (r.status === '已预约') {
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'primary', disabled: auth.readOnly, onClick: () => bookingAction(r, 'checkin') }, () => '扫码核销'))
        btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'warning', disabled: auth.readOnly, onClick: () => bookingAction(r, 'no-show') }, () => '记爽约'))
      }
      if (r.status === '使用中') btns.push(h(NButton, { size: 'tiny', quaternary: true, type: 'success', disabled: auth.readOnly, onClick: () => bookingAction(r, 'finish') }, () => '结束使用'))
      if (['待审核', '已预约'].includes(r.status)) btns.push(h(NButton, { size: 'tiny', quaternary: true, disabled: auth.readOnly, onClick: () => bookingAction(r, 'cancel') }, () => '取消'))
      if (!btns.length) btns.push(h('span', { class: 'muted small' }, '—'))
      return h(NSpace, { size: 2, wrap: true }, () => btns)
    }
  }
])
</script>

<template>
  <div>
    <div class="page-head">
      <div>
        <h1>场馆预约</h1>
        <p>场馆维护、按周放号、预约审核、扫码核销、离场登记与爽约处理；同一时段并发预约只成功一个</p>
      </div>
    </div>
    <n-tabs v-model:value="tab" type="line" animated>
      <n-tab-pane name="bookings" tab="预约单">
        <DataTable ref="bookingTable" :key="'b'" :loader="(p: any) => http.get('/tenant/venue/bookings', p)" :columns="bookingColumns" :page-size="10">
          <template #filters="{ query }">
            <n-input v-model:value="query.keyword" placeholder="单号 / 场馆 / 预约人" clearable size="small" style="width: 200px" />
            <n-select v-model:value="query.status" :options="BOOKING_STATUS.map((s) => ({ label: s, value: s }))" placeholder="全部状态" clearable size="small" style="width: 130px" />
          </template>
        </DataTable>
      </n-tab-pane>
      <n-tab-pane name="venues" tab="场馆与放号">
        <DataTable ref="venueTable" :key="'v'" :loader="(p: any) => http.get('/tenant/venue/list', p)" :columns="venueColumns" :page-size="50" :params="{ size: 100 }">
          <template #toolbar>
            <span class="muted small">闭馆日不可放号；放号范围受系统参数「场馆放号提前天数」限制</span>
            <n-button size="small" type="primary" class="write-only" :disabled="auth.readOnly" @click="openVenue()">新建场馆</n-button>
          </template>
        </DataTable>
      </n-tab-pane>
    </n-tabs>

    <n-modal v-model:show="venueShow" preset="card" style="width: 720px; max-width: 96vw" :title="venueForm.id ? '编辑场馆' : '新建场馆'" :mask-closable="false">
      <n-form label-placement="top">
        <n-form-item label="场馆封面"><ImageUpload v-model:value="venueForm.coverImage" module="venue" :disabled="auth.readOnly" /></n-form-item>
        <div style="display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px">
          <n-form-item label="场馆名称" required><n-input v-model:value="venueForm.venueName" :maxlength="40" /></n-form-item>
          <n-form-item label="场馆类型"><n-select v-model:value="venueForm.venueType" :options="['体育馆', '篮球场', '足球场', '羽毛球馆', '乒乓球室', '报告厅', '会议室', '舞蹈房', '其他'].map((t) => ({ label: t, value: t }))" filterable tag /></n-form-item>
          <n-form-item label="所在校区"><n-input v-model:value="venueForm.campusName" :maxlength="30" /></n-form-item>
          <n-form-item label="可容纳人数" required><n-input-number v-model:value="venueForm.capacity" :min="1" :max="100000" style="width: 100%" /></n-form-item>
          <n-form-item label="基础价格（元/时段）" required><n-input-number v-model:value="venueForm.basePrice" :min="0" :precision="2" style="width: 100%" /></n-form-item>
          <n-form-item label="押金（元）"><n-input-number v-model:value="venueForm.deposit" :min="0" :precision="2" style="width: 100%" /></n-form-item>
          <n-form-item label="开放时间"><n-input v-model:value="venueForm.openTime" placeholder="08:00" /></n-form-item>
          <n-form-item label="闭馆时间"><n-input v-model:value="venueForm.closeTime" placeholder="22:00" /></n-form-item>
          <n-form-item label="状态"><n-select v-model:value="venueForm.status" :options="[{ label: '开放预约', value: '开放预约' }, { label: '暂停开放', value: '暂停开放' }, { label: '筹备中', value: '筹备中' }]" /></n-form-item>
        </div>
        <n-form-item label="场馆介绍"><n-input v-model:value="venueForm.description" type="textarea" :rows="2" :maxlength="500" /></n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="venueShow = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="saveVenue">保存场馆</n-button>
        </n-space>
      </template>
    </n-modal>

    <n-modal v-model:show="slotShow" preset="card" style="width: 620px; max-width: 96vw" :title="'按周放号 · ' + (target ? target.venueName : '')" :mask-closable="false">
      <n-form label-placement="top">
        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
          <n-form-item label="放号开始日期"><n-date-picker v-model:value="slotForm.startDate" type="date" style="width: 100%" /></n-form-item>
          <n-form-item label="放号结束日期"><n-date-picker v-model:value="slotForm.endDate" type="date" style="width: 100%" /></n-form-item>
          <n-form-item label="每日开始时间"><n-input v-model:value="slotForm.startTime" placeholder="08:00" /></n-form-item>
          <n-form-item label="每日结束时间"><n-input v-model:value="slotForm.endTime" placeholder="22:00" /></n-form-item>
          <n-form-item label="单时段时长（分钟）"><n-input-number v-model:value="slotForm.durationMinutes" :min="15" :max="480" :step="15" style="width: 100%" /></n-form-item>
          <n-form-item label="时段价格（元）"><n-input-number v-model:value="slotForm.price" :min="0" :precision="2" style="width: 100%" /></n-form-item>
        </div>
        <div class="form-hint">已存在的相同时段会自动跳过；闭馆日不会生成时段。</div>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="slotShow = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="auth.readOnly" @click="doGenerate">生成时段</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>
