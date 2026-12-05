<script setup lang="ts">
import { ElAlert, ElButton, ElDrawer } from 'element-plus'
import type { Conversation } from '../../api/diagnosis/conversationApi'

/** 当前工作区的会话历史；选中和翻页由持有会话状态的页面执行。 @author yangaobo */
defineProps<{
  open: boolean
  conversations: Conversation[]
  selectedId?: string
  conversationPage: number
  conversationTotal: string
  error: string
  busy: boolean
  selectionLocked: boolean
}>()
const emit = defineEmits<{
  close: []
  select: [conversation: Conversation]
  previous: []
  next: []
}>()
</script>

<template>
  <ElDrawer
    :model-value="open"
    title="历史会话"
    size="min(410px, 94vw)"
    @close="emit('close')"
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
        :aria-current="row.id === selectedId"
        :disabled="selectionLocked"
        @click="emit('select', row)"
      >
        {{ row.title }}
      </button>
      <div
        v-if="conversationPage > 1 || BigInt(conversationTotal) > 10n"
        class="toolbar"
      >
        <ElButton
          :disabled="conversationPage === 1 || busy"
          @click="emit('previous')"
          >上一页</ElButton
        >
        <ElButton
          :disabled="
            BigInt(conversationPage * 10) >= BigInt(conversationTotal) || busy
          "
          @click="emit('next')"
          >下一页</ElButton
        >
      </div>
    </div>
  </ElDrawer>
</template>

<style scoped>
.drawer-content {
  display: grid;
  gap: 12px;
  align-content: start;
  overflow-wrap: anywhere;
}
.drawer-content p:first-child {
  margin: 0;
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
</style>
