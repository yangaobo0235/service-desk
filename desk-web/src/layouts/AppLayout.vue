<script setup lang="ts">
import { computed, onMounted, provide, ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import {
  ElAlert,
  ElButton,
  ElDropdown,
  ElDropdownMenu,
  ElDropdownItem,
} from 'element-plus'
import ServiceMark from '../components/ServiceMark.vue'
import { ROLE_LABELS } from '../api/auth/types'
import { useAuthStore } from '../stores/authStore'
import { useOperation } from '../composables/useOperation'
import {
  hasWorkspaceAccess,
  STAFF_ROLES,
  WORKSPACE_SECTIONS,
} from '../router/workspaceAccess'
import { knowledgeRevisionKey } from '../router/knowledgeRevision'
import {
  acceptanceTicketKey,
  useAcceptanceWorkspace,
} from '../composables/useAcceptanceWorkspace'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const { run, error, busy } = useOperation()
const perspectives = [
  { value: 'customer', label: '师生端' },
  { value: 'staff', label: '运维端' },
] as const
const menuOpen = ref(false)
const customer = computed(() => auth.has('CUSTOMER_USER'))
const roleLabel = computed(() =>
  STAFF_ROLES.every((role) => auth.has(role))
    ? '全角色工作台'
    : auth.user?.roles.map((role) => ROLE_LABELS[role]).join(' · '),
)
const routes = new Map(router.getRoutes().map(({ name, meta }) => [name, meta]))
const sections = computed(() =>
  WORKSPACE_SECTIONS.flatMap((section) => {
    const links = section.entries.flatMap((name) => {
      const meta = routes.get(name)
      if (!meta?.title || !hasWorkspaceAccess(auth.user, meta.roles)) return []
      return [
        { name, title: (customer.value && meta.customerTitle) || meta.title },
      ]
    })
    if (!links.length) return []
    return [
      {
        id: section.id,
        title:
          customer.value && 'customerTitle' in section
            ? section.customerTitle
            : section.title,
        links,
      },
    ]
  }),
)
const revision = ref<string>()
provide(knowledgeRevisionKey, revision)
watch(
  () => route.fullPath,
  () => {
    const document = route.query.document
    revision.value =
      typeof document === 'string' && /^[0-9a-f]{32}$/.test(document)
        ? document
        : undefined
  },
  { immediate: true },
)
const acceptance = useAcceptanceWorkspace()
const acceptanceView = acceptance.view
provide(acceptanceTicketKey, acceptance.ticket)
onMounted(acceptance.load)
watch([acceptanceView, () => route.fullPath], acceptance.rememberTicket)

function switchView() {
  void run(async () => acceptance.change(await auth.token()))
}

function logout() {
  void run(async () => {
    if (acceptanceView.value) {
      await acceptance.leave(await auth.token())
      auth.clear()
    } else {
      await auth.signOut()
    }
    await router.replace({ name: 'login' })
  })
}
</script>

<template>
  <div class="workspace">
    <a class="skip-link" href="#workspace-content">跳到页面内容</a>
    <aside class="workspace-sidebar">
      <div class="sidebar-heading">
        <div class="workspace-brand">
          <ServiceMark />
          <span class="brand-copy">
            <strong>校园教学服务台</strong>
            <small>{{ customer ? '师生服务' : '运维工作区' }}</small>
          </span>
        </div>
        <ElButton
          class="mobile-menu"
          :aria-expanded="menuOpen"
          aria-controls="workspace-nav"
          @click="menuOpen = !menuOpen"
          >{{ menuOpen ? '收起导航' : '展开导航' }}</ElButton
        >
      </div>
      <nav
        id="workspace-nav"
        class="workspace-nav"
        :data-expanded="menuOpen"
        aria-label="工作台导航"
      >
        <section v-for="group in sections" :key="group.id" class="nav-group">
          <h2>{{ group.title }}</h2>
          <RouterLink
            v-for="link in group.links"
            :key="link.name"
            :to="{
              name: link.name,
              query:
                group.id === 'knowledge-admin' &&
                link.name !== 'evaluation' &&
                revision
                  ? { document: revision }
                  : {},
            }"
            :class="{
              'section-active':
                route.name === link.name ||
                (route.name === 'ticket-detail' &&
                  link.name ===
                    (route.query.from === 'assigned'
                      ? 'assigned-tickets'
                      : 'tickets')) ||
                (route.name === 'report' && link.name === 'diagnosis'),
            }"
            @click="menuOpen = false"
            >{{ link.title }}</RouterLink
          >
        </section>
      </nav>
    </aside>
    <div class="workspace-body">
      <header class="workspace-topbar">
        <div class="workspace-location">
          <div
            v-if="acceptanceView"
            class="workspace-switch"
            aria-label="工作区"
          >
            <button
              v-for="choice in perspectives"
              :key="choice.value"
              type="button"
              :aria-pressed="acceptanceView === choice.value"
              :disabled="busy || acceptanceView === choice.value"
              @click="switchView"
            >
              {{ choice.label }}
            </button>
          </div>
          <span v-else class="perspective">{{
            customer ? '师生端' : '运维端'
          }}</span>
        </div>
        <div class="workspace-utilities">
          <ElDropdown trigger="click" placement="bottom-end">
            <button type="button" class="account-trigger" aria-label="账号菜单">
              <span class="account-mark">{{
                auth.user?.displayName.slice(0, 1)
              }}</span>
              <span class="account-name">{{ auth.user?.displayName }}</span>
              <span class="chevron" aria-hidden="true"></span>
            </button>
            <template #dropdown
              ><ElDropdownMenu>
                <ElDropdownItem disabled>{{ roleLabel }}</ElDropdownItem>
                <ElDropdownItem
                  divided
                  @click="router.push({ name: 'password' })"
                  >修改密码</ElDropdownItem
                >
                <ElDropdownItem :disabled="busy" @click="logout"
                  >退出登录</ElDropdownItem
                >
              </ElDropdownMenu></template
            >
          </ElDropdown>
        </div>
      </header>
      <div id="workspace-content" class="workspace-content">
        <ElAlert v-if="error" :title="error" type="error" :closable="false" />
        <RouterView :key="auth.user?.ownerId + route.fullPath" />
      </div>
    </div>
  </div>
