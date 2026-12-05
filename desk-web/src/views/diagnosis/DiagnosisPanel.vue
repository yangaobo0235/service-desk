<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useIntakeStore } from '../../stores/intakeStore'
import RunFeedback from './RunFeedback.vue'
import ServiceMark from '../../components/ServiceMark.vue'
import ChatTranscript from './ChatTranscript.vue'
import { computed, onMounted, ref, watch } from 'vue'
import {
  ElDrawer,
  ElAlert,
  ElButton,
  ElInput,
  ElOption,
  ElSelect,
  ElTag,
} from 'element-plus'
import {
  listConversations,
  createConversation,
  getConversation,
  deleteConversation,
  renameConversation,
  listMessages,
  type Conversation,
} from '../../api/diagnosis/conversationApi'
import {
  listRuns,
  createRun,
  runReceipt,
  getRun,
  cancelRun,
  runCalls,
  type Run,
  type RunCalls,
} from '../../api/diagnosis/runApi'

import type {
  ConversationInput,
  FactInput,
  RunInput,
  SafetyCondition,
  TaskAction,
  TaskInput,
} from '../../api/diagnosis/types'
import {
  listServices,
  listDevices,
  listRooms,
  servicesForRoom,
} from '../../api/support/supportApi'
import {
  blankContext,
  type EntitledService,
  type Device,
} from '../../api/support/types'
import type { Ticket } from '../../api/ticket/types'
import { ApiError, newRequestId } from '../../api/http'
import { useAuthStore } from '../../stores/authStore'
import { useOperation } from '../../composables/useOperation'
import { useRunSubscription } from '../../composables/useRunSubscription'
import {
  createTask,
  getTask,
  listTasks,
  listFacts,
  changeFacts,
  changeContext,
  closeTask,
  type DiagnosisTask,
  type TaskReceipt,
  type Fact,
} from '../../api/diagnosis/taskApi'
import TaskChecks from './TaskChecks.vue'
import TaskEventHistory from './TaskEventHistory.vue'
import { useActionDraft } from './useActionDraft'
import SupportContextFields from '../support/SupportContextFields.vue'

/** 本人私有会话；断流查询原运行，建议必须人工编辑确认后进入正式工单。 @author yangaobo */
const props = defineProps<{
  ticket?: Ticket
  initialRoom?: string
  initialMessage?: string
}>()
const emit = defineEmits<{ changed: [] }>()
const calls = ref<RunCalls | null>(null)
const router = useRouter()
const intake = useIntakeStore()
const composer = ref<InstanceType<typeof ElInput>>()
const topics = ['网络连不上', '外接电脑没有画面', '课程软件打不开']
const firstMessage = ref('')
const acceptedConversation = ref<Conversation | null>(null)
const choosingRoom = ref(false)
const historyOpen = ref(false)
const drawer = ref<'history' | 'details' | null>(null)
const auth = useAuthStore(),
  { run, busy, error, signal } = useOperation()
const selectedMode = ref<'CUSTOMER_SELF_SERVICE' | 'CONSULT'>(
  'CUSTOMER_SELF_SERVICE',
)
const mode = computed(() =>
  props.ticket ? ('TECHNICIAN_ASSIST' as const) : selectedMode.value,
)
const task = ref<DiagnosisTask | null>(null),
  tasks = ref<DiagnosisTask[]>([]),
  taskPage = ref(1),
  taskTotal = ref('0'),
  goal = ref(''),
  closeReason = ref('')
const savedMessageId = ref<string | null>(null)
const messages = ref<Awaited<ReturnType<typeof listMessages>>['records']>([]),
  messageCursor = ref('0'),
  messagesMore = ref(false)
const pendingCreate = ref<{
  conversation: ConversationInput
  task: TaskInput | null
  acceptedTaskId: string | null
} | null>(null)
const pendingTask = ref<{ conversationId: string; form: TaskInput } | null>(
  null,
)
const pendingFact = ref<{ taskId: string; form: FactInput } | null>(null)
const pendingContext = ref<{
  taskId: string
  form: TaskAction & {
    supportContext?: ReturnType<typeof blankContext>
    serviceItemId?: string | null
  }
} | null>(null)
const pendingClose = ref<{
  taskId: string
  action: 'close' | 'cancel' | 'report-outcome'
  form: TaskAction & { reason: string; restored?: true }
} | null>(null)
const pendingCheck = ref(false)
const selectionLocked = computed(
  () =>
    busy.value ||
    !!pending.value ||
    !!pendingCreate.value ||
    !!pendingTask.value ||
    !!pendingFact.value ||
    !!pendingContext.value ||
    !!pendingClose.value ||
    !!pendingRevision.value ||
    !!pendingDraft.value ||
    !!pendingSync.value ||
    !!adoption.value ||
    pendingCheck.value,
)
const conversations = ref<Conversation[]>([]),
  conversation = ref<Conversation | null>(null),
  turns = ref<Run[]>([]),
  facts = ref<Fact[]>([]),
  current = ref<Run | null>(null)
const conversationPage = ref(1),
  conversationTotal = ref('0'),
  turnPage = ref(1),
  turnTotal = ref('0'),
  factPage = ref(1),
  factTotal = ref('0')
const services = ref<EntitledService[]>([]),
  devices = ref<Device[]>([]),
  servicePage = ref(1),
  devicePage = ref(1),
  serviceTotal = ref('0'),
  deviceTotal = ref('0')
const rooms = ref<Awaited<ReturnType<typeof listRooms>>['records']>([])
const roomPage = ref(1),
  roomTotal = ref('0'),
  roomId = ref<string | null>(props.initialRoom ?? null)
const serviceItemId = ref(''),
  deviceId = ref<string | null>(null),
  context = ref(blankContext()),
  question = ref(props.initialMessage ?? '')
const availableServices = computed(() =>
  servicesForRoom(
    services.value,
    rooms.value.find((room) => room.id === roomId.value),
  ),
)
watch(availableServices, (options) => {
  if (
    !conversation.value &&
    services.value.some(({ item }) => item.id === serviceItemId.value) &&
    !options.some(({ item }) => item.id === serviceItemId.value)
  )
    serviceItemId.value = ''
})
const pending = ref<{ conversationId: string; form: RunInput } | null>(null)
const factAction = ref<'ASSERT' | 'CORRECT' | 'RETRACT'>('ASSERT'),
  factKind = ref<'OBSERVATION' | 'ACTION_REPORT'>('OBSERVATION'),
  factId = ref<string | null>(null),
  statement = ref(''),
  reportedConditions = ref<SafetyCondition[]>([]),
  confirmed = ref<string[]>([])
const notice = ref(''),
  newName = ref('')
