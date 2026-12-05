import { describe, it, expect } from 'vitest'
import { readEvaluation } from '../../../src/views/evaluation/report'

const trial = {
  id: 'b'.repeat(32),
  case_key: 'av-a',
  repeat_no: 1,
  strategy: 'dynamic',
  runs: 0,
  feedback_rounds: 0,
  model_calls: 0,
  status: 'FAILED',
  disposition: null,
  run_durations_ms: [],
  input_tokens: null,
  output_tokens: null,
  estimated_cost: null,
}
const report = {
  batch_id: 'a'.repeat(32),
  status: 'STOPPED',
  planned: 3,
  recorded: 1,
  k: 5,
  trials: [trial],
  by_strategy: {
    dynamic: {
      run_p95_ms: null,
      timed_runs: 0,
      recall_at_k: null,
      ranked_trials: 0,
    },
  },
}
describe('离线报告回放', () => {
  it('停批、失败与费用未知分别保留', () => {
    const r = readEvaluation(report)
    expect(r.recorded).toBe(1)
    expect(r.trials[0]).toMatchObject({
      runs: 0,
      status: 'FAILED',
      cost: null,
      result: null,
    })
    expect(r.groups[0]?.recall).toBeNull()
  })
  it('拒绝条数不一致或同例同轮重复策略', () => {
    expect(() => readEvaluation({ ...report, recorded: 3 })).toThrow()
    expect(() =>
      readEvaluation({ ...report, recorded: 2, trials: [trial, trial] }),
    ).toThrow()
  })
})
