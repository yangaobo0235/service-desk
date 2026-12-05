<script setup lang="ts">
import ServiceMark from '../../components/ServiceMark.vue'
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElButton, ElInput, ElAlert } from 'element-plus'
import { useAuthStore } from '../../stores/authStore'
import { useOperation } from '../../composables/useOperation'
const username = ref('')
const password = ref('')
const auth = useAuthStore()
const router = useRouter()
const route = useRoute()
const { busy, error, run } = useOperation()
/** 成功后按当前改密要求进入页面，不持久化口令。 */
function submit() {
  void run(async () => {
    await auth.signIn(username.value, password.value)
    password.value = ''
    const { roomId, entry } = route.query
    const target =
      typeof roomId === 'string' &&
      /^[0-9a-f]{32}$/.test(roomId) &&
      (entry === 'report' || entry === 'diagnosis')
        ? { name: entry, query: { roomId } }
        : { name: 'home' }
    await router.replace(
      auth.user?.mustChangePassword
        ? { name: 'password', query: target.query ? { roomId, entry } : {} }
        : target,
    )
  })
}
</script>
<template>
  <main class="login">
    <section class="login-form" aria-labelledby="login-title">
      <div class="login-brand"><ServiceMark />校园教学服务台</div>
      <h1 id="login-title">登录</h1>
      <p class="login-intro">使用校园服务台账号，继续咨询或跟进报修。</p>
      <ElAlert v-if="error" :title="error" type="error" :closable="false" />
      <form @submit.prevent="submit">
        <label
          >账号<ElInput
            v-model="username"
            autocomplete="username"
            placeholder="请输入账号"
            maxlength="64"
            required
        /></label>
        <label
          >密码<ElInput
            v-model="password"
            type="password"
            autocomplete="current-password"
            placeholder="请输入密码"
            show-password
            required
        /></label>
        <ElButton type="primary" native-type="submit" :loading="busy"
          >登录</ElButton
        >
      </form>
      <p class="login-help">需要账号？请联系学校服务台管理员。</p>
    </section>
  </main>
</template>
<style scoped>
.login {
  max-width: none;
  min-height: 100svh;
  padding: 24px;
  display: grid;
  place-items: center;
  background:
    radial-gradient(ellipse at 24% 12%, #e9e5f5, transparent 55%),
    radial-gradient(ellipse at 82% 85%, #e2eeef, transparent 50%), #f7f7fa;
}
.login-form {
  width: min(100%, 424px);
  padding: clamp(25px, 5vw, 42px);
  background: var(--desk-paper);
  border: 1px solid #e6e4ed;
  border-radius: 28px;
  box-shadow: 0 16px 64px #47406012;
}
.login-brand {
  display: flex;
  align-items: center;
  gap: 11px;
  font-size: 16px;
  font-weight: 650;
}
.login-form h1 {
  margin: 34px 0 7px;
  font-size: 30px;
}
.login-intro,
.login-help {
  margin: 0;
  color: var(--desk-muted);
  font-size: 14px;
}
.login-form form {
  display: grid;
  gap: 19px;
  margin-top: 28px;
}
.login-form label {
  margin: 0;
  font-size: 14px;
}
.login-form :deep(.el-input__wrapper) {
  min-height: 44px;
  padding-inline: 14px;
}
.login-form :deep(.el-button) {
  height: 44px;
  margin: 4px 0 0;
  font-size: 15px;
}
.login-help {
  text-align: center;
  margin-top: 22px;
  font-size: 12px;
}
</style>
