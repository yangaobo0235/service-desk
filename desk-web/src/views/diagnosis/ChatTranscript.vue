<script setup lang="ts">
import ServiceMark from '../../components/ServiceMark.vue'
import { computed, nextTick, ref, watch } from 'vue'
import { ElAlert, ElButton } from 'element-plus'
import type { listMessages } from '../../api/diagnosis/conversationApi'
import { getRun, type Run } from '../../api/diagnosis/runApi'
import { originalLink } from '../../api/knowledge/knowledgeApi'
import { useOperation } from '../../composables/useOperation'

/** 对话按消息顺序展示，引用沿原运行读取，历史反馈与当前问题保持可辨。 @author yangaobo */
const props = defineProps<{
  messages: Awaited<ReturnType<typeof listMessages>>['records']
  current: Run | null
  technician: boolean
  outgoing: string
  more: boolean
  busy: boolean
}>()
defineEmits<{ more: [] }>()
const { busy: reading, error, run, signal } = useOperation()
const evidence = ref<Run | null>(null)
const restrictedRuns = ref(new Set<string>())

const scroller = ref<HTMLElement>()
const following = ref(true)
const visible = computed(() => {
  const rows = props.messages.map((m) => ({
    id: m.id,
    role: m.role,
    body:
      m.sourcesHidden ||
      (m.role === 'ASSISTANT' &&
        m.runId === props.current?.id &&
        props.current.sourcesHidden) ||
      (m.runId !== null && restrictedRuns.value.has(m.runId))
        ? null
        : m.content,
    runId: m.runId,
  }))
  const r = props.current
  if (r && !rows.some((m) => m.id === r.inputMessageId))
    rows.push({
      id: r.inputMessageId,
      role: 'USER',
      body: r.question,
      runId: null,
    })
  if (r?.answer && !rows.some((m) => m.runId === r.id))
    rows.push({
      id: r.id,
      role: 'ASSISTANT',
      body: r.sourcesHidden ? null : r.answer,
      runId: r.id,
    })
  return rows
})
const showing = computed(() => evidence.value ?? props.current)
watch(
  () => [props.messages, props.current?.id, props.current?.sourcesHidden],
  () => {
    evidence.value = null
    error.value = ''
    if (props.current?.sourcesHidden) restrictedRuns.value.add(props.current.id)
  },
)
function sources(id: string) {
  evidence.value = null
  const rows = props.messages
  void run(async () => {
    const value = await getRun(id, signal)
    if (!signal.aborted && rows === props.messages) {
      evidence.value = value
      if (value.sourcesHidden) restrictedRuns.value.add(id)
      else restrictedRuns.value.delete(id)
    }
  })
}
function scrollLatest() {
  if (scroller.value) scroller.value.scrollTop = scroller.value.scrollHeight
}
function checkScroll() {
  const el = scroller.value
  if (el)
    following.value = el.scrollHeight - el.scrollTop - el.clientHeight < 30
}
watch(
  () => [visible.value, props.outgoing],
  async () => {
    if (following.value) {
      await nextTick()
      scrollLatest()
    }
  },
)
</script>
<template>
  <div v-if="visible.length || outgoing" class="transcript-wrap">
    <div
      ref="scroller"
      class="transcript"
      aria-label="对话消息"
      @scroll="checkScroll"
    >
      <article
        v-for="m in visible"
        :key="m.id"
        class="turn"
        :class="{ mine: m.role === 'USER' }"
      >
        <div class="speaker" :class="{ 'sr-only': m.role === 'USER' }">
          <ServiceMark v-if="m.role === 'ASSISTANT'" class="speaker-mark" />
          <small>{{
            m.role === 'USER'
              ? '我'
              : m.role === 'ASSISTANT'
                ? technician
                  ? '技术员助手'
                  : '教学助手'
                : '系统'
          }}</small>
        </div>
        <p class="preserve">{{ m.body ?? '来源已失效，正文已隐藏' }}</p>
        <template v-if="m.role === 'ASSISTANT' && m.body && m.runId">
          <template v-if="showing?.id === m.runId && !showing.sourcesHidden">
            <details
              v-for="cite in showing.citations"
              :key="cite.sourceUsageId"
            >
              <summary>来源 {{ cite.number }} · {{ cite.title }}</summary>
              <small>{{ cite.location }}</small>
              <blockquote>{{ cite.excerpt }}</blockquote>
              <a
                v-if="cite.documentId"
                :href="
                  originalLink(cite.documentId, showing.id, cite.sourceUsageId)
                "
                target="_blank"
                rel="noopener noreferrer"
                >打开原文</a
              >
            </details>
          </template>
          <ElButton v-else text :disabled="reading" @click="sources(m.runId)"
            >查看本轮来源</ElButton
          >
        </template>
      </article>
      <article v-if="outgoing" class="turn mine">
        <small>我 · 待发送</small>
        <p class="preserve">{{ outgoing }}</p>
      </article>
    </div>
    <ElAlert v-if="error" type="error" :title="error" :closable="false" />
    <ElButton v-if="more" text :disabled="busy" @click="$emit('more')"
      >继续读取历史消息</ElButton
    >
    <ElButton v-if="!following" text @click="scrollLatest"
      >回到最新消息</ElButton
    >
  </div>
</template>
<style scoped>
.transcript {
  display: flex;
  flex-direction: column;
  gap: 22px;
  max-height: 65svh;
  overflow-y: auto;
  padding: 6px 3px;
  scrollbar-width: thin;
}
.turn {
  align-self: flex-start;
  max-width: min(96%, 68ch);
}
.speaker {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 9px;
}
.speaker-mark {
  --mark-size: 28px;
}
.turn small {
  font-weight: 550;
  color: var(--desk-muted);
  font-size: 13px;
}
.turn p {
  margin: 0;
  line-height: 1.85;
}
.mine {
  align-self: flex-end;
  max-width: 84%;
  background: #eeebf7;
  border-radius: 20px 20px 7px 20px;
  padding: 10px 16px;
}
.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
}
.turn details {
  margin: 10px 0 0;
  background: var(--desk-rail);
  border-radius: 13px;
  padding: 7px 12px;
  font-size: 13px;
}
.turn details[open] {
  padding-bottom: 12px;
}
.turn details small {
  display: block;
  margin-top: 7px;
}
.turn blockquote {
  margin: 8px 0;
  padding-left: 11px;
  border-left: 2px solid #bab1d5;
  white-space: pre-wrap;
}
</style>
