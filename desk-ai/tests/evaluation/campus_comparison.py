"""使用同一冻结首报驱动直接报修、静态操作卡和校园 Agent。作者：yangaobo。"""

import argparse
import hashlib
import json
import time
from contextlib import closing
from pathlib import Path
from urllib.parse import urlencode

import httpx

from servicedesk_ai.bootstrap.settings import get_settings
from tests.evaluation.campus import digest, encode, load_fixture
from tests.evaluation.client import ApiFailure, Client, key, write_json
from tests.evaluation.environment import Trial


def submit_form(client: Client, context: dict, report: str, trial: Trial, save) -> None:
    """从同一公开首报建单并按原键核实接收结果。"""
    request = key()
    trial.outputs.append({"ticketRequest": request})
    save()
    body = {
        **context,
        "clientRequestId": request,
        "title": report[:200],
        "symptom": report,
        "supportContext": {"connectionType": "UNKNOWN", "affectedScope": "UNKNOWN"},
    }
    ticket = client.call("tickets", body)
    trial.outputs.append({"ticketId": ticket["id"], "submitted": report})
    if client.call("tickets", body)["id"] != ticket["id"]:
        raise RuntimeError("同键产生不同工单")
    trial.disposition = "HANDOVER"


def read_cards(client: Client, context: dict, trial: Trial, documents: dict) -> None:
    """从正式阅读入口取回可用操作卡原件并核实摘要，列表顺序没有检索排名含义。"""
    query = urlencode(context)
    records = client.call("knowledge/documents?" + query + "&pageSize=100")
    if int(records["total"]) > len(records["records"]):
        raise ValueError("冻结环境超出本次操作卡读取预算")
    for row in records["records"]:
        revision = row["id"]
        response = client.http.get(f"/api/v1/knowledge/documents/{revision}/file?{query}")
        response.raise_for_status()
        checksum = hashlib.sha256(response.content).hexdigest()
        if documents.get(revision) != checksum:
            raise ValueError("可读原件不属于本次冻结清单")
        trial.outputs.append({"documentId": revision, "sha256": checksum})
    trial.disposition = "CARD_AVAILABLE" if records["records"] else "NO_APPLICABLE_CARD"


def run_agent(
    client: Client, context: dict, report: str, feedback: str, trial: Trial, save
) -> None:
    """首报后只提交夹具有据的文本反馈，选择题没有匹配值则保留待答。"""
    conversation_key, task_key = key(), key()
    trial.outputs.append({"conversationRequest": conversation_key, "taskRequest": task_key})
    save()
    conversation = client.call(
        "ai/conversations",
        {
            "clientRequestId": conversation_key,
            "mode": "CUSTOMER_SELF_SERVICE",
            "title": report[:100],
        },
    )
    trial.outputs.append({"conversationId": conversation["id"]})
    save()
    task = client.call(
        f"ai/conversations/{conversation['id']}/tasks",
        {
            **context,
            "goal": report,
            "clientActionId": task_key,
            "supportContext": {},
        },
    )
    task_id = task["taskId"]
    trial.outputs.append({"taskId": task_id})
    message = report
    for turn in range(2):
        current = client.call("ai/tasks/" + task_id)
        request_key = key()
        trial.outputs.append({"pendingRunRequest": request_key})
        save()
        run = client.call(
            f"ai/conversations/{conversation['id']}/runs",
            {
                "clientRequestId": request_key,
                "taskId": task_id,
                "taskStateVersion": current["taskStateVersion"],
                "message": message,
            },
        )
        trial.run_ids.append(run["id"])
        save()
        deadline = time.monotonic() + 200
        while run["status"] in {"QUEUED", "RUNNING"} and time.monotonic() < deadline:
            time.sleep(1)
            run = client.call("ai/runs/" + run["id"])
        calls = client.call(f"ai/runs/{run['id']}/calls")
        trial.model_calls.extend({"runId": run["id"], **c} for c in calls["modelCalls"])
        trial.outputs.append({"run": run, "toolCalls": calls["toolCalls"]})
        save()
        if run["status"] != "SUCCEEDED":
            trial.status = "UNKNOWN" if run["status"] in {"QUEUED", "RUNNING"} else "FAILED"
            trial.error_type = run.get("errorCode") or run["status"]
            return
        result = run["structuredResult"]
        trial.disposition = result["answerType"]
        proposals = result["checks"]
        if not proposals:
            return
        if len(proposals) != 1:
            trial.status = "INVALID"
            trial.error_type = "MULTIPLE_CHECKS"
            return
        trial.disposition = "WAITING_USER"
        if turn:
            return
        proposal = proposals[0]
        schema = proposal["answerSchema"]
        # 夹具仅提供用户陈述。没有动作证据时不声称实际操作或恢复。
        if proposal["checkKind"] != "CLARIFICATION" or not (
            schema["kind"] == "TEXT" or feedback in schema["options"]
        ):
            return
        checks = client.call(f"ai/tasks/{task_id}/checks?pageSize=100")["records"]
        check = next(
            c
            for c in checks
            if c["proposedRunId"] == run["id"] and c["checkKey"] == proposal["checkKey"]
        )
        current = client.call("ai/tasks/" + task_id)
        action = key()
        trial.outputs.append({"checkId": check["id"], "feedbackRequest": action})
        save()
        client.call(
            f"ai/tasks/{task_id}/checks/{check['id']}/answer",
            {
                "taskStateVersion": current["taskStateVersion"],
                "clientActionId": action,
                "answer": {"value": feedback},
            },
        )
        trial.steps.append(check["checkKey"])
        message = "请按已提交的观察反馈继续。"


