<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRouter, useRoute } from 'vue-router'
import {
  ElAlert,
  ElButton,
  ElInput,
  ElOption,
  ElSelect,
  ElSkeleton,
} from 'element-plus'
import {
  listServices,
  listDevices,
  listRooms,
  servicesForRoom,
} from '../../api/support/supportApi'
import {
  blankContext,
  type Device,
  type EntitledService,
} from '../../api/support/types'
import { createTicket, creationReceipt } from '../../api/ticket/ticketApi'
import { impactLabels, type TicketCreateForm } from '../../api/ticket/types'
import { newRequestId, ApiError } from '../../api/http'
import { useAuthStore } from '../../stores/authStore'
import { useIntakeStore } from '../../stores/intakeStore'
import { useOperation } from '../../composables/useOperation'
import SupportContextFields from './SupportContextFields.vue'
const services = ref<EntitledService[]>([]),
  devices = ref<Device[]>([])
const servicePage = ref(1),
  devicePage = ref(1),
  serviceTotal = ref('0'),
  deviceTotal = ref('0')
const auth = useAuthStore()
const router = useRouter()
const intake = useIntakeStore()
const description = intake.take(auth.user?.ownerId, 'report')
const form = ref<TicketCreateForm>({
  clientRequestId: newRequestId(),
  serviceItemId: null,
  deviceId: null,
  title: description.split(/\r?\n/, 1)[0]?.slice(0, 200) ?? '',
  symptom: description,
  attemptedActions: null,
  supportContext: blankContext(),
  teachingImpact: 'UNKNOWN',
  workaround: null,
  serviceAreaCode: null,
  serviceLocation: null,
  sourceDraftId: null,
  sourceDraftRootId: null,
  contentSha256: null,
})
const route = useRoute()
const roomParam = route.query.roomId
if (typeof roomParam === 'string' && /^[a-f0-9]{32}$/.test(roomParam))
  form.value.roomId = roomParam
const rooms = ref<Awaited<ReturnType<typeof listRooms>>['records']>([])
const availableServices = computed(() =>
  servicesForRoom(
    services.value,
    rooms.value.find((room) => room.id === form.value.roomId),
  ),
)
watch(availableServices, (options) => {
  const selected = form.value.serviceItemId
  if (
    services.value.some(({ item }) => item.id === selected) &&
    !options.some(({ item }) => item.id === selected)
  )
    form.value.serviceItemId = null
})
const roomPage = ref(0),
  roomTotal = ref('0')