let selection = 0
const {
  draft,
  draftContent,
  draftChanged,
  draftFollowUp,
  selectedSlot,
  availableSlots,
  slotPage,
  slotTotal,
  pendingSync,
  adoptedRoot,
  pendingDraft,
  pendingRevision,
  adoption,
  clearSelection: clearDraftSelection,
  reset: resetDrafts,
  saveDraftRevision,
  recoverRevision,
  withdrawCurrentDraft,
  makeDraft,
  readSlots,
  syncAdoption,
  recoverDraft,
  adopt,
  recoverAdoption,
} = useActionDraft({
  task,
  current,
  confirmed,
  pendingCheck,
  notice,
  ticket: computed(() => props.ticket),
  hasConversation: () => conversation.value !== null,
  selection: () => selection,
  signal,
  run,
  token: () => auth.token(),
  reload: () => loadCurrent(),
  changed: () => emit('changed'),
})
const { follow: followRun, stop: stopSubscription } = useRunSubscription({
  signal,
  csrf: () => auth.token(),
  stage: (id, value) => {
    if (current.value?.id === id) current.value = { ...current.value, ...value }
  },
  notice: (message) => {
    notice.value = message
  },
  snapshot: async (snapshot) => {
    current.value = snapshot
    await loadCurrent()
  },
  failed: (failure) => {
    error.value = failure instanceof Error ? failure.message : '原运行核对失败'
    if (current.value)
      current.value = {
        ...current.value,
        answer: null,
        citations: [],
        structuredResult: null,
        sourcesHidden: true,
      }
  },
})
watch(draft, (value, previous) => {
  if (value && value.draftRootId !== previous?.draftRootId) drawer.value = null
})
const active = computed(
  () => !!current.value && ['QUEUED', 'RUNNING'].includes(current.value.status),
)
const phaseNames: Record<Run['executionPhase'], string> = {
  CONTEXT: '正在核对问题背景',
  MODEL: '正在分析你的问题',
  TOOL: '正在查阅相关资料',
  COMMIT: '正在整理回答',
}
const statusNames: Record<Run['status'], string> = {
  QUEUED: '已收到问题，正在排队',
  RUNNING: '正在处理',
  SUCCEEDED: '已回答',
  FAILED: '暂时无法回答',
  CANCELLED: '本轮已取消',
  INTERRUPTED: '本次回答已中断',
}

/** 将本轮持久诊断转换为可操作提示，不把失败、未知调用或预算停止描述为已恢复。 */
const failureExplanation = computed(() => {
  const code = current.value?.errorCode
  if (!code) return ''
  switch (code) {
    case 'TASK_BUDGET_EXHAUSTED':
      return '这次排障暂时无法继续。你可以直接报修，将问题交给工作人员。'
    case 'EXECUTION_BUDGET_EXCEEDED':
      return '这次分析未能在可用时间或额度内完成。可以缩小问题范围，或联系人工服务。'
    case 'CONTEXT_CHANGED':
      return '任务环境、权限或执行状态已变化，本轮结果未提交。请刷新并核对最新任务状态后再决定是否继续。'
    case 'MODEL_PROVIDER_UNAVAILABLE':
      return '助手暂时无法生成回答。你的反馈已保存，可以稍后再问或联系人工服务。'
    case 'DEPENDENCY_UNAVAILABLE':
      return '服务暂时无法读取所需资料。你的反馈已保存，可以稍后再试。'
    case 'QUEUE_DEADLINE_EXCEEDED':
      return '本轮等待时间过长，尚未开始执行。可稍后重新发起。'
    case 'EXECUTION_RIGHT_EXPIRED':
    case 'WORKER_STOPPED':
      return '回答过程中连接中断。你的问题已保存，可以重新提问或联系人工服务。'
    default:
      return '本轮未能生成通过校验的回答。请核对已保存的任务和调用记录，必要时转人工处理。'
  }
})
/** 明确人工报告，不代表工具实测；需更正或撤回原事实才能解除。 */
const hypothesisNames = {
  PROPOSED: '待核实',
  SUPPORTED: '已有依据',
  REFUTED: '已排除',
  INAPPLICABLE: '不适用',
}
const safetyConditionNames: Record<SafetyCondition, string> = {
  SAFETY_HAZARD_REPORTED: '发现电气或人身安全风险',
  DATA_LOSS_RISK_REPORTED: '有数据丢失风险',
  ADMIN_PRIVILEGE_REQUIRED: '需要管理员权限',
  OUT_OF_SERVICE_SCOPE: '已超出支持范围',
  NO_PROGRESS_LIMIT: '反复检查仍无进展',
  EVIDENCE_CONFLICT: '观察或资料相互矛盾',
}
const sourceNames = {
  USER_REPORT: '用户反馈',
  HUMAN_RECORD: '人工记录',
  TOOL_OBSERVATION: '工具观测',
}
const factKindNames = {
  OBSERVATION: '观察或反馈',
  ACTION_REPORT: '用户报告已尝试',
  SYMPTOM: '故障现象',
  ENVIRONMENT: '运行环境',
  OUTCOME: '用户报告结果',
}
watch(
  () => [current.value?.id, current.value?.sourcesHidden],
  () => {
    calls.value = null
  },
)
async function loadList() {
  const version = selection,
    owner = auth.user?.ownerId
  const value = await listConversations(
    conversationPage.value,
    mode.value,
    props.ticket?.id,
    signal,
  )
  if (signal.aborted || version !== selection || owner !== auth.user?.ownerId)
    return
  conversations.value = value.records
  conversationTotal.value = value.total
}
/** 每次读取重核消息和任务来源；游标续读不发起模型请求。 */
async function loadMessages(append = false) {
  if (!conversation.value) return
  const id = conversation.value.id,
    version = selection
  const previousLast = append ? 0n : BigInt(messageCursor.value)
  let cursor = append ? messageCursor.value : '0'
  const refreshed: typeof messages.value = []
  let more: boolean
  do {
    const result = await listMessages(id, cursor, signal)
    if (
      version !== selection ||
      signal.aborted ||
      conversation.value?.id !== id
    )
      return
    if (result.hasMore && BigInt(result.nextCursor) <= BigInt(cursor))
      throw new Error('消息游标未前进，请重新读取会话')
    refreshed.push(...result.records)
    cursor = result.nextCursor
    more = result.hasMore
  } while (!append && more && BigInt(cursor) < previousLast)
  messages.value = append ? [...messages.value, ...refreshed] : refreshed
  messageCursor.value = cursor
  messagesMore.value = more
}
async function loadTask() {
  if (!task.value) {
    facts.value = []
    factTotal.value = '0'
    return
  }
  const id = task.value.id,
    version = selection
  const [value, f] = await Promise.all([
    getTask(id, signal),
    listFacts(id, factPage.value, signal),
  ])
  if (version !== selection || signal.aborted || task.value?.id !== id) return
  task.value = value
  serviceItemId.value = value.serviceItemId ?? ''
  facts.value = f.records
  factTotal.value = f.total
  confirmed.value = confirmed.value.filter((id) =>
    facts.value.some(
      (f) =>
        f.id === id && f.active && !f.historicalEnvironment && !f.sourcesHidden,
    ),
  )
}
async function loadCurrent(version = selection) {
  if (!conversation.value) return
  const id = conversation.value.id
  const [c, t, taskList] = await Promise.all([
    getConversation(id, signal),
    listRuns(id, turnPage.value, signal),
    conversation.value.mode === 'CONSULT'
      ? Promise.resolve(null)
      : listTasks(id, taskPage.value, signal),
  ])
  if (version !== selection || signal.aborted || conversation.value?.id !== id)
    return
  conversation.value = c
  turns.value = t.records
  turnTotal.value = t.total
  tasks.value = taskList?.records ?? []
  taskTotal.value = taskList?.total ?? '0'
  if (!task.value) task.value = tasks.value[0] ?? null
  await Promise.all([loadTask(), loadMessages()])
}
function syncTaskContext() {
  if (task.value) {
    context.value = { ...task.value.supportContext }
    roomId.value = task.value.roomId
    deviceId.value = task.value.deviceId
  }
}
function selectTask(value: DiagnosisTask) {
  if (selectionLocked.value || active.value) return
  task.value = value
  current.value = turns.value.find((item) => item.taskId === value.id) ?? null
  calls.value = null

  factId.value = null
  statement.value = ''
  reportedConditions.value = []
  closeReason.value = ''
  factPage.value = 1
  confirmed.value = []
  savedMessageId.value = null
  clearDraftSelection()
  syncTaskContext()
  void run(loadTask)
}
function taskPageChange(offset: number) {
  taskPage.value += offset
  void run(loadCurrent)
}
async function feedbackSaved(receipt: TaskReceipt) {
  savedMessageId.value = receipt.inputMessageId
  notice.value = '反馈已保存。请完成待答项后，明确点击继续诊断。'
  await run(loadCurrent)
}
/** 仅已确认的参数/版本拒绝允许调整；传输或服务故障保留原请求。 */
async function taskMutation<T>(
  operation: () => Promise<T>,
  rejected: () => void,
): Promise<T> {
  try {
    return await operation()
  } catch (failure) {
    if (
      failure instanceof ApiError &&
      [1001, 1004, 5103].includes(failure.code)
    ) {
      rejected()
      notice.value = '本次操作已被拒绝，请刷新任务状态、调整输入后重新提交。'
    }
    throw failure
  }
}
function finishTask(action: 'close' | 'cancel' | 'report-outcome') {
  void run(async () => {
    if (!task.value) return
    if (!closeReason.value.trim() && !pendingClose.value)
      throw new Error('请填写结束原因或实际结果')
    pendingClose.value ??= {
      taskId: task.value.id,
      action,
      form: {
        clientActionId: newRequestId(),
        taskStateVersion: task.value.taskStateVersion,
        reason: closeReason.value,
        ...(action === 'report-outcome' ? { restored: true } : {}),
      },
    }
    const submission = pendingClose.value
    await taskMutation(
      async () =>
        closeTask(
          submission.taskId,
          submission.action,
          submission.form,
          await auth.token(),
        ),
      () => {
        pendingClose.value = null
      },
    )
    pendingClose.value = null
    await loadCurrent()
  })
}
function newTask() {
  void run(async () => {
    if (!conversation.value || conversation.value.mode === 'CONSULT') return
    if (!pendingTask.value && !props.ticket && !roomId.value)
      throw new Error('请选择教学场所')
    pendingTask.value ??= {
      conversationId: conversation.value.id,
      form: {
        clientActionId: newRequestId(),
        goal: goal.value,
        ...(props.ticket
          ? {}
          : {
              serviceItemId: serviceItemId.value || null,
              deviceId: deviceId.value || null,
              roomId: roomId.value || null,
              supportContext: { ...context.value },
            }),
      },
    }
    const receipt = await createTask(
      pendingTask.value.conversationId,
      pendingTask.value.form,
      await auth.token(),
    )
    pendingTask.value = null
    task.value = await getTask(receipt.taskId, signal)
    current.value = null
    calls.value = null
    savedMessageId.value = null
    confirmed.value = []
    clearDraftSelection()
    await loadCurrent()
  })
}
function select(value: Conversation) {
  if (selectionLocked.value) return
  drawer.value = null
  acceptedConversation.value = null
  stopSubscription()
  selection++
  const version = selection
  void run(async () => {
    conversation.value = value
    firstMessage.value = ''
    choosingRoom.value = false
    question.value = ''
    current.value = null
    calls.value = null
    clearDraftSelection()

    confirmed.value = []
    turnPage.value = 1
    factPage.value = 1
    task.value = null
    tasks.value = []
    taskPage.value = 1
    savedMessageId.value = null
    messages.value = []
    messageCursor.value = '0'
    messagesMore.value = false
    await loadCurrent(version)
    if (version !== selection || signal.aborted) return
    syncTaskContext()
    const latest = turns.value[0]
    if (latest) {
      current.value = latest
      if (['QUEUED', 'RUNNING'].includes(latest.status))
        void follow(latest, version)
    }
  })
}
async function startConversation() {
  pendingCreate.value ??= {
    acceptedTaskId: null,
    conversation: {
      mode: mode.value,
      title: firstMessage.value.slice(0, 100),
      clientRequestId: newRequestId(),
      ...(props.ticket ? { ticketId: props.ticket.id } : {}),
    },
    task:
      mode.value === 'CONSULT'
        ? null
        : {
            clientActionId: newRequestId(),
            goal: firstMessage.value.slice(0, 1000),
            ...(props.ticket
              ? {}
              : {
                  serviceItemId: serviceItemId.value || null,
                  deviceId: deviceId.value || null,
                  roomId: roomId.value || null,
                  supportContext: { ...context.value },
                }),
          },
  }
  const submission = pendingCreate.value
  const value =
    acceptedConversation.value ??
    (await createConversation(submission.conversation, await auth.token()))
  if (signal.aborted) return
  acceptedConversation.value = value
  let createdTask: DiagnosisTask | null = null
  if (submission.task) {
    if (!submission.acceptedTaskId) {
      const receipt = await createTask(
        value.id,
        submission.task,
        await auth.token(),
      )
      submission.acceptedTaskId = receipt.taskId
    }
    createdTask = await getTask(submission.acceptedTaskId, signal)
  }
  if (signal.aborted) return
  pendingCreate.value = null
  drawer.value = null
  acceptedConversation.value = null
  stopSubscription()
  selection++
  conversation.value = value
  task.value = createdTask
  savedMessageId.value = null
  current.value = null
  clearDraftSelection()
  turns.value = []
  facts.value = []
  messages.value = []
  messageCursor.value = '0'
  messagesMore.value = false
  turnPage.value = 1
  factPage.value = 1
  taskPage.value = 1
}

