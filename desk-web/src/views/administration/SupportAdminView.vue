<script setup lang="ts">
import { onMounted, ref } from 'vue'
import {
  ElAlert,
  ElButton,
  ElInput,
  ElOption,
  ElSelect,
  ElSwitch,
  ElTabPane,
  ElTabs,
} from 'element-plus'
import * as api from '../../api/administration/supportApi'
import {
  categoryNames,
  type Category,
  type ServiceItem,
} from '../../api/support/types'
import { newRequestId } from '../../api/http'
import { useAuthStore } from '../../stores/authStore'
import { useOperation } from '../../composables/useOperation'
const auth = useAuthStore(),
  { busy, error, run, signal } = useOperation()
const tab = ref('items')
const items = ref<ServiceItem[]>([]),
  events = ref<api.ServiceEvent[]>([])
const itemPage = ref(1),
  eventPage = ref(1),
  itemTotal = ref('0'),
  eventTotal = ref('0'),
  eventPageSize = ref(0)
const serviceCode = ref(''),
  category = ref<Category>('TERMINAL'),
  serviceName = ref(''),
  supportScope = ref(''),
  roomScope = ref<ServiceItem['roomScope']>('BOTH'),
  dutyQueue = ref<ServiceItem['dutyQueue']>('GENERAL'),
  onsite = ref(false),
  reason = ref(''),
  selectedItem = ref<ServiceItem | null>(null)
const eventTarget = ref<{
  resource: 'service-item'
  id: string
} | null>(null)
type Pending =
  | { kind: 'create'; body: api.ServiceCreateForm }
  | { kind: 'update'; body: api.ServiceUpdateForm }
  | { kind: 'disable'; body: api.StatusForm }