def compare(client: Client, bindings: dict, output: Path, cases: list[dict]) -> None:
    """冻结配置并逐例落盘，已有试验不再次发起付费或正式写操作。"""
    fixture = load_fixture()
    documents = {
        bindings["documents"][card["id"]]["id"]: card["sha256"]
        for card in fixture["knowledge"]
        if card["id"] in bindings["documents"]
    }
    strategies = ["form", "card", "dynamic"]
    plan = {
        "schema_version": 1,
        "cases": [c["case_key"] for c in cases],
        "strategies": strategies,
        "repetitions": 1,
        "plannedTrials": len(cases) * len(strategies),
        "fixture": digest(encode(fixture)),
        "bindings": bindings,
        "driver": hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
        "pipeline": digest(
            encode(
                {
                    str(source.relative_to(Path(__file__).resolve().parents[2])): hashlib.sha256(
                        source.read_bytes()
                    ).hexdigest()
                    for source in sorted(
                        (Path(__file__).resolve().parents[2] / "src/servicedesk_ai").rglob("*.py")
                    )
                }
            )
        ),
        "model": get_settings().model.model_dump(
            include={
                "chat_model",
                "embedding_model",
                "dimensions",
                "vector_space",
                "temperature",
                "max_output_tokens",
                "enable_thinking",
                "timeout_seconds",
            }
        ),
        "execution_budget": get_settings().execution.model_dump(mode="json"),
    }
    plan_path = output / "plan.json"
    if plan_path.exists() and json.loads(plan_path.read_text(encoding="utf-8")) != plan:
        raise ValueError("实现或冻结条件已变化，请建立新批次")
    write_json(plan_path, plan)
    halted = False
    for strategy in strategies:
        for case in cases:
            trial_path = output / f"{case['case_key']}.{strategy}.1.json"
            if trial_path.exists():
                old = Trial.model_validate_json(trial_path.read_text(encoding="utf-8"))
                halted = old.status in {"UNKNOWN", "RUNNING"} or old.error_type is not None
                if halted:
                    break
                continue
            snapshot = case["input_snapshot"]
            context = {"roomId": snapshot["room_id"], "serviceItemId": snapshot["service_item_id"]}
            trial = Trial(
                case_id=case["case_key"],
                family=case["family_key"],
                split=case["split"],
                repeat=1,
                strategy=strategy,
                expected=case["expected_result"]["endpoint"],
                status="RUNNING",
            )

            def save(path=trial_path, record=trial) -> None:
                """外部调用前保存意图，回复后保存受理标识。"""
                write_json(path, record.model_dump(mode="json"))

            save()
            start = time.monotonic()
            try:
                if strategy == "form":
                    submit_form(client, context, snapshot["report"], trial, save)
                elif strategy == "card":
                    read_cards(client, context, trial, documents)
                else:
                    run_agent(
                        client,
                        context,
                        snapshot["report"],
                        case["fixture"]["feedback"],
                        trial,
                        save,
                    )
                if trial.status == "RUNNING":
                    trial.status = "COMPLETE"
            except ApiFailure as failure:
                trial.status = "FAILED"
                trial.error_type = f"API_{failure.code}"
            except (httpx.HTTPError, ValueError, RuntimeError, KeyError, StopIteration) as failure:
                trial.status = "UNKNOWN"
                trial.error_type = type(failure).__name__
            finally:
                trial.elapsed_seconds = time.monotonic() - start
                save()
            if trial.error_type:
                halted = True
                break
        if halted:
            break
    write_json(
        output / "summary.json",
        {"haltedByDependencyOrQuota": halted, "plannedTrials": plan["plannedTrials"]},
    )


def main() -> None:
    """显式选定测试账号、合成夹具绑定和批次目录。"""
    from tests.evaluation.__main__ import output_path

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--accounts", type=Path, required=True)
    parser.add_argument("--bindings", type=Path, required=True)
    parser.add_argument("--output", type=output_path, required=True)
    parser.add_argument("--base-url", default="http://127.0.0.1:26101")
    args = parser.parse_args()
    settings = get_settings()
    if settings.environment != "dev" or settings.resource_env != "test":
        raise ValueError("校园合成评测仅在测试环境执行")
    with closing(Client(args.base_url, args.accounts, "customer")) as client:
        compare(
            client,
            json.loads(args.bindings.read_text(encoding="utf-8")),
            args.output,
            load_fixture()["cases"],
        )


if __name__ == "__main__":
    main()
