<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElAlert, ElButton } from 'element-plus'
import { useOperation } from '../../composables/useOperation'
import { array } from '../../api/validation'
import { readEvaluation, type EvaluationReport } from './report'

const reports = ref<EvaluationReport[]>([])
const batch = ref('')
const caseKey = ref('')
const repeat = ref(1)
const tab = ref<'case' | 'batch'>('case')
const current = computed(() => reports.value.find((r) => r.id === batch.value))
const cases = computed(() =>
  Array.from(new Set(current.value?.trials.map((t) => t.caseKey))),
)
const repeats = computed(() =>
  Array.from(
    new Set(
      current.value?.trials
        .filter((t) => t.caseKey === caseKey.value)
        .map((t) => t.repeat),
    ),
  ),
)
const strategies = computed(() =>
  Array.from(
    new Set([
      'form',
      'card',
      'dynamic',
      ...(current.value?.groups.map((g) => g.name) ?? []),
    ]),
  ),
)
const rows = computed(() =>
  strategies.value.map((name) => ({
    name,
    trial: current.value?.trials.find(
      (t) =>
        t.caseKey === caseKey.value &&
        t.repeat === repeat.value &&
        t.strategy === name,
    ),
  })),
)
const campusCases: Record<string, string> = {
  'av-a': '外接无画面，讲台电脑可用',
  'av-b': '外接无画面，环境待核对',
  'sw-one': '单机课程软件打不开样例',
  'sw-all': '多机位无法打开课程样例',
  pc: '单机黑屏，换座继续实验',
  net: '原可用的课程资源打不开',
  'net-new': '首次选课，资源尚未授权',
}
const names: Record<string, string> = {
  form: '表单交接',
  card: '静态知识卡',
  dynamic: '排障 Agent',
  HANDOVER: '转人工',
  NO_APPLICABLE_CARD: '无适用卡片',
  INSUFFICIENT_EVIDENCE: '证据不足',
  COMPLETE: '已完成',
  COMPLETED: '已完成',
  FAILED: '失败',
  STOPPED: '已停止',
  UNKNOWN: '结果未知',
}
const label = (key: string) => names[key] ?? key
const { run, busy, error, signal } = useOperation()

function selectCase(key: string) {
  caseKey.value = key
  repeat.value = repeats.value[0] ?? 1
}
function selectBatch(id: string) {
  batch.value = id
  selectCase(cases.value[0] ?? '')
}
function accept(batchReports: EvaluationReport[]) {
  const all = new Map(reports.value.map((r) => [r.id, r]))
  for (const report of batchReports) all.set(report.id, report)
  reports.value = Array.from(all.values())
  if (batchReports[0]) selectBatch(batchReports[0].id)
}

