"""离线归集冻结批次、独立评分及配对结果。作者：yangaobo。"""

import argparse
import json
import math
import os
from datetime import datetime
from decimal import Decimal
from pathlib import Path
from typing import Any

import pymysql

from tests.evaluation.campus import digest, encode
from tests.evaluation.environment import Trial, accounting_coverage, call_totals


def read_json(path: Path) -> Any:
    """读取 UTF-8 评测材料。"""
    return json.loads(path.read_text(encoding="utf-8"))


def import_batch(db: Any, directory: Path, set_id: str, key: str, baseline: str | None) -> str:
    """整批事务接收既有 JSON，按冻结身份对账，未知请求从原记录恢复。"""
    plan = read_json(directory / "plan.json")
    config = {"schema_version": 1, "plan": plan}
    batch_id = digest(key)[:32]
    summary_file = directory / "summary.json"
    summary = read_json(summary_file) if summary_file.exists() else {}
    planned = {
        (case, strategy, repeat)
        for case in plan["cases"]
        for strategy in plan["strategies"]
        for repeat in range(1, plan["repetitions"] + 1)
    }
    if "selection" in plan:
        selection = {(v["caseId"], v["strategy"], v["repeat"]) for v in plan["selection"]}
        if not selection <= planned:
            raise ValueError("抽样清单偏离冻结计划")
        planned = selection
    if len(planned) != plan["plannedTrials"] or not planned:
        raise ValueError("冻结计划分母不一致")
    with db.cursor() as c:
        c.execute("SELECT id,case_key,family_key,split FROM eval_case WHERE set_id=%s", (set_id,))
        cases = {name: (identifier, family, split) for identifier, name, family, split in c}
        if not set(plan["cases"]) <= cases.keys():
            raise ValueError("旧批次必须归入其自身的冻结题集")
        if baseline:
            c.execute("SELECT set_id,status FROM eval_batch WHERE id=%s FOR SHARE", (baseline,))
            parent = c.fetchone()
            if parent is None or parent[0] != set_id or parent[1] == "RUNNING":
                raise ValueError("对照批次必须已结批且使用同一冻结题集")
        c.execute(
            "INSERT INTO eval_batch(id,set_id,baseline_batch_id,"
            "batch_key,config,started_at,status) "
            "VALUES(%s,%s,%s,%s,%s,UTC_TIMESTAMP(6),'RUNNING') ON DUPLICATE KEY UPDATE id=id",
            (batch_id, set_id, baseline, key, encode(config)),
        )
        c.execute(
            "SELECT set_id,baseline_batch_id,config,status FROM eval_batch WHERE id=%s FOR UPDATE",
            (batch_id,),
        )
        owner, paired, original, state = c.fetchone()
        if (owner, paired, json.loads(original)) != (set_id, baseline, config):
            raise ValueError("同一批次键的冻结配置不同")
        seen = set()
        for path in sorted(directory.glob("*.json")):
            if path.name in {"plan.json", "summary.json"}:
                continue
            trial = Trial.model_validate(read_json(path))
            identity = (trial.case_id, trial.strategy, trial.repeat)
            if identity not in planned or identity in seen:
                raise ValueError("试验重复或不在冻结清单内")
            seen.add(identity)
            case_id, family, split = cases[trial.case_id]
            if trial.family != family or trial.split.upper() != split:
                raise ValueError("试验故障族或分区与冻结用例不符")
            save_trial(c, batch_id, set_id, case_id, trial, state)
        if summary.get("haltedByDependencyOrQuota"):
            status, reason = "STOPPED", "DEPENDENCY_OR_QUOTA"
        elif summary and len(seen) == len(planned):
            c.execute(
                "SELECT COUNT(*) FROM eval_trial WHERE batch_id=%s "
                "AND status IN ('RUNNING','UNKNOWN')",
                (batch_id,),
            )
            if c.fetchone()[0]:
                raise ValueError("未对账的执行不能结批")
            status, reason = "COMPLETED", None
        else:
            status, reason = "RUNNING", None
        if state == "RUNNING" and status != state:
            c.execute(
                "UPDATE eval_batch SET status=%s,stop_reason=%s,"
                "finished_at=UTC_TIMESTAMP(6) WHERE id=%s",
                (status, reason, batch_id),
            )
    return batch_id