</template>

<style scoped>
.workspace {
  display: grid;
  grid-template-columns: 216px minmax(0, 1fr);
  min-height: 100vh;
}
.workspace-sidebar {
  position: sticky;
  top: 0;
  height: 100vh;
  overflow: auto;
  display: flex;
  flex-direction: column;
  padding: 18px 14px 12px;
  border-inline-end: 1px solid var(--desk-border);
  background: var(--desk-rail);
}
.sidebar-heading,
.workspace-brand,
.workspace-topbar,
.workspace-utilities {
  display: flex;
  align-items: center;
}
.sidebar-heading,
.workspace-topbar {
  justify-content: space-between;
  gap: 14px;
}
.workspace-brand {
  gap: 9px;
  padding: 4px 4px 8px;
  color: var(--desk-text);
  text-decoration: none;
  font-weight: 740;
  white-space: nowrap;
}
.brand-copy {
  display: grid;
  line-height: 1.35;
}
.brand-copy small {
  color: var(--desk-muted);
  font-weight: 500;
}
.mobile-menu {
  display: none;
}
.workspace-nav {
  display: grid;
  gap: 5px;
  padding-block: 22px;
}
.workspace-nav a {
  padding: 8px 10px;
  color: var(--desk-muted);
  border: 1px solid transparent;
  border-radius: 12px;
  font-size: 14px;
  text-decoration: none;
}
.workspace-nav a:hover {
  background: var(--desk-accent-soft);
}
.workspace-nav .section-active {
  background: var(--desk-accent-soft);
  border-color: transparent;
  color: var(--desk-accent-text);
  font-weight: 700;
}
.workspace-body {
  min-width: 0;
  background: var(--desk-canvas);
}
.workspace-topbar {
  min-height: 64px;
  padding: 8px var(--desk-gutter);
  background: var(--desk-paper);
  border-bottom: 1px solid var(--desk-border);
}
.workspace-location {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 14px;
}
.perspective {
  color: var(--desk-muted);
  font-weight: 550;
}
.workspace-utilities {
  gap: 14px;
  flex-wrap: wrap;
}
.workspace-switch {
  display: flex;
  gap: 3px;
  padding: 3px;
  background: var(--desk-rail);
  border-radius: 999px;
}
.workspace-switch button {
  border: 0;
  background: transparent;
  padding: 6px 15px;
  font: inherit;
  color: var(--desk-muted);
  border-radius: 999px;
  cursor: pointer;
}
.workspace-switch button[aria-pressed='true'] {
  background: white;
  color: var(--desk-accent-text);
  box-shadow: 0 1px 4px #48456c26;
  font-weight: 650;
}
.account-trigger {
  display: flex;
  gap: 8px;
  align-items: center;
  border: 1px solid var(--desk-border);
  border-radius: 999px;
  background: white;
  color: var(--desk-text);
  font: inherit;
  font-size: 14px;
  padding: 4px 13px 4px 5px;
  cursor: pointer;
}
.account-mark {
  display: grid;
  place-items: center;
  width: 29px;
  height: 29px;
  border-radius: 50%;
  background: var(--desk-accent-soft);
  color: var(--desk-accent-text);
  font-weight: 650;
}
.account-name {
  max-width: 12ch;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.chevron {
  width: 6px;
  height: 6px;
  transform: rotate(45deg);
  border: solid currentColor;
  border-width: 0 1.5px 1.5px 0;
  margin: 0 1px 3px 2px;
}
.workspace-content {
  padding-inline: var(--desk-gutter);
}
.nav-group {
  display: grid;
  gap: 2px;
}
.nav-group h2 {
  font-size: 12px;
  font-weight: 600;
  color: var(--desk-muted);
  margin: 10px 10px 3px;
}
.skip-link {
  position: absolute;
  inset-inline-start: 12px;
  top: 8px;
  z-index: 3;
  background: var(--desk-paper);
  padding: 6px;
}
.skip-link:not(:focus) {
  clip-path: inset(50%);
}
@media (max-width: 760px) {
  .workspace {
    grid-template-columns: minmax(0, 1fr);
  }
  .workspace-sidebar {
    position: static;
    height: auto;
    padding: 8px var(--desk-gutter);
    border-inline-end: 0;
  }
  .workspace-topbar {
    min-height: 44px;
  }
  .workspace-nav:not([data-expanded='true']) {
    display: none;
  }
  .workspace-nav {
    padding-block: 9px;
  }
  .workspace-nav {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
  }
  .mobile-menu {
    display: inline-flex;
  }
}
</style>