/** 导入只读本机所选报告，整批校验成功后替换，账号离页即释放。 */
function importReports(event: Event) {
  if (!(event.target instanceof HTMLInputElement)) return
  const input = event.target
  const files = Array.from(input.files ?? [])
  input.value = ''
  void run(async () => {
    const imported = []
    for (const file of files) {
      if (file.size > 8 * 1024 * 1024) throw new Error('单份报告须小于 8 MiB')
      try {
        imported.push(
          readEvaluation(
            JSON.parse((await file.text()).replace(/^\uFEFF/, '')),
          ),
        )
      } catch {
        throw new Error(file.name + ' 不符合 ledger report 格式')
      }
    }
    if (!signal.aborted) accept(imported)
  })
}
onMounted(() => {
  if (!import.meta.env.DEV) return
  void run(async () => {
    const response = await fetch('/__desk_acceptance/reports', {
      signal: AbortSignal.any([signal, AbortSignal.timeout(10000)]),
    })
    if (response.status === 403 || response.status === 404) return
    if (!response.ok) throw new Error('本机历史报告读取失败，可选择报告文件。')
    const items = array(readEvaluation)(await response.json())
    if (!signal.aborted) accept(items)
  })
})
</script>
<template>
  <main>
    <div class="page-heading">
      <div>
        <h1>评测回放</h1>
        <p>在同一案例和重复轮次下，对照处理结果、反馈和模型调用。</p>
      </div>
      <label class="file-picker"
        >读取离线报告<input
          type="file"
          accept=".json,application/json"
          multiple
          :disabled="busy"
          @change="importReports"
      /></label>
    </div>
    <ElAlert v-if="error" type="error" :title="error" :closable="false" />
    <p v-if="!current" class="panel" role="status">
      {{
        busy
          ? '正在读取历史报告…'
          : '选择离线评测库导出的 ledger report JSON，可同时载入多个批次。'
      }}
    </p>
    <template v-else>
      <section class="evaluation-tools">
        <label
          >评测批次<select
            :value="batch"
            @change="selectBatch(($event.target as HTMLSelectElement).value)"
          >
            <option v-for="r in reports" :key="r.id" :value="r.id">
              {{ r.id.slice(0, 10) }} · {{ label(r.status) }} ·
              {{ r.recorded }} / {{ r.planned }}
            </option>
          </select></label
        >
        <template v-if="tab === 'case' && cases.length"
          ><label
            >测试案例<select
              :value="caseKey"
              @change="selectCase(($event.target as HTMLSelectElement).value)"
            >
              <option v-for="k in cases" :key="k" :value="k">
                {{ campusCases[k] ? campusCases[k] + ' · ' + k : k }}
              </option>
            </select></label
          >
          <label v-if="repeats.length > 1"
            >重复轮次<select v-model.number="repeat">
              <option v-for="n in repeats" :key="n">{{ n }}</option>
            </select></label
          ></template
        >
      </section>
      <nav class="local-tabs" aria-label="评测内容">
        <ElButton :aria-pressed="tab === 'case'" @click="tab = 'case'"
          >同例策略对照</ElButton
        ><ElButton :aria-pressed="tab === 'batch'" @click="tab = 'batch'"
          >批次概览</ElButton
        >
      </nav>
      <div v-if="tab === 'case' && cases.length" class="comparison">
        <article v-for="{ name, trial } in rows" :key="name" class="card">
          <small>{{ label(name) }}</small>
          <template v-if="trial"
            ><h2>{{ label(trial.result ?? trial.status) }}</h2>
            <p>{{ trial.runs }} 次运行 · {{ trial.feedback }} 轮反馈</p>
            <dl>
              <dt>模型调用</dt>
              <dd>{{ trial.calls }} 次</dd>
              <dt>输入 / 输出 Token</dt>
              <dd>
                {{ trial.input ?? '未知' }} / {{ trial.output ?? '未知' }}
              </dd>
              <dt>估算费用</dt>
              <dd>{{ trial.cost ?? '未知' }}</dd>
            </dl>
            <details v-if="trial.durations.length">
              <summary>运行耗时明细</summary>
              <ol>
                <li v-for="(ms, i) in trial.durations" :key="i">
                  第 {{ i + 1 }} 次 · {{ ms }} ms
                </li>
              </ol>
            </details></template
          >
          <p v-else>本批次无对应记录。</p>
        </article>
      </div>
      <p v-else-if="tab === 'case'">此批次尚无案例记录。</p>
      <section v-else class="panel">
        <h2>批次概览</h2>
        <p>
          {{ label(current.status) }} · 已记录 {{ current.recorded }} / 计划
          {{ current.planned }}
        </p>
        <div class="table-scroll">
          <table>
            <thead>
              <tr>
                <th>策略</th>
                <th>计时 Run 数</th>
                <th>单轮 P95</th>
                <th>Recall@{{ current.k }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="g in current.groups" :key="g.name">
                <th>{{ label(g.name) }}</th>
                <td>{{ g.timed }}</td>
                <td>{{ g.p95 === null ? '未采集' : g.p95 + ' ms' }}</td>
                <td>
                  {{
                    g.recall === null
                      ? '未采集'
                      : g.recall.toFixed(3) + '（' + g.ranked + ' 条）'
                  }}
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>
  </main>
</template>
<style scoped>
.evaluation-tools,
.local-tabs {
  display: flex;
  gap: 12px;
  align-items: center;
  flex-wrap: wrap;
  margin-bottom: 15px;
}
.evaluation-tools label,
.file-picker {
  margin: 0;
}
.evaluation-tools select {
  padding: 8px 10px;
  border: 1px solid var(--desk-border);
  border-radius: 8px;
  color: var(--desk-text);
  background: white;
}
.comparison {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(220px, 100%), 1fr));
  gap: 14px;
}
.comparison .card {
  margin: 0;
  border-top: 3px solid #b8b2d5;
}
.comparison small {
  color: var(--desk-muted);
}
.comparison dl {
  grid-template-columns: auto 1fr;
  font-size: 14px;
}
.local-tabs [aria-pressed='true'] {
  color: var(--desk-accent-text);
  background: var(--desk-accent-soft);
}
.file-picker input {
  max-width: 100%;
}
</style>