/** 首报、创建任务和首次运行共用同一输入；不重放未知结果。 */
function submitMessage() {
  if (
    busy.value ||
    active.value ||
    (selectionLocked.value && !pending.value && !pendingCreate.value)
  )
    return
  if (!conversation.value) {
    firstMessage.value ||= question.value.trim()
    if (!firstMessage.value) return
    if (!props.ticket && mode.value !== 'CONSULT' && !roomId.value) {
      choosingRoom.value = true
      return
    }
  }
  void run(async () => {
    const starting = !conversation.value
    if (starting) {
      try {
        await startConversation()
      } catch (failure) {
        if (
          failure instanceof ApiError &&
          [400, 403, 404, 422, 429].includes(failure.status) &&
          !pendingCreate.value?.acceptedTaskId
        ) {
          pendingCreate.value = null
          firstMessage.value = ''
          choosingRoom.value = false
        }
        throw failure
      }
    }
    if (signal.aborted) return
    choosingRoom.value = false
    await submitRun(false)
    if (starting) await loadList()
  })
}

function reportDirectly() {
  if (!auth.user) return
  intake.prepare(
    auth.user.ownerId,
    'report',
    question.value ||
      firstMessage.value ||
      task.value?.goal ||
      conversation.value?.title ||
      '',
  )
  void router.push({
    name: 'report',
    query: roomId.value ? { roomId: roomId.value } : {},
  })
}

function resetChat() {
  if (selectionLocked.value || active.value) return
  drawer.value = null
  acceptedConversation.value = null
  stopSubscription()
  selection++
  conversation.value = null
  task.value = null
  current.value = null
  turns.value = []
  tasks.value = []
  facts.value = []
  messages.value = []
  messageCursor.value = '0'
  messagesMore.value = false
  confirmed.value = []
  savedMessageId.value = null
  firstMessage.value = ''
  question.value = ''
  goal.value = ''
  roomId.value = props.initialRoom ?? null
  deviceId.value = null
  serviceItemId.value = ''
  context.value = blankContext()
  choosingRoom.value = false
  clearDraftSelection()
  notice.value = ''
  error.value = ''
}

/** 选择常见问题后允许继续补充现场信息。 */
function chooseTopic(topic: string) {
  question.value = topic
  composer.value?.focus()
}
function sendOnEnter(event: Event) {
  if (!(event instanceof KeyboardEvent)) return
  if (
    event.key === 'Enter' &&
    !event.shiftKey &&
    !event.isComposing &&
    event.keyCode !== 229
  ) {
    event.preventDefault()
    submitMessage()
  }
}
function loadCalls() {
  void run(async () => {
    const id = current.value?.id,
      version = selection
    if (!id) return
    const value = await runCalls(id, signal)
    if (version === selection && current.value?.id === id && !signal.aborted)
      calls.value = value
  })
}
async function follow(value: Run, version: number) {
  await followRun(value.id, () => version === selection)
}

