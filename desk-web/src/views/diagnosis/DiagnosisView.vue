<script setup lang="ts">
import { useRoute } from 'vue-router'
import { useIntakeStore } from '../../stores/intakeStore'
import { useAuthStore } from '../../stores/authStore'
import DiagnosisPanel from './DiagnosisPanel.vue'

const description = useIntakeStore().take(
  useAuthStore().user?.ownerId,
  'diagnosis',
)
const route = useRoute()
const room = route.query.roomId
const initialRoom =
  typeof room === 'string' && /^[0-9a-f]{32}$/.test(room) ? room : undefined
</script>
<template>
  <main class="teaching-assistant">
    <DiagnosisPanel
      :initial-room="initialRoom"
      :initial-message="description"
    />
  </main>
</template>
<style scoped>
.teaching-assistant {
  max-width: 790px;
}
</style>