const pending = ref<Pending | null>(null)
async function load() {
  const csrf = await auth.token()
  const jobs = [
    api.listItems(itemPage.value, csrf, signal).then((data) => {
      items.value = data.records
      itemTotal.value = data.total
    }),
  ]
  await Promise.all(jobs)
}
onMounted(() => void run(load))
function editItem(row: ServiceItem) {
  if (pending.value) return
  selectedItem.value = row
  serviceCode.value = row.serviceCode
  category.value = row.category
  serviceName.value = row.serviceName
  supportScope.value = row.supportScope
  roomScope.value = row.roomScope
  dutyQueue.value = row.dutyQueue
  onsite.value = row.onsiteSupported
  reason.value = ''
}
function clear() {
  if (pending.value) return
  selectedItem.value = null
  serviceCode.value = ''
  serviceName.value = ''
  supportScope.value = ''
  roomScope.value = 'BOTH'
  dutyQueue.value = 'GENERAL'
  onsite.value = false
  reason.value = ''
}
async function execute() {
  if (!pending.value) return
  const p = pending.value,
    csrf = await auth.token()
  switch (p.kind) {
    case 'create':
      await api.createItem(p.body, csrf)
      break
    case 'update':
      await api.updateItem(p.body, csrf)
      break
    case 'disable':
      await api.disableItem(p.body, csrf)
      break
  }
  pending.value = null
  clear()
  await load()
}
function save(kind: Pending['kind']) {
  void run(async () => {
    if (!pending.value) {
      if (!reason.value.trim()) throw new Error('请填写变更原因')
      const base = { clientActionId: newRequestId(), reason: reason.value }
      if (kind === 'create')
        pending.value = {
          kind,
          body: {
            ...base,
            serviceCode: serviceCode.value,
            category: category.value,
            serviceName: serviceName.value,
            supportScope: supportScope.value,
            roomScope: roomScope.value,
            dutyQueue: dutyQueue.value,
            onsiteSupported: onsite.value,
          },
        }
      else if (kind === 'update' || kind === 'disable') {
        const row = selectedItem.value
        if (!row) return
        const body = { ...base, id: row.id, rowVersion: row.rowVersion }
        pending.value =
          kind === 'disable'
            ? { kind, body }
            : {
                kind,
                body: {
                  ...body,
                  serviceName: serviceName.value,
                  supportScope: supportScope.value,
                  roomScope: roomScope.value,
                  dutyQueue: dutyQueue.value,
                  onsiteSupported: onsite.value,
                },
              }
      }
    }
    await execute()
  })
}
function reload() {
  void run(async () => {
    pending.value = null
    clear()
    await load()
  })
}
function showEvents(resource: 'service-item', id: string) {
  eventTarget.value = { resource, id }
  eventPage.value = 1
  eventTotal.value = '0'
  events.value = []
  void run(loadEvents)
}
async function loadEvents() {
  if (!eventTarget.value) return
  const data = await api.listServiceEvents(
    eventTarget.value.resource,
    eventTarget.value.id,
    eventPage.value,
    await auth.token(),
    signal,
  )
  events.value = data.records
  eventTotal.value = data.total
  eventPageSize.value = data.pageSize
}
function next(kind: 'item' | 'event', delta: number) {
  void run(async () => {
    if (kind === 'item') itemPage.value += delta
    else eventPage.value += delta
    if (kind === 'event') await loadEvents()
    else await load()
  })
}
</script>
<template>
  <main>
    <h1>教学支持目录</h1>
    <p>按教学场所和故障类型选择支持项目，无法分类的报修交总值班处理。</p>
    <ElAlert
      v-if="error"
      :title="error"
      type="error"
      :closable="false"
    /><ElAlert
      v-if="pending"
      title="已保留原动作；请原键重试，或核对变更历史后放弃旧动作并刷新。"
      type="info"
      :closable="false"
    />
    <div class="toolbar">
      <ElButton :disabled="busy" @click="reload">{{
        pending ? '放弃旧动作并刷新' : '刷新'
      }}</ElButton
      ><ElButton v-if="pending" :loading="busy" @click="run(execute)"
        >原动作重试</ElButton
      >
    </div>
    <ElTabs v-model="tab"
      ><ElTabPane label="服务目录" name="items"
        ><div class="service-grid">
          <article v-for="row in items" :key="row.id" class="card">
            <p class="eyebrow">
              {{ categoryNames[row.category] }} ·
              {{ row.status === 'ACTIVE' ? '启用' : '停用' }}
            </p>
            <h2>{{ row.serviceName }}</h2>
            <p>{{ row.supportScope }}</p>
            <small>{{ row.serviceCode }}</small>
            <div v-if="auth.has('SYSTEM_ADMIN')" class="toolbar">
              <ElButton :disabled="busy || !!pending" @click="editItem(row)"
                >编辑</ElButton
              ><ElButton
                :disabled="busy"
                @click="showEvents('service-item', row.id)"
                >历史</ElButton
              >
            </div>
          </article>
        </div>
        <div class="toolbar">
          <ElButton :disabled="busy || itemPage === 1" @click="next('item', -1)"
            >上一页</ElButton
          ><span>{{ itemTotal }} 条 · 第 {{ itemPage }} 页</span
          ><ElButton
            :disabled="busy || BigInt(itemPage * 100) >= BigInt(itemTotal)"
            @click="next('item', 1)"
            >下一页</ElButton
          >
        </div>
        <form
          v-if="auth.has('SYSTEM_ADMIN')"
          class="card"
          @submit.prevent="save(selectedItem ? 'update' : 'create')"
        >
          <h2>{{ selectedItem ? '更新服务项目' : '新增服务项目' }}</h2>
          <fieldset :disabled="!!pending">
            <label
              >服务代码<ElInput
                v-model="serviceCode"
                :disabled="!!selectedItem || !!pending"
                required
                maxlength="64" /></label
            ><label
              >类别<ElSelect
                v-model="category"
                :disabled="!!selectedItem || !!pending"
                ><ElOption
                  v-for="(label, value) in categoryNames"
                  :key="value"
                  :value="value"
                  :label="label" /></ElSelect></label
            ><label
              >名称<ElInput
                v-model="serviceName"
                :disabled="!!pending"
                required
                maxlength="100" /></label
            ><label
              >支持条件<ElInput
                v-model="supportScope"
                :disabled="!!pending"
                type="textarea"
                required
                maxlength="2000" /></label
            ><label
              >适用场所<ElSelect v-model="roomScope" :disabled="!!pending">
                <ElOption value="BOTH" label="教室及机房" /><ElOption
                  value="MULTIMEDIA_CLASSROOM"
                  label="多媒体教室"
                /><ElOption
                  value="COMPUTER_LAB"
                  label="公共机房"
                /> </ElSelect></label
            ><label
              >值班队列<ElSelect v-model="dutyQueue" :disabled="!!pending">
                <ElOption value="GENERAL" label="总值班" /><ElOption
                  value="AV"
                  label="教学影音"
                /><ElOption value="LAB" label="机房值班" /><ElOption
                  value="NETWORK"
                  label="网络值班"
                /> </ElSelect></label
            ><label
              >支持现场服务<ElSwitch
                v-model="onsite"
                :disabled="!!pending" /></label
            ><label
              >原因<ElInput
                v-model="reason"
                :disabled="!!pending"
                required
                maxlength="500"
            /></label>
          </fieldset>
          <div class="toolbar">
            <ElButton
              type="primary"
              native-type="submit"
              :loading="busy"
              :disabled="!!pending"
              >确认保存</ElButton
            ><ElButton
              v-if="selectedItem?.status === 'ACTIVE'"
              type="danger"
              :disabled="busy || !!pending"
              @click="save('disable')"
              >确认停用</ElButton
            ><ElButton :disabled="!!pending" @click="clear"
              >新建 / 清空</ElButton
            >
          </div>
        </form></ElTabPane
      ></ElTabs
    >
    <section v-if="eventTarget" class="card">
      <h2>不可变变更历史</h2>
      <article v-for="event in events" :key="event.id">
        <strong>{{ event.eventType }}</strong>
        <p>
          {{
            new Date(event.createdAt).toLocaleString('zh-CN', {
              timeZone: 'Asia/Shanghai',
            })
          }}
          · {{ event.actorId }}
        </p>
        <details>
          <summary>查看前后值及原因</summary>
          <pre>{{ event.details }}</pre>
        </details>
      </article>
      <div class="toolbar">
        <ElButton :disabled="busy || eventPage === 1" @click="next('event', -1)"
          >上一页</ElButton
        ><span>{{ eventTotal }} 条 · 第 {{ eventPage }} 页</span
        ><ElButton
          :disabled="
            busy || BigInt(eventPage * eventPageSize) >= BigInt(eventTotal)
          "
          @click="next('event', 1)"
          >下一页</ElButton
        >
      </div>
    </section>
  </main>
</template>
