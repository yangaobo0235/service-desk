<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElButton, ElInput, ElOption, ElSelect } from 'element-plus'
import {
  listSpaces,
  saveSpace,
  listServiceEvents,
  type Space,
  type ServiceEvent,
} from '../../api/administration/supportApi'
import { newRequestId } from '../../api/http'
import { useOperation } from '../../composables/useOperation'
import { useAuthStore } from '../../stores/authStore'

/** 教学场所的学校范围、停用状态与每次管理写入都由服务端核验。 */
const auth = useAuthStore()
const { run, busy, signal, error } = useOperation()
const schoolId = ref(auth.user?.customerIds[0] ?? '')
const rows = ref<Space[]>([]),
  selected = ref<Space | null>(null)
const history = ref<ServiceEvent[]>([]),
  historyTotal = ref('0'),
  historyPage = ref(1)
const page = ref(1),
  total = ref('0')
const blank = () => ({
  roomCode: '',
  roomKind: 'MULTIMEDIA_CLASSROOM',
  campusName: '',
  buildingName: '',
  roomLabel: '',
  serviceAreaCode: '',
  reason: '',
})
const form = ref(blank()),
  key = ref(newRequestId())
async function load() {
  if (!schoolId.value) {
    rows.value = []
    total.value = '0'
    return
  }
  const result = await listSpaces(
    schoolId.value,
    page.value,
    await auth.token(),
    signal,
  )
  rows.value = result.records
  total.value = result.total
}
function edit(row: Space | null) {
  selected.value = row
  form.value = row
    ? {
        roomCode: row.roomCode,
        roomKind: row.roomKind,
        campusName: row.campusName,
        buildingName: row.buildingName,
        roomLabel: row.roomLabel,
        serviceAreaCode: row.serviceAreaCode,
        reason: '',
      }
    : blank()
  key.value = newRequestId()
  history.value = []
  historyPage.value = 1
  historyTotal.value = '0'
}
function write(retire: boolean) {
  void run(async () => {
    const current = selected.value
    const version = current
      ? { id: current.id, rowVersion: current.rowVersion }
      : {}
    const payload = retire
      ? { reason: form.value.reason }
      : { ...form.value, schoolId: schoolId.value }
    await saveSpace(
      retire ? 'retire' : current ? 'update' : 'add',
      { ...version, ...payload, clientActionId: key.value },
      await auth.token(),
    )
    edit(null)
    await load()
  })
}
function events(next: number) {
  void run(async () => {
    if (!selected.value) return
    const result = await listServiceEvents(
      'teaching-space',
      selected.value.id,
      next,
      await auth.token(),
      signal,
    )
    history.value = result.records
    historyTotal.value = result.total
    historyPage.value = next
  })
}
function navigate(next: number) {
  page.value = next
  void run(load)
}
function schoolChanged() {
  edit(null)
  navigate(1)
}
onMounted(() => void run(load))
</script>
<template>
  <section class="card">
    <h2>教学场所</h2>
    <p v-if="error" role="alert">{{ error }}</p>
    <label
      >所属学校<ElSelect v-model="schoolId" @change="schoolChanged"
        ><ElOption
          v-for="id in auth.user?.customerIds"
          :key="id"
          :value="id"
          :label="id" /></ElSelect
    ></label>
    <table>
      <thead>
        <tr>
          <th>场所</th>
          <th>场所编号</th>
          <th>状态</th>
          <th>操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.id">
          <td>{{ row.buildingName }} {{ row.roomLabel }}</td>
          <td>{{ row.roomCode }}</td>
          <td>{{ row.status === 'ACTIVE' ? '启用' : '停用' }}</td>
          <td>
            <ElButton :disabled="busy" @click="edit(row)">查看与维护</ElButton>
          </td>
        </tr>
      </tbody>
    </table>
    <ElButton :disabled="busy || page === 1" @click="navigate(page - 1)"
      >上一页</ElButton
    >
    <ElButton
      :disabled="busy || BigInt(page * 20) >= BigInt(total)"
      @click="navigate(page + 1)"
      >下一页</ElButton
    >
    <form class="form-grid" @submit.prevent="write(false)">
      <label
        >场所代码<ElInput v-model="form.roomCode" :disabled="!!selected"
      /></label>
      <label
        >场所类型<ElSelect v-model="form.roomKind"
          ><ElOption label="多媒体教室" value="MULTIMEDIA_CLASSROOM" /><ElOption
            label="公共机房"
            value="COMPUTER_LAB" /></ElSelect
      ></label>
      <label>校区<ElInput v-model="form.campusName" /></label
      ><label>楼栋<ElInput v-model="form.buildingName" /></label>
      <label>房间名称<ElInput v-model="form.roomLabel" /></label
      ><label>值班区域代码<ElInput v-model="form.serviceAreaCode" /></label>
      <label>变更原因<ElInput v-model="form.reason" maxlength="500" /></label>
      <ElButton
        native-type="submit"
        :disabled="
          busy || !schoolId || !form.reason || selected?.status === 'RETIRED'
        "
        >{{ selected ? '保存场所' : '登记场所' }}</ElButton
      >
      <ElButton
        v-if="selected?.status === 'ACTIVE'"
        :disabled="busy || !form.reason"
        @click="write(true)"
        >停用场所</ElButton
      >
      <ElButton v-if="selected" :disabled="busy" @click="edit(null)"
        >新建场所</ElButton
      >
      <ElButton v-if="selected" :disabled="busy" @click="events(1)"
        >维护记录</ElButton
      >
    </form>
    <p v-for="event in history" :key="event.id">
      {{ event.createdAt }} · {{ event.eventType }} · {{ event.details }}
    </p>
    <ElButton
      v-if="historyPage > 1"
      :disabled="busy"
      @click="events(historyPage - 1)"
      >上一页记录</ElButton
    >
    <ElButton
      v-if="BigInt(historyPage * 10) < BigInt(historyTotal)"
      :disabled="busy"
      @click="events(historyPage + 1)"
      >下一页记录</ElButton
    >
  </section>
</template>