async function loadRooms() {
  const page = await listRooms(roomPage.value + 1, signal)
  rooms.value.push(...page.records)
  roomPage.value++
  roomTotal.value = page.total
}
const pending = ref<TicketCreateForm | null>(null)
const { busy, error, run, signal } = useOperation()
const loaded = ref(false)
function loadChoices() {
  void run(async () => {
    const [s, d] = await Promise.all([
      listServices(undefined, signal),
      listDevices(undefined, signal),
    ])
    serviceTotal.value = s.total
    deviceTotal.value = d.total
    services.value = s.records
    devices.value = d.records.filter((row) => row.status === 'ACTIVE')
    await loadRooms()
    loaded.value = true
  })
}
onMounted(loadChoices)
/** 可选项按页追加，保留当前表单，不能静默只展示前100个资源。 */
function more(kind: 'services' | 'devices') {
  void run(async () => {
    if (kind === 'services') {
      const page = await listServices(undefined, signal, servicePage.value + 1)
      services.value.push(...page.records)
      servicePage.value++
      serviceTotal.value = page.total
    } else {
      const page = await listDevices(undefined, signal, devicePage.value + 1)
      devices.value.push(
        ...page.records.filter((row) => row.status === 'ACTIVE'),
      )
      devicePage.value++
      deviceTotal.value = page.total
    }
  })
}
/** 一经发送冻结本次内容，未知结果只能查询或用原键原内容重试。 */
function submit() {
  void run(async () => {
    pending.value ??= {
      ...form.value,
      supportContext: { ...form.value.supportContext },
    }
    try {
      const result = await createTicket(
        pending.value,
        await auth.token(),
        signal,
      )
      await router.push(`/tickets/${result.id}`)
    } catch (failure) {
      if (
        failure instanceof ApiError &&
        failure.status < 500 &&
        failure.status !== 409
      )
        pending.value = null
      throw failure
    }
  })
}
function recover() {
  void run(async () => {
    if (!pending.value) return
    const result = await creationReceipt(pending.value.clientRequestId, signal)
    await router.push(`/tickets/${result.id}`)
  })
}
</script>
<template>
  <main>
    <div class="page-heading">
      <div>
        <h1>直接报修</h1>
        <p>描述故障现象。类别不确定时，值班员会先协助分流。</p>
      </div>
      <RouterLink
        :to="{
          name: 'diagnosis',
          query: form.roomId ? { roomId: form.roomId } : {},
        }"
        @click="
          auth.user &&
          intake.prepare(auth.user.ownerId, 'diagnosis', form.symptom)
        "
        >带着这个问题自助排查</RouterLink
      >
    </div>
    <ElAlert v-if="error" :title="error" type="error" :closable="false">
      <ElButton v-if="!loaded" size="small" text @click="loadChoices"
        >重新加载</ElButton
      >
    </ElAlert>
    <ElSkeleton v-if="busy && !loaded" :rows="4" animated />
    <p v-if="loaded && !services.length">
      当前目录为空，可直接描述问题，由值班人员分流。
    </p>
    <form v-if="loaded" class="card" @submit.prevent="submit">
      <h2>课堂现场</h2>
      <label
        >问题标题<ElInput
          v-model="form.title"
          maxlength="200"
          required
          :disabled="!!pending"
      /></label>
      <label
        >故障现象<ElInput
          v-model="form.symptom"
          type="textarea"
          :rows="4"
          maxlength="5000"
          required
          :disabled="!!pending"
      /></label>
      <label
        >选择教学场所<ElSelect
          v-model="form.roomId"
          filterable
          clearable
          :disabled="!!pending"
          @change="form.deviceId = null"
          @clear="form.roomId = null"
          ><ElOption
            v-for="room in rooms"
            :key="room.id"
            :label="room.label"
            :value="room.id" /></ElSelect
      ></label>
      <ElButton
        v-if="BigInt(roomPage * 100) < BigInt(roomTotal)"
        @click="run(loadRooms)"
        >更多场所</ElButton
      >
      <label v-if="!form.roomId"
        >手填教室或机房<ElInput
          v-model="form.serviceLocation"
          required
          maxlength="300"
          :disabled="!!pending"
      /></label>
      <label
        >教学影响<ElSelect v-model="form.teachingImpact" :disabled="!!pending"
          ><ElOption
            v-for="(label, key) in impactLabels"
            :key="key"
            :label="label"
            :value="key" /></ElSelect
      ></label>
      <label v-if="form.teachingImpact === 'TEMPORARILY_RESTORED'"
        >临时措施<ElInput
          v-model="form.workaround"
          maxlength="500"
          required
          :disabled="!!pending"
      /></label>
      <h2>服务项目与设备</h2>
      <div class="form-grid">
        <label
          >服务项目<ElSelect
            :model-value="form.serviceItemId ?? ''"
            :disabled="!!pending"
            @update:model-value="form.serviceItemId = $event || null"
            ><ElOption value="" label="不确定，先协助分流" /><ElOption
              v-for="service in availableServices"
              :key="service.item.id"
              :value="service.item.id"
              :label="service.item.serviceName" /></ElSelect></label
        ><label
          >相关设备（可选）<ElSelect
            v-model="form.deviceId"
            filterable
            clearable
            :disabled="!!pending"
            @clear="form.deviceId = null"
            ><ElOption
              v-for="item in devices.filter(
                (row) => !form.roomId || row.roomId === form.roomId,
              )"
              :key="item.id"
              :value="item.id"
              :label="item.assetCode" /></ElSelect
        ></label>
      </div>
      <div
        v-if="
          BigInt(servicePage * 100) < BigInt(serviceTotal) ||
          BigInt(devicePage * 100) < BigInt(deviceTotal)
        "
        class="toolbar"
      >
        <ElButton
          v-if="BigInt(servicePage * 100) < BigInt(serviceTotal)"
          :disabled="busy"
          @click="more('services')"
          >加载更多服务项目</ElButton
        >
        <ElButton
          v-if="BigInt(devicePage * 100) < BigInt(deviceTotal)"
          :disabled="busy"
          @click="more('devices')"
          >加载更多可选设备</ElButton
        >
      </div>
      <details class="report-context">
        <summary>补充已尝试的操作与故障环境</summary>
        <label
          >已尝试的操作<ElInput
            v-model="form.attemptedActions"
            type="textarea"
            maxlength="5000"
            :disabled="!!pending" /></label
        ><SupportContextFields
          v-model="form.supportContext"
          :disabled="!!pending"
        />
      </details>
      <ElAlert
        v-if="pending"
        title="本次请求已保留。失败或结果未知时，请查询回执或用原内容重试，避免重复提单。"
        type="info"
        :closable="false"
      />
      <div class="toolbar">
        <ElButton type="primary" native-type="submit" :loading="busy">{{
          pending ? '原请求重试' : '确认提交'
        }}</ElButton
        ><ElButton v-if="pending" :disabled="busy" @click="recover"
          >查询原请求结果</ElButton
        >
      </div>
    </form>
  </main>
</template>

<style scoped>
.report-context {
  margin-block: 14px;
  padding: 10px 13px;
  border: 1px solid var(--desk-border);
  border-radius: 9px;
}
</style>
