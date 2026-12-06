import { onScopeDispose, ref } from 'vue'
import {
  getRun,
  subscribeRun,
  type Run,
  type RunStage,
} from '../api/diagnosis/runApi'

/** 离开会话立即结束等待，后续轮询继续沿用原运行编号。 */
function waitForProgress(signal: AbortSignal) {
  return new Promise<void>((resolve) => {
    if (signal.aborted) return resolve()
    function finish() {
      clearTimeout(timer)
      signal.removeEventListener('abort', finish)
      resolve()
    }
    const timer = setTimeout(finish, 2500)
    signal.addEventListener('abort', finish, { once: true })
  })
}

/** 订阅与核对共用同一生命周期，迟到状态不能覆盖新会话。 @author yangaobo */
export function useRunSubscription(options: {
  signal: AbortSignal
  csrf: () => Promise<string>
  stage: (id: string, value: RunStage) => void
  notice: (message: string) => void
  snapshot: (value: Run) => Promise<void>
  failed: (failure: unknown) => void
}) {
  const streaming = ref(false)
  let controller: AbortController | undefined
  let epoch = 0

  /** 停止拥有的订阅和最后核对；不把取消等待当成取消后台运行。 */
  function stop() {
    epoch++
    controller?.abort()
    streaming.value = false
  }

  /** 断流或正常结束均核对原运行，绝不自动提交新问题。 */
  async function follow(id: string, current: () => boolean) {
    stop()
    const version = epoch
    const owned = new AbortController()
    controller = owned
    const signal = AbortSignal.any([owned.signal, options.signal])
    const live = () => !signal.aborted && version === epoch && current()
    streaming.value = true
    try {
      const csrf = await options.csrf()
      if (!live()) return
      const complete = await subscribeRun(id, csrf, signal, (value) => {
        if (live()) options.stage(id, value)
      })
      if (live() && !complete)
        options.notice('实时连接已中断，正在查询回答进度。')
    } catch {
      if (live()) options.notice('实时连接已中断，正在查询回答进度。')
    } finally {
      if (live()) {
        streaming.value = false
        try {
          // 流可能在长回答开始前就断开，覆盖后端最长三分钟的整轮预算。
          const deadline = Date.now() + 185_000
          while (live()) {
            const value = await getRun(id, signal)
            if (!live()) break
            if (!['QUEUED', 'RUNNING'].includes(value.status)) {
              options.notice('')
              await options.snapshot(value)
              break
            }
            options.stage(id, {
              status: value.status,
              executionPhase: value.executionPhase,
              iterationNumber: value.iterationNumber,
            })
            if (Date.now() >= deadline) {
              options.notice(
                '回答还在处理中。你可以点击“查看进度”获取最新结果。',
              )
              break
            }
            await waitForProgress(signal)
          }
        } catch (failure) {
          if (live()) options.failed(failure)
        }
      }
    }
  }

  onScopeDispose(stop)
  return { streaming, follow, stop }
}
