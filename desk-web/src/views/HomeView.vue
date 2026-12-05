<script setup lang="ts">
import { computed, inject, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { ElAlert, ElButton, ElSkeleton } from 'element-plus'
import { getOverview, getTicket, listTickets } from '../api/ticket/ticketApi'
import { statusNames } from '../api/ticket/types'
import type { Ticket, Overview } from '../api/ticket/types'
import { useOperation } from '../composables/useOperation'
import { hasWorkspaceAccess, TICKET_ROLES } from '../router/workspaceAccess'
import { useAuthStore } from '../stores/authStore'
import TicketQueueTable from './ticket/TicketQueueTable.vue'
import { acceptanceTicketKey } from '../composables/useAcceptanceWorkspace'
import { STAFF_TICKET_NEXT } from './ticket/ticketPresentation'

const auth = useAuthStore()
const canReadTickets = computed(() =>
  hasWorkspaceAccess(auth.user, TICKET_ROLES),
)
const overview = ref<Overview | null>(null)
const priority = ref<Ticket[]>([])
const { busy, error, run, signal } = useOperation()
const acceptanceTicketId = inject(acceptanceTicketKey)
const acceptanceTicket = ref<Ticket | null>(null)
const acceptanceError = ref(false)
watch(
  () => acceptanceTicketId?.value,
  async (id, _previous, onCleanup) => {
    acceptanceTicket.value = null
    acceptanceError.value = false
    if (!id) return
    const request = new AbortController()
    onCleanup(() => request.abort())
    try {
      const result = await getTicket(id, request.signal)
      if (!request.signal.aborted) acceptanceTicket.value = result.ticket
    } catch {
      if (!request.signal.aborted) acceptanceError.value = true
    }
  },
  { immediate: true },
)
const states = [
  { label: '待受理', key: 'submitted', query: { status: 'SUBMITTED' } },
  { label: '受理超期', key: 'overdue', query: { overdue: '1' } },
  { label: '处理中', key: 'processing', query: { status: 'PROCESSING' } },
  { label: '待确认', key: 'resolved', query: { status: 'RESOLVED' } },
] as const
async function load() {
  if (!canReadTickets.value) return
  await run(async () => {
    const [summary, pending] = await Promise.all([
      getOverview(signal),
      listTickets({ pageNum: 1, pageSize: 5, status: 'SUBMITTED' }, signal),
    ])
    overview.value = summary
    priority.value = pending.records
  })
}

onMounted(load)
</script>

<template>
  <main class="home">
    <div class="page-heading">
      <div>
        <h1>值班概览</h1>
        <p>教学现场的受理期限与工单进展</p>
      </div>
    </div>
    <ElAlert v-if="error" :title="error" type="error" :closable="false">
      <ElButton text size="small" @click="load">重新加载</ElButton>
    </ElAlert>
    <ElSkeleton
      v-if="busy && !overview && !priority.length"
      class="overview-loading"
      :rows="3"
      animated
    />
    <template v-if="canReadTickets && !busy && !error">
      <div v-if="overview" class="metrics overview-metrics">
        <RouterLink
          v-for="state in states"
          :key="state.key"
          :to="{ name: 'tickets', query: state.query }"
        >
          <span>{{ state.label }}</span>
          <strong>{{ overview[state.key] }}</strong>
        </RouterLink>
      </div>
      <div
        class="home-columns"
        :class="{ 'with-acceptance': acceptanceTicketId }"
      >
        <section class="home-queue" aria-labelledby="priority-heading">
          <div class="queue-heading">
            <h2 id="priority-heading">待受理工单</h2>
            <RouterLink :to="{ name: 'tickets' }">{{
              '查看值班队列'
            }}</RouterLink>
          </div>
          <TicketQueueTable
            v-if="priority.length"
            :rows="priority"
            :customer="false"
            compact
          />
          <p v-else class="queue-empty">当前没有待受理工单。</p>
        </section>
        <section
          v-if="acceptanceTicketId"
          class="home-queue acceptance-card"
          aria-labelledby="acceptance-heading"
        >
          <div class="queue-heading">
            <h2 id="acceptance-heading">验收工单</h2>
            <span class="acceptance-label">校园演示学校</span>
          </div>
          <div v-if="acceptanceTicket" class="acceptance-body">
            <strong>{{ acceptanceTicket.title }}</strong>
            <span class="subtle"
              >{{ acceptanceTicket.ticketNo }} ·
              {{ statusNames[acceptanceTicket.status] }}</span
            >
            <p>{{ STAFF_TICKET_NEXT[acceptanceTicket.status] }}</p>
            <RouterLink
              class="button-link"
              :to="{
                name: 'ticket-detail',
                params: { id: acceptanceTicket.id },
              }"
              >打开工单</RouterLink
            >
          </div>
          <p v-else class="queue-empty">
            {{
              acceptanceError ? '暂时无法读取验收工单。' : '正在读取验收工单。'
            }}
          </p>
        </section>
      </div>
    </template>
  </main>
</template>

<style scoped>
.home {
  max-width: 1180px;
}
.overview-metrics {
  margin-top: 15px;
}
.overview-metrics a {
  display: grid;
  gap: 5px;
  padding: 13px 15px;
  background: var(--desk-paper);
  border: 1px solid var(--desk-border);
  border-radius: 10px;
  text-decoration: none;
}
.overview-metrics a:hover {
  border-color: var(--desk-accent);
}
.overview-metrics strong {
  margin: 0;
  color: var(--desk-text);
}
.home-queue {
  margin-top: 20px;
  border: 1px solid var(--desk-border);
  border-radius: 12px;
  background: var(--desk-paper);
  overflow: hidden;
}
.home-columns {
  display: grid;
  gap: 16px;
  align-items: start;
}
.home-columns.with-acceptance {
  grid-template-columns: minmax(0, 1.7fr) minmax(240px, 1fr);
}
.acceptance-body {
  display: grid;
  gap: 7px;
  padding: 0 15px 15px;
}
.acceptance-body p {
  margin: 0;
}
.acceptance-body a {
  justify-self: start;
}
.acceptance-label {
  color: var(--desk-accent-text);
  background: var(--desk-accent-soft);
  padding: 3px 7px;
  border-radius: 8px;
  font-size: 12px;
}
.queue-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 12px 15px;
}
.queue-heading h2 {
  margin: 0;
  font-size: 17px;
}
.queue-heading a {
  font-size: 13px;
}
.queue-empty {
  padding: 0 15px 13px;
  margin: 0;
  color: var(--desk-muted);
}
.overview-loading {
  margin-top: 22px;
}
@media (max-width: 980px) {
  .home-columns.with-acceptance {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
