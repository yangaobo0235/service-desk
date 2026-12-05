<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import {
  ElAlert,
  ElButton,
  ElInput,
  ElInputNumber,
  ElSelect,
  ElOption,
} from 'element-plus'
import {
  addSlot,
  changeSlot,
  listSlots,
  querySlot,
  updateSlot,
  type OnsiteSlot,
  type SlotInput,
} from '../../api/onsite/onsiteApi'
import { listOrganizations } from '../../api/administration/identityApi'
import type { Organization } from '../../api/administration/types'
import { useAuthStore } from '../../stores/authStore'
import { useOperation } from '../../composables/useOperation'

/** 时段发布前人工核对出勤，发布后容量与窗口冻结。 @author yangaobo */
const auth = useAuthStore()
const { run, busy, error, signal } = useOperation()
const rows = ref<OnsiteSlot[]>([]),
  pageNum = ref(1),
  total = ref('0')
const emptySlot: SlotInput = {
  serviceAreaCode: '',
  schoolId: '',
  endsAt: '',
  startsAt: '',
  bookingOpensAt: '',
  bookingClosesAt: '',
  capacity: 1,
}
const form = reactive({ ...emptySlot })
const editor = ref<HTMLDetailsElement | null>(null)
function resetEditor() {
  editing.value = null
  Object.assign(form, emptySlot)
  if (editor.value) editor.value.open = false
}
const editing = ref<OnsiteSlot | null>(null)
const schools = ref<Organization[]>([])
const orgPage = ref(0)
const moreSchools = ref(true)
const timeFields = {
  startsAt: '到访开始',
  endsAt: '到访结束',
  bookingOpensAt: '开放申请',
  bookingClosesAt: '申请截止',
} as const
const statusLabels = { DRAFT: '草稿', PUBLISHED: '已发布', CLOSED: '已关闭' }
/** 浏览器使用学校所在时区填写日期与时间，接口接收带时区的时间。 */
function campusTime(value: string) {
  return new Date(new Date(value).getTime() + 8 * 3600000)
    .toISOString()
    .slice(0, 23)
}
async function loadSchools() {
  const page = await listOrganizations(
    orgPage.value + 1,
    '',
    await auth.token(),
    signal,
  )
  if (signal.aborted) return
  schools.value.push(
    ...page.records.filter((row) => row.organizationType === 'CUSTOMER'),
  )
  orgPage.value = page.pageNum
  moreSchools.value = BigInt(page.pageNum * 100) < BigInt(page.total)
}
function edit(row: OnsiteSlot) {
  void run(async () => {
    const current = await querySlot(row.id, await auth.token(), signal)
    if (current.status !== 'DRAFT') throw new Error('时段已发布，请刷新')
    if (editor.value) editor.value.open = true
    editing.value = current
    Object.assign(form, {
      serviceAreaCode: current.serviceAreaCode,
      schoolId: current.schoolId,
      endsAt: campusTime(current.endsAt),
      startsAt: campusTime(current.startsAt),
      bookingOpensAt: campusTime(current.bookingOpensAt),
      bookingClosesAt: campusTime(current.bookingClosesAt),
      capacity: current.capacity,
    })
  })
}
async function load() {
  const value = await listSlots(pageNum.value, await auth.token(), signal)
  rows.value = value.records
  total.value = value.total
}
function create() {
  void run(async () => {
    const payload = { ...form }
    for (const field of Object.keys(
      timeFields,
    ) as (keyof typeof timeFields)[]) {
      const original = editing.value?.[field]
      payload[field] =
        original && campusTime(original) === campusTime(form[field] + '+08:00')
          ? original
          : form[field] + '+08:00'
    }
    if (editing.value)
      await updateSlot(
        {
          ...payload,
          id: editing.value.id,
          rowVersion: editing.value.rowVersion,
        },
        await auth.token(),
      )
    else await addSlot(payload, await auth.token())
    resetEditor()
    await load()
  })
}
function change(value: OnsiteSlot) {
  void run(async () => {
    await changeSlot(
      value.status === 'DRAFT' ? 'publish' : 'close',
      value,
      await auth.token(),
    )
    await load()
  })
}
onMounted(() => {
  void run(async () => {
    await Promise.all([load(), loadSchools()])
  })
})

function pageNumPrevious() {
  pageNum.value--
  void run(load)
}
function pageNumNext() {
  pageNum.value++
  void run(load)
}
</script>

<template>
  <main class="page">
    <h1>现场服务时段</h1>
    <ElAlert v-if="error" :title="error" type="error" :closable="false" />
    <p>按北京时间安排到访时段，发布后师生可在开放时间内预约。</p>
    <details ref="editor" class="panel">
      <summary>{{ editing ? '编辑草稿时段' : '新增现场服务时段' }}</summary>
      <form @submit.prevent="create">
        <label
          >学校<ElSelect
            v-model="form.schoolId"
            filterable
            placeholder="选择学校"
            ><ElOption
              v-for="school in schools"
              :key="school.id"
              :value="school.id"
              :label="school.organizationName"
              :disabled="school.status !== 'ACTIVE'" /></ElSelect
        ></label>
        <ElButton
          v-if="moreSchools"
          text
          :disabled="busy"
          @click="run(loadSchools)"
          >更多学校</ElButton
        >
        <label
          >区域代码<ElInput
            v-model="form.serviceAreaCode"
            required
            maxlength="32"
        /></label>
        <label v-for="(label, field) in timeFields" :key="field"
          >{{ label
          }}<ElInput
            v-model="form[field]"
            type="datetime-local"
            step="0.001"
            required
        /></label>
        <label
          >已核对容量<ElInputNumber
            v-model="form.capacity"
            :min="1"
            :max="1000"
        /></label>
        <ElButton
          native-type="submit"
          :loading="busy"
          :disabled="!form.schoolId"
          >{{ editing ? '保存草稿修改' : '建立草稿时段' }}</ElButton
        >
        <ElButton v-if="editing" :disabled="busy" @click="resetEditor"
          >取消编辑</ElButton
        >
      </form>
    </details>
    <ul class="panel">
      <li v-for="row in rows" :key="row.id">
        {{
          schools.find((school) => school.id === row.schoolId)
            ?.organizationName ?? row.schoolId
        }}
        · {{ row.serviceAreaCode }} ·
        {{
          new Date(row.startsAt).toLocaleString('zh-CN', {
            timeZone: 'Asia/Shanghai',
          })
        }}
        · {{ statusLabels[row.status] }} · 占用 {{ row.reservedCount }}/{{
          row.capacity
        }}
        <ElButton
          v-if="row.status === 'DRAFT'"
          :disabled="busy"
          @click="edit(row)"
          >编辑草稿</ElButton
        >
        <ElButton
          v-if="row.status !== 'CLOSED'"
          :disabled="busy"
          @click="change(row)"
          >{{
            row.status === 'DRAFT' ? '确认出勤并发布' : '关停新申请'
          }}</ElButton
        >
      </li>
    </ul>
    <ElButton :disabled="pageNum === 1 || busy" @click="pageNumPrevious"
      >上一页</ElButton
    >
    <ElButton
      :disabled="BigInt(pageNum * 10) >= BigInt(total) || busy"
      @click="pageNumNext"
      >下一页</ElButton
    >
  </main>
</template>