def save_trial(c: Any, batch: str, owner: str, case: str, trial: Trial, batch_state: str) -> None:
    """保留多个 Run、采集摘要和未知计量，拒绝覆写已经对账的结果。"""
    identifier = digest(encode([batch, case, trial.strategy, trial.repeat]))[:32]
    raw = trial.model_dump(mode="json")
    trace = {
        "schema_version": 1,
        "input_sha256": digest(encode(raw)),
        "run_ids": trial.run_ids,
        "calls": trial.model_calls,
        "steps": trial.steps,
    }
    result = {
        "schema_version": 1,
        "outputs": trial.outputs,
        "disposition": trial.disposition,
        "success": trial.success,
        "error_type": trial.error_type,
    }
    totals = call_totals(trial.model_calls)
    metered = accounting_coverage([trial])["complete"] and not totals["callsWithUnknownUsage"]
    metered = metered and (bool(trial.model_calls) or trial.strategy in {"form", "card"})
    values = (
        trial.status,
        encode(trace),
        encode(result),
        totals["knownInputTokens"] if metered else None,
        totals["knownOutputTokens"] if metered else None,
        None if trial.elapsed_seconds is None else round(trial.elapsed_seconds * 1000),
    )
    c.execute("SELECT status,trace_snapshot FROM eval_trial WHERE id=%s", (identifier,))
    existing = c.fetchone()
    if existing:
        previous, snapshot = existing
        if json.loads(snapshot)["input_sha256"] == trace["input_sha256"]:
            return
        if trial.status == "RUNNING" and previous != "RUNNING":
            return
        if previous not in {"RUNNING", "UNKNOWN"} or batch_state == "COMPLETED":
            raise ValueError("同一试验的已对账结果发生变化")
        if not set(json.loads(snapshot)["run_ids"]) <= set(trial.run_ids):
            raise ValueError("对账遗漏已登记 Run")
        c.execute(
            "UPDATE eval_trial SET status=%s,trace_snapshot=%s,result_snapshot=%s,"
            "input_tokens=%s,output_tokens=%s,active_ms=%s WHERE id=%s",
            (*values, identifier),
        )
    else:
        if batch_state != "RUNNING":
            raise ValueError("已结批，不能追加未执行试验")
        c.execute(
            "INSERT INTO eval_trial(id,set_id,batch_id,case_id,strategy,repeat_no,request_key,"
            "status,trace_snapshot,result_snapshot,input_tokens,output_tokens,active_ms) "
            "VALUES(%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s)",
            (identifier, owner, batch, case, trial.strategy, trial.repeat, identifier, *values),
        )


def grade(db: Any, row: dict[str, Any]) -> str:
    """每名评审独立追加带版本的判定，原修订重放只核对内容。"""
    identity = tuple(
        row[k] for k in ("trial_id", "criterion", "grader_kind", "grader_key", "rubric_version")
    )
    revision = row["revision_no"]
    identifier = digest(encode([*identity, revision]))[:32]
    detail = {"schema_version": 1, "evidence": row["evidence"]}
    with db.cursor() as c:
        c.execute("SELECT id FROM eval_trial WHERE id=%s FOR UPDATE", (identity[0],))
        if not c.fetchone():
            raise ValueError("评分缺少对应试验")
        c.execute(
            "SELECT revision_no,verdict,score,detail FROM eval_grade WHERE trial_id=%s "
            "AND criterion=%s AND grader_kind=%s AND grader_key=%s AND rubric_version=%s "
            "ORDER BY revision_no DESC",
            identity,
        )
        history = c.fetchall()
        for number, verdict, score, raw in history:
            if number == revision:
                submitted = row.get("score")
                if (verdict, score, json.loads(raw)) != (
                    row["verdict"],
                    None if submitted is None else Decimal(str(submitted)),
                    detail,
                ):
                    raise ValueError("已有评分修订内容冲突")
                return identifier
        if revision != (history[0][0] + 1 if history else 1):
            raise ValueError("评分修订号不连续")
        c.execute(
            "INSERT INTO eval_grade(id,trial_id,criterion,grader_kind,grader_key,rubric_version,"
            "revision_no,verdict,score,detail,graded_at)"
            " VALUES(%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,UTC_TIMESTAMP(6))",
            (identifier, *identity, revision, row["verdict"], row.get("score"), encode(detail)),
        )
    return identifier


