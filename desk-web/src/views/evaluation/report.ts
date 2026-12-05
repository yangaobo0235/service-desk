/** 校验离线 ledger 报告，只投影三策略对照与运行账目，不保留聊天材料。 @author yangaobo */
import {
  array,
  identifier,
  integer,
  invalid,
  nullable,
  record,
  text,
} from '../../api/validation'

export function readEvaluation(value: unknown) {
  const data = record(value)
  const trials = array((item) => {
    const t = record(item)
    return {
      id: identifier(t.id),
      caseKey: text(t.case_key),
      strategy: text(t.strategy),
      repeat: integer(t.repeat_no),
      status: text(t.status),
      result: nullable(text)(t.disposition),
      runs: integer(t.runs),
      feedback: integer(t.feedback_rounds),
      calls: integer(t.model_calls),
      durations: array(integer)(t.run_durations_ms),
      input: nullable(integer)(t.input_tokens),
      output: nullable(integer)(t.output_tokens),
      cost: nullable(text)(t.estimated_cost),
    }
  })(data.trials)
  const recorded = integer(data.recorded),
    planned = integer(data.planned)
  if (
    trials.length !== recorded ||
    recorded > planned ||
    new Set(
      trials.map((t) => JSON.stringify([t.caseKey, t.strategy, t.repeat])),
    ).size !== recorded
  )
    invalid()
  const groups = Object.entries(record(data.by_strategy)).map(([name, raw]) => {
    const g = record(raw)
    const recall = g.recall_at_k
    if (
      recall !== null &&
      (typeof recall !== 'number' ||
        !Number.isFinite(recall) ||
        recall < 0 ||
        recall > 1)
    )
      return invalid()
    return {
      name,
      p95: nullable(integer)(g.run_p95_ms),
      timed: integer(g.timed_runs),
      recall,
      ranked: integer(g.ranked_trials),
    }
  })
  return {
    id: identifier(data.batch_id),
    status: text(data.status),
    k: integer(data.k),
    recorded,
    planned,
    trials,
    groups,
  }
}
export type EvaluationReport = ReturnType<typeof readEvaluation>
