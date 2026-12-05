<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ElAlert, ElButton, ElInput, ElSkeleton } from 'element-plus'
import {
  listDialogues,
  readDialogue,
  dialogueFileName,
  type SharedDialogue,
} from '../../api/attachment/dialogueApi'
import {
  attachmentByRequest,
  uploadAttachment,
} from '../../api/attachment/attachmentApi'
import { getTask } from '../../api/diagnosis/taskApi'
import { listMessages } from '../../api/diagnosis/conversationApi'
import { listEvents } from '../../api/ticket/ticketApi'
import { ApiError, newRequestId } from '../../api/http'
import type { Ticket, TicketEvent } from '../../api/ticket/types'
import { useOperation } from '../../composables/useOperation'
import { useAuthStore } from '../../stores/authStore'
import ChatTranscript from '../diagnosis/ChatTranscript.vue'

/** 报修沟通分别保留共享摘录、双方的正式留言，以及报修人本人可读的原始助手会话。 @author yangaobo */
const props = defineProps<{
  ticket: Ticket
  requesterTaskId: string | null
  revision: number
  initialPage: Awaited<ReturnType<typeof listEvents>>
}>()
const { busy, error, signal, run } = useOperation()
const auth = useAuthStore()
const archives = ref<Awaited<ReturnType<typeof listDialogues>>>([])
const selected = ref('')
const shared = ref<SharedDialogue | null>(null)
const events = ref<TicketEvent[]>([])
const nextPage = ref(1)
const moreEvents = ref(true)
const initialized = ref(false)
const privateId = ref('')
const privateRows = ref<Awaited<ReturnType<typeof listMessages>>['records']>([])
const privateCursor = ref('0')
const privateMore = ref(true)
const editing = ref(false)
const question = ref('')
const response = ref('')
const pending = ref<{ file: File; key: string } | null>(null)
const canSave = computed(
  () => !!question.value.trim() && !!response.value.trim(),
)
const types = new Set([
  'CREATED',
  'NEED_INFO',
  'SUPPLEMENTED',
  'COMMENTED',
  'RESOLVED',
  'UNRESOLVED',
  'CANCELLED',
])
async function readPage() {
  appendPage(await listEvents(props.ticket.id, nextPage.value, signal))
}
function appendPage(page: Awaited<ReturnType<typeof listEvents>>) {
  events.value.push(
    ...page.records.filter(
      (e) => e.visibility === 'PUBLIC' && e.content && types.has(e.eventType),
    ),
  )
  moreEvents.value = BigInt(page.pageNum * page.pageSize) < BigInt(page.total)
  nextPage.value = page.pageNum + 1
}
async function select(id: string) {
  selected.value = id
  shared.value = null
  if (id) shared.value = await readDialogue(props.ticket.id, id, signal)
}
async function load() {
  initialized.value = false
  events.value = []
  nextPage.value = 1
  shared.value = null
  archives.value = []
  appendPage(props.initialPage)
  const records = await listDialogues(props.ticket.id, signal)
  archives.value = records
  await select(records[0]?.id ?? '')
  initialized.value = true
}
onMounted(() => void run(load))
watch(
  () => props.revision,
  () => void run(load),
)
async function original() {
  if (!props.requesterTaskId || !privateMore.value) return
  if (!privateId.value)
    privateId.value = (
      await getTask(props.requesterTaskId, signal)
    ).conversationId
  const page = await listMessages(privateId.value, privateCursor.value, signal)
  privateRows.value.push(...page.records)
  privateCursor.value = page.nextCursor
  privateMore.value = page.hasMore
}
async function save() {
  const previous = pending.value
  if (!pending.value) {
    const payload = {
      format: 'service-desk.dialogue.v1',
      source: 'SHARED',
      messages: [
        { speaker: 'REQUESTER', text: question.value.trim() },
        { speaker: 'SUPPORT', text: response.value.trim() },
      ],
    }
    pending.value = {
      file: new File([JSON.stringify(payload)], dialogueFileName, {
        type: 'application/json',
      }),
      key: newRequestId(),
    }
  }
  let existing = null
  if (previous) {
    try {
      existing = await attachmentByRequest(previous.key, signal)
    } catch (failure) {
      if (!(failure instanceof ApiError && failure.status === 404))
        throw failure
    }
  }
  const saved =
    existing ??
    (await uploadAttachment(
      props.ticket.id,
      {
        clientUploadId: pending.value.key,
        contentFormat: 'JSON',
        visibility: 'PUBLIC',
      },
      pending.value.file,
      await auth.token(),
      signal,
    ))
  if (saved.status !== 'READY') {
    if (saved.status === 'FAILED' || saved.status === 'DELETED')
      pending.value = null
    throw new Error('摘录尚未保存成功，请核对上传结果后重试')
  }
  pending.value = null
  editing.value = false
  question.value = ''
  response.value = ''
  archives.value = await listDialogues(props.ticket.id, signal)
  await select(saved.id)
}
</script>
<template>
  <section class="card discussion" aria-label="工单沟通">
    <div class="dialogue-heading">
      <h2>报修沟通</h2>
      <ElButton text :disabled="busy" @click="editing = !editing">{{
        editing ? '收起编辑' : '添加摘录'
      }}</ElButton>
    </div>
    <form v-if="editing" class="excerpt-form" @submit.prevent="run(save)">
      <p>仅填写愿意随单分享的内容。报修人和有权处理这张工单的人员均可查看。</p>
      <label
        >报修人的描述<ElInput
          v-model="question"
          type="textarea"
          required
          maxlength="5000"
          :disabled="!!pending"
      /></label>
      <label
        >服务台的回复<ElInput
          v-model="response"
          type="textarea"
          required
          maxlength="5000"
          :disabled="!!pending"
      /></label>
      <ElButton native-type="submit" :disabled="busy || !canSave">{{
        pending ? '重试原摘录' : '确认随单保存'
      }}</ElButton>
    </form>
    <ElAlert v-if="error" :title="error" type="error" :closable="false" />
    <ElButton
      v-if="error && !initialized"
      text
      :disabled="busy"
      @click="run(load)"
      >重新读取</ElButton
    >
    <ElSkeleton v-if="busy && !initialized" :rows="3" animated />
    <nav v-if="archives.length > 1" aria-label="选择随单摘录">
      <ElButton
        v-for="(a, i) in archives"
        :key="a.id"
        :disabled="busy || selected === a.id"
        @click="run(() => select(a.id))"
        >摘录 {{ i + 1 }}</ElButton
      >
    </nav>
    <template v-if="shared">
      <h3>
        {{
          shared.source === 'SIMULATION'
            ? '报修前的沟通 · 模拟记录'
            : '随单分享的沟通摘录'
        }}
      </h3>
      <ol class="messages">
        <li
          v-for="(m, i) in shared.messages"
          :key="i"
          :class="{ requester: m.speaker === 'REQUESTER' }"
        >
          <small>{{ m.speaker === 'REQUESTER' ? '报修人' : '服务台' }}</small>
          <p>{{ m.text }}</p>
        </li>
      </ol>
    </template>
    <template v-if="events.length">
      <h3>单内留言</h3>
      <ol class="messages">
        <li
          v-for="e in events"
          :key="e.id"
          :class="{ requester: e.actorId === ticket.requesterId }"
        >
          <small
            >{{
              e.actorId === ticket.requesterId
                ? '报修人'
                : e.actorId
                  ? '服务人员'
                  : '系统'
            }}
            ·
            {{
              new Date(e.createdAt).toLocaleString('zh-CN', {
                timeZone: 'Asia/Shanghai',
              })
            }}</small
          >
          <p>{{ e.content }}</p>
        </li>
      </ol>
    </template>
    <p v-if="initialized && !events.length && !archives.length">
      这张工单暂无沟通记录。
    </p>
    <ElButton
      v-if="initialized && moreEvents"
      text
      :disabled="busy"
      @click="run(readPage)"
      >继续读取单内留言</ElButton
    >
    <section v-if="requesterTaskId">
      <h3>我的原始助手对话</h3>
      <ChatTranscript
        v-if="privateRows.length"
        :messages="privateRows"
        :current="null"
        :technician="false"
        outgoing=""
        :more="false"
        :busy="busy"
      />
      <ElButton
        v-if="privateMore"
        text
        :disabled="busy"
        @click="run(original)"
        >{{ privateRows.length ? '读取后续对话' : '查看本人对话' }}</ElButton
      >
    </section>
  </section>
</template>
<style scoped>
.dialogue-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.discussion h2,
.discussion h3 {
  margin: 0;
}
.discussion h3 {
  margin-block: 20px 10px;
  font-size: 1rem;
}
.messages {
  display: grid;
  gap: 12px;
  padding: 0;
  margin: 0;
  list-style: none;
}
.messages li {
  max-width: 85%;
  justify-self: start;
  min-width: 0;
}
.messages li.requester {
  justify-self: end;
}
.messages small {
  display: block;
  color: var(--desk-muted);
  margin-bottom: 4px;
}
.messages .requester small {
  text-align: right;
}
.messages p {
  margin: 0;
  border-radius: 15px;
  padding: 10px 14px;
  background: var(--desk-rail);
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.messages .requester p {
  background: #edf2ff;
  color: #283c62;
}
.excerpt-form {
  display: grid;
  gap: 10px;
  margin-block: 12px;
}
</style>