async function submitRun(continueSaved: boolean) {
  if (!conversation.value) throw new Error('请先创建或选择本人会话')
  if (mode.value !== 'CONSULT' && !task.value)
    throw new Error('请选择诊断任务后继续发送')
  pending.value ??= {
    conversationId: conversation.value.id,
    form: {
      ...(continueSaved && savedMessageId.value
        ? { inputMessageId: savedMessageId.value }
        : { message: firstMessage.value || question.value.trim() }),
      ...(task.value
        ? {
            taskId: task.value.id,
            taskStateVersion: task.value.taskStateVersion,
          }
        : {}),
      clientRequestId: newRequestId(),
    },
  }
  const submission = pending.value
  let value: Run
  try {
    value = await createRun(
      submission.conversationId,
      submission.form,
      await auth.token(),
    )
  } catch (failure) {
    if (
      failure instanceof ApiError &&
      [400, 403, 404, 422, 429].includes(failure.status)
    ) {
      pending.value = null
      firstMessage.value = ''
    }
    throw failure
  }
  if (signal.aborted) return
  if (question.value.trim() === pending.value.form.message) question.value = ''
  firstMessage.value = ''
  pending.value = null
  savedMessageId.value = null
  current.value = value
  clearDraftSelection()

  const version = selection
  try {
    await loadCurrent(version)
  } finally {
    if (
      !signal.aborted &&
      version === selection &&
      ['QUEUED', 'RUNNING'].includes(value.status)
    )
      void follow(value, version)
  }
}
function recover() {
  void run(async () => {
    if (!pending.value) return
    const value = await runReceipt(pending.value.form.clientRequestId, signal)
    if (question.value.trim() === pending.value.form.message)
      question.value = ''
    firstMessage.value = ''
    pending.value = null
    savedMessageId.value = null
    current.value = value
    await loadCurrent()
    if (['QUEUED', 'RUNNING'].includes(value.status))
      void follow(value, selection)
  })
}
function refreshRun() {
  void run(async () => {
    if (current.value) current.value = await getRun(current.value.id, signal)
    await loadCurrent()
  })
}
function cancel() {
  void run(async () => {
    if (!current.value) return
    current.value = await cancelRun(current.value.id, await auth.token())
    stopSubscription()
    await loadCurrent()
  })
}
function recordFact(environmentOnly = false) {
  void run(async () => {
    if (!task.value) return
    if (environmentOnly) {
      pendingContext.value ??= {
        taskId: task.value.id,
        form: {
          taskStateVersion: task.value.taskStateVersion,
          clientActionId: newRequestId(),
          ...(props.ticket ? {} : { supportContext: { ...context.value } }),
          ...(!props.ticket && !task.value.serviceItemId
            ? { serviceItemId: serviceItemId.value || null }
            : {}),
        },
      }
      const submission = pendingContext.value
      await taskMutation(
        async () =>
          changeContext(submission.taskId, submission.form, await auth.token()),
        () => {
          pendingContext.value = null
        },
      )
      pendingContext.value = null
    } else {
      pendingFact.value ??= {
        taskId: task.value.id,
        form: {
          taskStateVersion: task.value.taskStateVersion,
          clientActionId: newRequestId(),
          action: factAction.value,
          statement: statement.value,
          factKind: factKind.value,
          reportedConditions:
            factKind.value === 'OBSERVATION' && factAction.value !== 'RETRACT'
              ? [...reportedConditions.value]
              : [],
          predecessorFactId:
            factAction.value === 'ASSERT' ? null : factId.value,
        },
      }
      const submission = pendingFact.value
      await taskMutation(
        async () =>
          changeFacts(submission.taskId, submission.form, await auth.token()),
        () => {
          pendingFact.value = null
        },
      )
      pendingFact.value = null
      statement.value = ''
      reportedConditions.value = []
    }
    await loadCurrent()
  })
}
function rename() {
  void run(async () => {
    if (conversation.value) {
      conversation.value = await renameConversation(
        conversation.value.id,
        conversation.value.rowVersion,
        newName.value,
        await auth.token(),
      )
      await loadList()
    }
  })
}
function remove() {
  void run(async () => {
    if (pendingRevision.value || adoption.value || pendingCheck.value)
      throw new Error('请先查询未确认结果的原请求')
    if (!conversation.value) return
    await deleteConversation(
      conversation.value.id,
      conversation.value.rowVersion,
      await auth.token(),
    )
    stopSubscription()
    selection++
    conversation.value = null
    task.value = null
    tasks.value = []
    messages.value = []
    messageCursor.value = '0'
    messagesMore.value = false
    savedMessageId.value = null
    current.value = null
    facts.value = []
    turns.value = []
    clearDraftSelection()
    await loadList()
  })
}
function moreOptions(kind: 'services' | 'devices' | 'rooms') {
  void run(async () => {
    if (kind === 'services') {
      const value = await listServices(undefined, signal, servicePage.value + 1)
      services.value.push(...value.records)
      serviceTotal.value = value.total
      servicePage.value++
    } else if (kind === 'rooms') {
      const page = await listRooms(roomPage.value + 1, signal)
      rooms.value.push(...page.records)
      roomTotal.value = page.total
      roomPage.value++
    } else {
      const value = await listDevices(undefined, signal, devicePage.value + 1)
      devices.value.push(...value.records)
      deviceTotal.value = value.total
      devicePage.value++
    }
  })
}
function loadWorkspace() {
  void run(async () => {
    await loadList()
    if (!props.ticket) {
      const [s, d, roomList] = await Promise.all([
        listServices(undefined, signal),
        listDevices(undefined, signal),
        listRooms(1, signal),
      ])
      services.value = s.records
      rooms.value = roomList.records
      roomTotal.value = roomList.total
      devices.value = d.records
      serviceTotal.value = s.total
      deviceTotal.value = d.total
    }
  })
}
onMounted(loadWorkspace)
watch(
  () => auth.user?.ownerId,
  () => {
    stopSubscription()
    selection++
    conversation.value = null
    task.value = null
    tasks.value = []
    messages.value = []
    messageCursor.value = '0'
    messagesMore.value = false
    savedMessageId.value = null
    current.value = null
    turns.value = []
    facts.value = []
    resetDrafts()
    pending.value = null
    pendingCheck.value = false
    pendingCreate.value = null
    pendingTask.value = null
    pendingFact.value = null
    pendingContext.value = null
    pendingClose.value = null
  },
)

watch(selectedMode, () => {
  firstMessage.value = ''
  choosingRoom.value = false
  notice.value = ''
  drawer.value = null
  acceptedConversation.value = null
  stopSubscription()
  selection++
  conversation.value = null
  task.value = null
  current.value = null
  tasks.value = []
  facts.value = []
  turns.value = []
  messages.value = []
  messageCursor.value = '0'
  messagesMore.value = false
  conversations.value = []
  savedMessageId.value = null
  clearDraftSelection()
  conversationPage.value = 1
  void run(loadList)
})

function conversationPagePrevious() {
  conversationPage.value--
  void run(loadList)
}
function conversationPageNext() {
  conversationPage.value++
  void run(loadList)
}
function turnPagePrevious() {
  turnPage.value--
  void run(loadCurrent)
}
function turnPageNext() {
  turnPage.value++
  void run(loadCurrent)
}
function factPagePrevious() {
  factPage.value--
  void run(loadCurrent)
}
function factPageNext() {
  factPage.value++
  void run(loadCurrent)
}
</script>