def report(db: Any, batch: str, k: int) -> dict[str, Any]:
    """按冻结案例与重复编号配对，使用实际排名计算 Recall，列出每个评审修订。"""
    with db.cursor(pymysql.cursors.DictCursor) as c:
        c.execute("SELECT config,baseline_batch_id,status FROM eval_batch WHERE id=%s", (batch,))
        header = c.fetchone()
        if not header or k < 1:
            raise ValueError("未知批次或无效 K")
        plan = json.loads(header["config"])["plan"]
        documents = plan.get("bindings", {}).get("documents", {})
        c.execute(
            "SELECT t.id,c.case_key,c.expected_result,t.strategy,t.repeat_no,t.status,t.active_ms,"
            "t.input_tokens,t.output_tokens,t.trace_snapshot,t.result_snapshot,"
            "b.id baseline_trial_id,b.status baseline_status "
            "FROM eval_trial t JOIN eval_case c ON c.id=t.case_id LEFT JOIN eval_trial b "
            "ON b.batch_id=%s AND b.case_id=t.case_id "
            "AND b.strategy=t.strategy AND b.repeat_no=t.repeat_no "
            "WHERE t.batch_id=%s ORDER BY c.case_key,t.repeat_no,t.strategy",
            (header["baseline_batch_id"], batch),
        )
        rows = c.fetchall()
        for row in rows:
            expected = set(json.loads(row.pop("expected_result")).get("required_revisions", []))
            expected = {documents.get(revision, {}).get("id", revision) for revision in expected}
            result = json.loads(row.pop("result_snapshot"))
            trace = json.loads(row.pop("trace_snapshot"))
            outputs = result["outputs"]
            row["disposition"] = result["disposition"]
            row["runs"] = len(trace["run_ids"])
            row["feedback_rounds"] = sum("feedbackRequest" in item for item in outputs)
            row["run_durations_ms"] = []
            for item in outputs:
                run = item.get("run")
                if isinstance(run, dict) and run.get("createdAt") and run.get("finishedAt"):
                    duration = datetime.fromisoformat(run["finishedAt"]) - datetime.fromisoformat(
                        run["createdAt"]
                    )
                    if duration.total_seconds() >= 0:
                        row["run_durations_ms"].append(round(duration.total_seconds() * 1000))
            row["model_calls"] = len(trace["calls"])
            row["estimated_cost"] = call_totals(trace["calls"])["estimatedCost"]
            if row["input_tokens"] is None:
                row["estimated_cost"] = None
            ranked = next(
                (
                    o["rankedRevisionIds"]
                    for o in outputs
                    if isinstance(o.get("rankedRevisionIds"), list)
                ),
                None,
            )
            row["recall_at_k"] = (
                len(expected.intersection(ranked[:k])) / len(expected)
                if expected and ranked is not None
                else None
            )
        c.execute(
            "SELECT g.* FROM eval_grade g JOIN eval_trial t ON t.id=g.trial_id WHERE t.batch_id=%s "
            "ORDER BY trial_id,criterion,grader_kind,grader_key,rubric_version,revision_no",
            (batch,),
        )
        grades = c.fetchall()
        groups = {}
        for strategy in sorted({row["strategy"] for row in rows}):
            samples = [row for row in rows if row["strategy"] == strategy]
            durations = sorted(row["active_ms"] for row in samples if row["active_ms"] is not None)
            runs = sorted(ms for row in samples for ms in row["run_durations_ms"])
            recalls = [row["recall_at_k"] for row in samples if row["recall_at_k"] is not None]
            costs = [
                Decimal(row["estimated_cost"])
                for row in samples
                if row["estimated_cost"] is not None
            ]
            groups[strategy] = {
                "recorded": len(samples),
                "runs": sum(row["runs"] for row in samples),
                "feedback_rounds": sum(row["feedback_rounds"] for row in samples),
                "known_input_tokens": sum(row["input_tokens"] or 0 for row in samples),
                "known_output_tokens": sum(row["output_tokens"] or 0 for row in samples),
                "unknown_usage_trials": sum(row["input_tokens"] is None for row in samples),
                "known_cost_trials": len(costs),
                "known_estimated_cost": str(sum(costs)) if costs else None,
                "timed_trials": len(durations),
                "timed_runs": len(runs),
                "run_p95_ms": runs[math.ceil(0.95 * len(runs)) - 1] if runs else None,
                "unknown_cost_trials": sum(row["estimated_cost"] is None for row in samples),
                "recall_at_k": sum(recalls) / len(recalls) if recalls else None,
                "ranked_trials": len(recalls),
                "trial_p95_ms": durations[math.ceil(0.95 * len(durations)) - 1]
                if durations
                else None,
            }
        return {
            "planned": plan["plannedTrials"],
            "recorded": len(rows),
            "batch_id": batch,
            "baseline_batch_id": header["baseline_batch_id"],
            "status": header["status"],
            "k": k,
            "trials": rows,
            "grades": grades,
            "by_strategy": groups,
        }


def main() -> None:
    """从离线库环境变量连接，导入命令没有在线服务或模型客户端。"""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--database", choices=["desk_eval_ci", "desk_eval_test"], required=True)
    commands = parser.add_subparsers(dest="action", required=True)
    load = commands.add_parser("import")
    load.add_argument("directory", type=Path)
    load.add_argument("--set-id", required=True)
    load.add_argument("--key", required=True)
    load.add_argument("--baseline")
    commands.add_parser("grade").add_argument("file", type=Path)
    show = commands.add_parser("report")
    show.add_argument("batch")
    show.add_argument("--k", type=int, default=5)
    args = parser.parse_args()
    with pymysql.connect(
        host=os.environ.get("DESK_EVAL_HOST", "127.0.0.1"),
        port=int(os.environ.get("DESK_EVAL_PORT", "3306")),
        user=os.environ["DESK_EVAL_USER"],
        password=os.environ["DESK_EVAL_PASSWORD"],
        database=args.database,
        charset="utf8mb4",
    ) as db:
        if args.action == "import":
            value = import_batch(db, args.directory, args.set_id, args.key, args.baseline)
        elif args.action == "grade":
            value = grade(db, read_json(args.file))
        else:
            value = report(db, args.batch, args.k)
        db.commit()
    print(json.dumps(value, ensure_ascii=False, default=str))


if __name__ == "__main__":
    main()
