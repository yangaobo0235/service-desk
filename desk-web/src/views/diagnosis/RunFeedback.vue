<script setup lang="ts">
import { ref } from 'vue'
import { ElAlert, ElButton, ElInput, ElSelect, ElOption } from 'element-plus'
import { useOperation } from '../../composables/useOperation'
import { useAuthStore } from '../../stores/authStore'
import { ApiError } from '../../api/http'
import {
  putFeedback,
  getFeedback,
  type Feedback,
} from '../../api/diagnosis/feedbackApi'
/** 每轮单独读取、提交和恢复本人的评价，切换运行即释放请求。 @author yangaobo */
const props = defineProps<{ runId: string }>()
const auth = useAuthStore()
const { busy, error, run, signal } = useOperation()
const feedback = ref<Feedback | null>(null),
  feedbackComment = ref('')
const feedbackAdoption = ref<Feedback['adoption']>('NOT_USED')
const feedbackCategory = ref<NonNullable<Feedback['issueCategory']>>('OTHER')
const feedbackReady = ref(false)
const pendingFeedback = ref<{
  runId: string
  body: Parameters<typeof putFeedback>[1]
} | null>(null)
async function readFeedback() {
  const value = await getFeedback(props.runId, signal)
  if (signal.aborted) return
  feedback.value = value
  feedbackComment.value = value?.comment ?? ''
  feedbackAdoption.value = value?.adoption ?? 'NOT_USED'
  feedbackCategory.value = value?.issueCategory ?? 'OTHER'
  pendingFeedback.value = null
  feedbackReady.value = true
}
function rate(helpful: boolean) {
  void run(async () => {
    if (!feedbackReady.value) return
    pendingFeedback.value ??= {
      runId: props.runId,
      body: {
        rating: helpful ? 'HELPFUL' : 'UNHELPFUL',
        adoption: feedbackAdoption.value,
        issueCategory: helpful ? null : feedbackCategory.value,
        comment: feedbackComment.value || null,
        ...(feedback.value ? { rowVersion: feedback.value.rowVersion } : {}),
      },
    }
    const submission = pendingFeedback.value
    try {
      const saved = await putFeedback(
        submission.runId,
        submission.body,
        await auth.token(),
      )
      if (signal.aborted) return
      feedback.value = saved
      pendingFeedback.value = null
    } catch (failure) {
      if (
        !signal.aborted &&
        failure instanceof ApiError &&
        failure.status >= 400 &&
        failure.status < 500
      ) {
        pendingFeedback.value = null
        if (failure.status === 409) feedbackReady.value = false
      }
      throw failure
    }
  })
}
</script>
<template>
  <details>
    <summary>评价本轮回答</summary>
    <ElAlert v-if="error" :title="error" type="error" :closable="false" />
    <p>评价仅本人可见；采纳情况请按实际填写。</p>
    <ElButton :disabled="busy" @click="run(readFeedback)"
      >重新读取已保存评价</ElButton
    >
    <label
      >采纳情况<ElSelect
        v-model="feedbackAdoption"
        :disabled="!feedbackReady || !!pendingFeedback"
      >
        <ElOption value="NOT_USED" label="尚未使用" />
        <ElOption value="ACCEPTED" label="直接采纳" />
        <ElOption value="MODIFIED" label="修改后采纳" />
        <ElOption value="REJECTED" label="未采纳" /> </ElSelect
    ></label>
    <label
      >无帮助原因<ElSelect
        v-model="feedbackCategory"
        :disabled="!feedbackReady || !!pendingFeedback"
      >
        <ElOption value="INCORRECT" label="内容错误" />
        <ElOption value="IRRELEVANT" label="与问题无关" />
        <ElOption value="MISSING_CONTEXT" label="缺少上下文" />
        <ElOption value="UNSUPPORTED" label="缺少证据支持" />
        <ElOption value="OTHER" label="其他" /> </ElSelect
    ></label>
    <label
      >反馈说明<ElInput
        v-model="feedbackComment"
        maxlength="2000"
        :disabled="!feedbackReady || !!pendingFeedback"
    /></label>
    <ElButton
      v-if="pendingFeedback"
      :disabled="busy"
      @click="rate(pendingFeedback.body.rating === 'HELPFUL')"
      >按原评价重试</ElButton
    >
    <template v-else>
      <ElButton :disabled="busy || !feedbackReady" @click="rate(true)"
        >有帮助</ElButton
      >
      <ElButton :disabled="busy || !feedbackReady" @click="rate(false)"
        >无帮助</ElButton
      >
    </template>
    <p v-if="feedback">
      已保存：{{ feedback.rating === 'HELPFUL' ? '有帮助' : '无帮助' }} · 版本
      {{ feedback.rowVersion }}
    </p>
  </details>
</template>