<template>
  <section
    class="assistant-workspace"
    :class="{
      'ticket-assistant': ticket,
      'new-chat': !conversation && !firstMessage,
    }"
  >
    <header class="assistant-heading">
      <div class="chat-title">
        <component :is="ticket ? 'h2' : 'h1'">{{
          ticket ? '技术员助手' : '教学助手'
        }}</component>
        <p v-if="conversation">{{ conversation.title }}</p>
      </div>
      <div class="chat-actions">
        <ElButton text @click="drawer = 'history'">历史会话</ElButton>
        <ElButton v-if="conversation" text @click="drawer = 'details'"
          >会话详情</ElButton
        >
        <ElButton
          v-if="conversation || firstMessage"
          :disabled="selectionLocked || active"
          @click="resetChat"
          >新对话</ElButton
        >
      </div>
    </header>
    <ElAlert v-if="error" :title="error" type="error" :closable="false"
      ><ElButton
        v-if="!conversation && !pendingCreate"
        text
        @click="loadWorkspace"
        >重新读取会话和场所</ElButton
      ></ElAlert
    ><ElAlert
      v-if="notice"
      :title="notice"
      type="info"
      :closable="true"
      @close="notice = ''"
    />

    <ElDrawer
      :model-value="drawer === 'history'"
      title="历史会话"
      size="min(410px, 94vw)"
      @close="drawer = null"
    >
      <div class="drawer-content">
        <ElAlert v-if="error" :title="error" type="error" :closable="false" />
        <p v-if="!conversations.length">
          {{ busy ? '正在读取会话…' : '这里还没有会话。' }}
        </p>
        <button
          v-for="row in conversations"
          :key="row.id"
          class="history-item"
          :aria-current="row.id === conversation?.id"
          :disabled="selectionLocked"
          @click="select(row)"
        >
          {{ row.title }}
        </button>
        <div
          v-if="conversationPage > 1 || BigInt(conversationTotal) > 10n"
          class="toolbar"
        >
          <ElButton
            :disabled="conversationPage === 1 || busy"
            @click="conversationPagePrevious"
            >上一页</ElButton
          >
          <ElButton
            :disabled="
              BigInt(conversationPage * 10) >= BigInt(conversationTotal) || busy
            "
            @click="conversationPageNext"
            >下一页</ElButton
          >
        </div>
      </div>
    </ElDrawer>
    <div v-if="!conversation && !firstMessage" class="chat-welcome">
      <ServiceMark class="welcome-mark" />
      <h2>{{ ticket ? '这张工单需要排查什么？' : '上课遇到了什么问题？' }}</h2>
      <p>
        {{
          ticket
            ? '描述现场观察，核对工单事实与知识来源。'
            : '可以描述教室、设备和你看到的现象。'
        }}
      </p>
    </div>
    <div v-if="conversation || firstMessage || roomId" class="chat-thread">
      <ChatTranscript
        :key="conversation?.id ?? 'new'"
        :technician="!!ticket"
        :messages="messages"
        :current="current"
        :outgoing="firstMessage || pending?.form.message || ''"
        :more="messagesMore && !!conversation"
        :busy="busy"
        @more="run(() => loadMessages(true))"
      />
      <p v-if="choosingRoom" role="status" class="room-prompt">
        这是在哪间教室或机房？告诉我地点，就可以接着排查。
      </p>
      <details
        v-if="
          !conversation &&
          !ticket &&
          mode !== 'CONSULT' &&
          (choosingRoom || roomId)
        "
        :open="choosingRoom"
        class="context-picker"
      >
        <summary>
          {{
            roomId
              ? '已选场所 · ' +
                (rooms.find((r) => r.id === roomId)?.label ?? '扫码定位')
              : '选择教室或机房'
          }}
        </summary>
        <fieldset :disabled="busy || !!pendingCreate" class="room-fields">
          <label
            >教学场所<ElSelect
              v-model="roomId"
              filterable
              clearable
              @change="deviceId = null"
              ><ElOption
                v-for="room in rooms"
                :key="room.id"
                :value="room.id"
                :label="room.label" /></ElSelect></label
          ><ElButton
            v-if="BigInt(rooms.length) < BigInt(roomTotal)"
            :disabled="busy"
            @click="moreOptions('rooms')"
            >更多场所</ElButton
          ><label
            >设备（选填）<ElSelect v-model="deviceId" filterable clearable
              ><ElOption
                v-for="row in devices.filter(
                  (row) =>
                    row.status === 'ACTIVE' &&
                    (!roomId || row.roomId === roomId),
                )"
                :key="row.id"
                :value="row.id"
                :label="row.assetCode" /></ElSelect></label
          ><ElButton
            v-if="BigInt(services.length) < BigInt(serviceTotal)"
            :disabled="busy"
            @click="moreOptions('services')"
            >更多支持项目</ElButton
          ><ElButton
            v-if="BigInt(devices.length) < BigInt(deviceTotal)"
            :disabled="busy"
            @click="moreOptions('devices')"
            >更多设备</ElButton
          >
          <details>
            <summary>补充服务项目与故障环境</summary>
            <label
              >支持项目（可留空待分类）<ElSelect
                v-model="serviceItemId"
                filterable
                clearable
                ><ElOption
                  v-for="row in availableServices"
                  :key="row.item.id"
                  :value="row.item.id"
                  :label="row.item.serviceName" /></ElSelect></label
            ><SupportContextFields v-model="context" />
          </details>
        </fieldset>
      </details>
      <template v-if="conversation">
        <article v-if="current" class="reply-status" aria-live="polite">
          <div v-if="current.status !== 'SUCCEEDED'" class="status-line">
            <ServiceMark class="reply-mark" />
            <span>{{
              current.status === 'RUNNING'
                ? phaseNames[current.executionPhase]
                : statusNames[current.status]
            }}</span>
            <ElButton
              v-if="active"
              text
              size="small"
              :disabled="busy"
              @click="refreshRun"
              >查看进度</ElButton
            >
          </div>
          <ElAlert
            v-if="current.stale && !current.sourcesHidden"
            title="这段回答依据的是先前的环境。请确认当前情况后再继续排查。"
            type="warning"
            :closable="false"
          />
          <ElAlert
            v-if="current.sourcesHidden"
            title="当前来源或上下文已不可用，相关正文、引用和草稿已隐藏。"
            type="warning"
            :closable="false"
          />

          <ElAlert
            v-if="failureExplanation"
            :title="failureExplanation"
            type="warning"
            :closable="false"
          />

          <template
            v-if="
              current.status === 'SUCCEEDED' &&
              !current.sourcesHidden &&
              !current.stale
            "
            ><details v-if="ticket && task">
              <summary>整理为工单动作草稿</summary>
              <ElButton
                :disabled="busy || !current.structuredResult?.proposedRecord"
                @click="makeDraft('ADD_RECORD')"
                >形成处理记录草稿</ElButton
              ><ElButton
                :disabled="
                  busy || !current.structuredResult?.proposedResolution
                "
                @click="makeDraft('RESOLVE_TICKET')"
                >形成解决建议草稿</ElButton
              ><label
                >下次跟进时间<ElInput
                  v-model="draftFollowUp"
                  type="datetime-local"
                  :disabled="busy || !!pendingDraft" /></label
              ><ElButton
                :disabled="
                  busy ||
                  !draftFollowUp ||
                  !current.structuredResult?.checks.some(
                    (item) => item.checkKind === 'CLARIFICATION',
                  )
                "
                @click="makeDraft('REQUEST_INFORMATION')"
                >形成报障人补充请求草稿</ElButton
              >
            </details>
            <ElButton v-if="pendingDraft" :disabled="busy" @click="recoverDraft"
              >核对原草稿</ElButton
            ></template
          >
        </article>
        <TaskChecks
          v-if="task"
          :key="task.id"
          :task="task"
          :active="active"
          @saved="feedbackSaved"
          @resume="savedMessageId = $event"
          @pending="pendingCheck = $event"
        />
        <p v-if="savedMessageId">
          反馈已保存，可以接着排查。<ElButton
            :disabled="busy || active"
            @click="run(() => submitRun(true))"
            >继续诊断</ElButton
          >
        </p>
      </template>
    </div>
    <form class="chat-composer" @submit.prevent="submitMessage">
      <ElInput
        v-if="!firstMessage"
        ref="composer"
        v-model="question"
        type="textarea"
        :rows="2"
        maxlength="4000"
        aria-label="对话内容"
        :placeholder="
          conversation
            ? '继续描述情况，或告诉我检查结果…'
            : '例如：教室电脑连上了网络，但打不开课程网站…'
        "
        :disabled="busy || !!pending"
        @keydown="sendOnEnter"
      />
      <div class="composer-actions">
        <label
          v-if="!conversation && !ticket && !firstMessage"
          class="mode-choice"
        >
          <select
            v-model="selectedMode"
            aria-label="提问方式"
            :disabled="selectionLocked || active"
          >
            <option value="CUSTOMER_SELF_SERVICE">自助排障</option>
            <option value="CONSULT">普通咨询</option>
          </select>
        </label>
        <ElButton v-if="!ticket" text @click="reportDirectly"
          >直接报修</ElButton
        >
        <ElButton v-if="active" :disabled="busy" @click="cancel"
          >取消本轮</ElButton
        >
        <ElButton v-if="pending" :disabled="busy" @click="recover"
          >查看发送结果</ElButton
        >
        <ElButton
          type="primary"
          native-type="submit"
          :loading="busy"
          :disabled="
            active ||
            (selectionLocked && !pending && !pendingCreate) ||
            (!question.trim() && !firstMessage && !pending) ||
            (choosingRoom && !roomId)
          "
          >{{
            pending || pendingCreate
              ? '重试发送'
              : choosingRoom
                ? '继续排查'
                : '发送'
          }}</ElButton
        >
      </div>
    </form>
    <div v-if="!ticket && !conversation && !firstMessage" class="topic-list">
      <ElButton
        v-for="topic in topics"
        :key="topic"
        :disabled="busy || (!!question.trim() && !topics.includes(question))"
        @click="chooseTopic(topic)"
        >{{ topic }}</ElButton
      >
    </div>
    <template v-if="conversation">
      <ElDrawer
        :model-value="drawer === 'details'"
        title="会话详情"
        size="min(460px, 94vw)"
        @close="drawer = null"
      >
        <div class="drawer-content">
          <ElAlert v-if="error" :title="error" type="error" :closable="false" />
          <h3>{{ conversation.title }}</h3>
          <details v-if="task?.hypotheses.length" class="hypotheses">
            <summary>待验证假设 · {{ task.hypotheses.length }}</summary>
            <ul>
              <li v-for="h in task.hypotheses" :key="h.key">
                {{ h.statement }} · {{ hypothesisNames[h.status] }}
              </li>
            </ul>
          </details>
          <RunFeedback
            v-if="current && !active"
            :key="current.id"
            :run-id="current.id"
          />
          <details v-if="current">
            <summary>模型与工具调用</summary>
            <p>
              实际输入 Token：{{ current.inputTokens ?? '未知' }} · 输出
              Token：{{ current.outputTokens ?? '未知' }}
            </p>
            <ElButton :disabled="busy" @click="loadCalls"
              >查看逐次模型与只读工具调用</ElButton
            >
            <section v-if="calls">
              <p v-for="call in calls.modelCalls" :key="call.number">
                模型 {{ call.number }} · {{ call.requestedModel }} ·
                {{ call.status }} · 输入 {{ call.inputTokens ?? '未知' }} / 输出
                {{ call.outputTokens ?? '未知' }} · 估算费用
                {{ call.estimatedCost ?? '未知' }}
              </p>
              <p v-for="tool in calls.toolCalls" :key="tool.number">
                工具 {{ tool.number }} · {{ tool.name }} · {{ tool.status }} ·
                {{ tool.resultSummary ?? '摘要不可用' }}
              </p>
            </section>
          </details>
          <details>
            <summary>会话设置与排障目标</summary>
            <ElButton
              v-if="task"
              text
              :aria-expanded="historyOpen"
              @click="historyOpen = !historyOpen"
              >{{ historyOpen ? '收起任务历史' : '查看任务历史' }}</ElButton
            >
            <TaskEventHistory
              v-if="task && historyOpen"
              :key="task.id"
              :task-id="task.id"
            />
            <p>
              任务版本 {{ task?.taskStateVersion ?? '咨询无诊断任务' }} ·
              会话版本 {{ conversation.rowVersion
              }}<template v-if="current?.ticketRowVersion">
                · 本轮工单写版本 {{ current.ticketRowVersion }} · 诊断环境版本
                {{ current.diagnosisContextVersion ?? '未记录' }}</template
              >
            </p>
            <ElInput
              v-model="newName"
              aria-label="会话新名称"
              maxlength="100"
              placeholder="会话新名称"
            /><ElButton :disabled="busy || !newName" @click="rename"
              >改名</ElButton
            ><ElButton :disabled="selectionLocked" @click="remove"
              >删除本会话并结束活跃轮</ElButton
            >
            <section v-if="conversation.mode !== 'CONSULT'" class="panel">
              <h3>诊断任务</h3>
              <ElSelect
                :model-value="task?.id ?? ''"
                :disabled="selectionLocked || active"
                aria-label="诊断目标"
                @update:model-value="
                  (id) => {
                    const t = tasks.find((t) => t.id === id)
                    if (t) selectTask(t)
                  }
                "
                ><ElOption
                  v-for="t in tasks"
                  :key="t.id"
                  :label="t.goal"
                  :value="t.id"
              /></ElSelect>
              <ElButton
                :disabled="busy || taskPage === 1"
                @click="taskPageChange(-1)"
                >上一页任务</ElButton
              ><ElButton
                :disabled="busy || BigInt(taskPage * 10) >= BigInt(taskTotal)"
                @click="taskPageChange(1)"
                >下一页任务</ElButton
              >
              <p v-if="task">
                目标：{{ task.goal }} · 状态：{{ task.status }} · 环境版本
                {{ task.diagnosisContextVersion }}
              </p>

              <label
                >新目标<ElInput
                  v-model="goal"
                  maxlength="1000"
                  :disabled="!!pendingTask" /></label
              ><ElButton
                :disabled="
                  busy ||
                  active ||
                  !!pending ||
                  !!adoption ||
                  !!pendingRevision ||
                  pendingCheck ||
                  !!pendingFact ||
                  !!pendingContext ||
                  !!pendingClose
                "
                @click="newTask"
                >{{
                  pendingTask ? '核对并重试原任务创建' : '新建诊断任务'
                }}</ElButton
              >
              <template v-if="task"
                ><label
                  >实际结果或结束原因<ElInput
                    v-model="closeReason"
                    maxlength="2000"
                    :disabled="!!pendingClose"
                /></label>
                <ElButton
                  :disabled="busy || active"
                  @click="finishTask('report-outcome')"
                  >本人报告已恢复</ElButton
                ><ElButton
                  :disabled="busy || active"
                  @click="finishTask('close')"
                  >结束诊断</ElButton
                ><ElButton
                  :disabled="busy || active"
                  @click="finishTask('cancel')"
                  >取消任务</ElButton
                >
                <p v-if="task.outcomeNote">{{ task.outcomeNote }}</p>
              </template>
            </section>
            <ElButton :disabled="busy" @click="refreshRun"
              >查看最新状态</ElButton
            >
          </details>
          <details>
            <summary>历史运行</summary>
            <ul>
              <li v-for="value in turns" :key="value.id">
                <ElButton
                  link
                  :disabled="
                    selectionLocked ||
                    active ||
                    value.taskId !== (task?.id ?? null)
                  "
                  @click="
                    run(async () => {
                      current = await getRun(value.id, signal)
                    })
                  "
                  >{{ statusNames[value.status] }} ·
                  {{ value.question }}</ElButton
                >
              </li>
            </ul>
            <ElButton
              :disabled="turnPage === 1 || busy"
              @click="turnPagePrevious"
              >上一页运行</ElButton
            ><ElButton
              :disabled="BigInt(turnPage * 10) >= BigInt(turnTotal) || busy"
              @click="turnPageNext"
              >下一页运行</ElButton
            >
          </details>
          <details v-if="task">
            <summary>诊断事实、环境与交接</summary>
            <section
              v-if="
                !ticket && task.status === 'HANDED_OFF' && task.handoverTicketId
              "
            >
              <h3>为已交接工单预约上门</h3>
              <p>工单须已受理并填写服务地点，确认时重新核验时段和容量。</p>
              <ElButton :disabled="busy" @click="readSlots()"
                >读取可预约时段</ElButton
              >
              <ElSelect
                v-model="selectedSlot"
                :disabled="busy || !!pendingDraft"
                placeholder="选择上门时段"
              >
                <ElOption
                  v-for="slot in availableSlots"
                  :key="slot.id"
                  :value="slot.id"
                  :label="`${slot.serviceAreaCode} · ${new Date(slot.startsAt).toLocaleString()} · 余量 ${slot.capacity - slot.reservedCount}`"
                />
              </ElSelect>
              <ElButton
                :disabled="busy || slotPage === 1"
                @click="readSlots(slotPage - 1)"
                >上一页时段</ElButton
              >
              <ElButton
                :disabled="busy || BigInt(slotPage * 10) >= BigInt(slotTotal)"
                @click="readSlots(slotPage + 1)"
                >下一页时段</ElButton
              >
              <ElButton
                :disabled="busy || !selectedSlot"
                @click="makeDraft('BOOK_ONSITE')"
                >形成预约草稿</ElButton
              >
            </section>
            <h3>诊断事实与本人确认</h3>
            <ElButton
              v-if="!ticket"
              :disabled="
                busy ||
                active ||
                confirmed.length === 0 ||
                task.status === 'HANDED_OFF'
              "
              @click="makeDraft('CREATE_TICKET')"
              >用本人确认事实形成建单草稿</ElButton
            >
            <ElButton v-if="pendingDraft" :disabled="busy" @click="recoverDraft"
              >核对原草稿</ElButton
            >
            <ul>
              <li v-for="value in facts" :key="value.id">
                <ElTag>{{ sourceNames[value.sourceType] }}</ElTag>
                {{ factKindNames[value.factKind] }} ·
                {{
                  { ASSERT: '记录', CORRECT: '更正', RETRACT: '撤回' }[
                    value.operation
                  ]
                }}
                <span v-if="!value.active">已被更正或撤回</span>
                <span v-if="value.historicalEnvironment">旧环境待复核</span>
                <p class="preserve">
                  {{ value.statement ?? '来源已失效，正文隐藏' }}
                </p>
                <ElTag
                  v-for="condition in value.reportedConditions"
                  :key="condition"
                  type="warning"
                >
                  {{ safetyConditionNames[condition] }}
                </ElTag>
                <label
                  v-if="
                    !ticket &&
                    value.sourceType === 'USER_REPORT' &&
                    value.active &&
                    !value.historicalEnvironment &&
                    !value.sourcesHidden
                  "
                  ><input
                    v-model="confirmed"
                    type="checkbox"
                    :value="value.id"
                  />确认此反馈可用于交接草稿</label
                >
              </li>
            </ul>
            <ElButton
              :disabled="factPage === 1 || busy"
              @click="factPagePrevious"
              >上一页事实</ElButton
            ><ElButton
              :disabled="BigInt(factPage * 10) >= BigInt(factTotal) || busy"
              @click="factPageNext"
              >下一页事实</ElButton
            >
            <ElSelect v-model="factAction" :disabled="active"
              ><ElOption value="ASSERT" label="追加本人反馈" /><ElOption
                value="CORRECT"
                label="更正原事实" /><ElOption
                value="RETRACT"
                label="撤回原事实" /></ElSelect
            ><ElSelect v-model="factKind" :disabled="active"
              ><ElOption value="OBSERVATION" label="本人观察或反馈" /><ElOption
                value="ACTION_REPORT"
                label="本人明确报告已执行" /></ElSelect
            ><ElSelect
              v-if="factAction !== 'ASSERT'"
              v-model="factId"
              :disabled="active"
              placeholder="选择同会话前驱事实"
              ><ElOption
                v-for="value in facts.filter(
                  (value) => value.active && value.factKind === factKind,
                )"
                :key="value.id"
                :value="value.id"
                :label="value.statement ?? '受限事实'" /></ElSelect
            ><ElInput
              v-model="statement"
              :disabled="active"
              type="textarea"
              maxlength="2000"
              placeholder="更正或撤回请写明原因"
            />
            <label
              v-if="factKind === 'OBSERVATION' && factAction !== 'RETRACT'"
            >
              明确需要停止排查的情况（仅勾选实际遇到的情况）
              <ElSelect
                v-model="reportedConditions"
                multiple
                :disabled="active || !!pendingFact"
              >
                <ElOption
                  v-for="(label, code) in safetyConditionNames"
                  :key="code"
                  :value="code"
                  :label="label"
                />
              </ElSelect>
            </label>
            <ElButton
              :disabled="busy || active || !statement"
              @click="recordFact()"
              >保存补充说明</ElButton
            >
            <template v-if="!ticket && mode !== 'CONSULT'">
              <label v-if="!task.serviceItemId"
                >确认支持项目
                <ElSelect
                  v-model="serviceItemId"
                  filterable
                  clearable
                  :disabled="active || !!pendingContext"
                >
                  <ElOption
                    v-for="row in services"
                    :key="row.item.id"
                    :label="row.item.serviceName"
                    :value="row.item.id"
                  />
                </ElSelect>
              </label>
              <SupportContextFields
                v-model="context"
                :disabled="active"
              /><ElButton :disabled="busy || active" @click="recordFact(true)"
                >保存环境信息</ElButton
              ></template
            >
            <p v-else>
              技术会话的项目、设备和环境以当前工单为准，请通过工单动作修改。
            </p>
          </details>
        </div>
      </ElDrawer>
      <section v-if="draft" class="panel">
        <h3>
          待人工确认草稿 · 修订 {{ draft.revisionNumber }} · {{ draft.status }}
        </h3>
        <ElButton
          :disabled="
            busy ||
            !!adoption ||
            draft.status !== 'PENDING' ||
            (!draftChanged && !pendingRevision)
          "
          @click="saveDraftRevision"
          >{{
            pendingRevision ? '按原修订请求重试' : '保存编辑为新修订'
          }}</ElButton
        >
        <ElButton
          v-if="pendingRevision"
          :disabled="busy"
          @click="recoverRevision"
          >查询原修订请求</ElButton
        >
        <ElButton
          :disabled="
            busy ||
            !!adoption ||
            !!pendingRevision ||
            draft.status !== 'PENDING'
          "
          @click="withdrawCurrentDraft"
          >撤回当前修订</ElButton
        >
        <p>
          有效期至
          {{
            new Date(draft.expiresAt).toLocaleString('zh-CN', {
              timeZone: 'Asia/Shanghai',
            })
          }}。创建草稿未执行任何工单动作。
        </p>
        <template v-if="draft.purpose === 'CREATE_TICKET'"
          ><label
            >工单标题<ElInput
              v-model="draftContent.title"
              maxlength="100"
              :disabled="
                !!adoption || !!pendingRevision || draft?.status !== 'PENDING'
              " /></label
          ><label
            >确认现象<ElInput
              v-model="draftContent.symptom"
              type="textarea"
              :disabled="
                !!adoption || !!pendingRevision || draft?.status !== 'PENDING'
              " /></label
          ><label
            >本人明确报告的已执行操作<ElInput
              v-model="draftContent.attemptedActions"
              type="textarea"
              :disabled="
                !!adoption || !!pendingRevision || draft?.status !== 'PENDING'
              " /></label></template
        ><template v-else-if="draft.purpose === 'BOOK_ONSITE'">
          <p>
            工单：{{ draft.ticketId }}；时段：{{
              draft.content.slotId
            }}。确认后以实际预约回执为准。
          </p> </template
        ><template v-else
          ><label
            >人工编辑后的记录或结果<ElInput
              v-model="draftContent.content"
              type="textarea"
              :rows="5"
              :disabled="
                !!adoption || !!pendingRevision || draft?.status !== 'PENDING'
              " /></label
          ><label v-if="draft.purpose === 'REQUEST_INFORMATION'"
            >下次跟进时间（含时区）
            <ElInput
              v-model="draftContent.followUpAt"
              :disabled="
                !!adoption || !!pendingRevision || draft.status !== 'PENDING'
              "
            /> </label
          ><template v-if="draft.purpose === 'RESOLVE_TICKET'"
            ><ElSelect
              v-model="draftContent.resolutionType"
              :disabled="
                !!adoption || !!pendingRevision || draft?.status !== 'PENDING'
              "
              ><ElOption value="RESTORED" label="人工报告恢复" /><ElOption
                value="GUIDANCE"
                label="指导交付" /><ElOption
                value="REFERRED"
                label="转介" /></ElSelect
            ><ElInput
              v-model="draftContent.referralTarget"
              :disabled="
                !!adoption || !!pendingRevision || draft?.status !== 'PENDING'
              "
              placeholder="转介去向（转介必填）" /></template></template
        ><ElAlert
          v-if="ticket && draft.ticketRowVersion !== ticket.rowVersion"
          title="工单版本已改变，请核对新上下文；不会自动套用新版本或重新生成。"
          type="warning"
          :closable="false"
        /><ElButton
          :disabled="
            busy ||
            !!pendingSync ||
            adoptedRoot === draft.draftRootId ||
            (!!ticket && draft.ticketRowVersion !== ticket.rowVersion)
          "
          @click="adopt"
          >{{
            adoption ? '沿原工单动作键重试' : '确认当前已保存修订，提交正式动作'
          }}</ElButton
        ><ElButton v-if="adoption" :disabled="busy" @click="recoverAdoption"
          >核对原工单动作回执</ElButton
        >
        <ElButton :disabled="busy" @click="run(syncAdoption)"
          >核对正式回执并同步任务</ElButton
        >
        <p v-if="pendingSync">
          正式动作已提交，任务同步待核对；请勿重复创建动作。
        </p>
        <p v-if="adoptedRoot === draft.draftRootId">已核对正式回执。</p>
      </section>
    </template>
  </section>
</template>
<style scoped>
.assistant-workspace {
  display: grid;
  align-content: start;
  gap: 16px;
  min-width: 0;
}
.assistant-heading,
.chat-actions,
.composer-actions,
.topic-list,
.status-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.assistant-heading {
  justify-content: space-between;
  gap: 10px;
}
.assistant-heading :is(h1, h2) {
  font-size: clamp(20px, 2.2vw, 25px);
  margin: 0;
  letter-spacing: -0.035em;
}
.chat-title {
  min-width: 0;
  flex: 1;
}
.chat-title p {
  color: var(--desk-muted);
  font-size: 14px;
  margin: 5px 0 0;
  overflow-wrap: anywhere;
}
.chat-thread {
  display: grid;
  gap: 14px;
  align-content: start;
}
.assistant-workspace:not(.new-chat, .ticket-assistant) .chat-thread {
  min-height: min(44svh, 390px);
  padding-top: 16px;
}
.chat-actions {
  gap: 2px;
}
.chat-actions :deep(.el-button),
.topic-list :deep(.el-button),
.composer-actions :deep(.el-button) {
  margin: 0;
}
.chat-actions :deep(.el-button) {
  padding-inline: 11px;
}
.chat-welcome {
  padding: clamp(38px, 10vh, 105px) 0 5px;
  text-align: center;
}
.welcome-mark {
  --mark-size: 54px;
  box-shadow: 0 5px 16px #57479a1c;
}
.chat-welcome h2 {
  font-size: clamp(23px, 3.1vw, 35px);
  margin: 16px 0 7px;
  line-height: 1.35;
  letter-spacing: -0.04em;
}
.chat-welcome p,
.room-prompt {
  color: var(--desk-muted);
  margin: 0;
}
.topic-list {
  justify-content: center;
  gap: 9px;
}
.topic-list :deep(.el-button) {
  border-radius: 999px;
  background: transparent;
  font-weight: 400;
}
.topic-list :deep(.el-button:hover) {
  color: var(--desk-accent-text);
  background: var(--desk-accent-soft);
}
.chat-composer {
  padding: 12px 14px;
  background: var(--desk-paper);
  border: 1px solid #d8d3e2;
  border-radius: 23px;
  box-shadow: 0 5px 24px #4740600c;
}
.chat-composer:focus-within {
  border-color: var(--desk-accent);
  box-shadow: 0 0 0 3px #66549415;
}
.chat-composer :deep(textarea.el-textarea__inner) {
  box-shadow: none;
  resize: vertical;
  font: inherit;
  line-height: 1.65;
  padding: 4px 5px;
}
.composer-actions {
  justify-content: flex-end;
  gap: 6px;
  margin-top: 8px;
}
.composer-actions :deep(.el-button--primary) {
  border-radius: 999px;
  padding-inline: 21px;
}
.mode-choice {
  margin: 0 auto 0 0;
}
.mode-choice select {
  background: var(--desk-rail);
  border: 0;
  color: var(--desk-muted);
  border-radius: 12px;
  padding: 6px 8px;
  font: inherit;
  font-size: 13px;
}
.room-fields {
  border: 0;
  padding: 0;
  margin: 0;
}
.context-picker,
.drawer-content details,
.reply-status > details {
  border: 1px solid var(--desk-border);
  background: white;
  border-radius: 16px;
  padding: 11px 15px;
  min-width: 0;
}
.drawer-content {
  display: grid;
  gap: 12px;
  align-content: start;
  overflow-wrap: anywhere;
}
.drawer-content h3,
.drawer-content p:first-child {
  margin: 0;
}
.drawer-content summary {
  cursor: pointer;
  font-weight: 550;
}
.drawer-content details[open] > summary,
.context-picker[open] > summary {
  margin-bottom: 12px;
}
.history-item {
  text-align: start;
  border: 0;
  border-radius: 13px;
  background: var(--desk-rail);
  color: var(--desk-text);
  font: inherit;
  cursor: pointer;
  padding: 12px 16px;
}
.history-item:hover,
.history-item[aria-current='true'] {
  background: var(--desk-accent-soft);
  color: var(--desk-accent-text);
}
.reply-status:empty,
.reply-status:not(:has(> *)) {
  display: none;
}
.reply-mark {
  --mark-size: 28px;
}
.status-line,
.room-prompt {
  font-size: 14px;
}
.room-prompt {
  padding: 10px 0 0;
}
.ticket-assistant .chat-welcome {
  padding: 22px 0 0;
}
.ticket-assistant .chat-welcome h2 {
  font-size: 21px;
}
@media (max-width: 600px) {
  .chat-actions {
    gap: 0;
  }
  .assistant-workspace {
    gap: 13px;
  }
  .chat-welcome {
    padding-top: 36px;
  }
  .topic-list {
    gap: 6px;
  }
  .topic-list :deep(.el-button) {
    font-size: 12px;
    padding-inline: 10px;
  }
}
</style>
