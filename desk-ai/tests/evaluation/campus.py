"""黑龙江大学背景的合成夹具校验与离线题集导入。作者：yangaobo。"""

import argparse
import hashlib
import json
import os
from pathlib import Path
from typing import Any

import pymysql

ROOT = Path(__file__).resolve().parent
FIXTURE = ROOT / "fixtures" / "hlju-campus.json"


def encode(value: Any) -> str:
    """冻结时采用同一规范编码，避免对象键顺序影响摘要。"""
    return json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":"))


def digest(value: str) -> str:
    """计算原文或规范化 JSON 的 SHA-256。"""
    return hashlib.sha256(value.encode()).hexdigest()


def load_fixture() -> dict[str, Any]:
    """核对题号、同源分区、场所绑定、原文及金标准引用。"""
    data = json.loads(FIXTURE.read_text(encoding="utf-8"))
    rooms = {x["id"] for x in data["rooms"]}
    services = {x["id"] for x in data["service_items"]}
    cards = {x["id"]: x for x in data["knowledge"]}
    families: dict[str, str] = {}
    keys: set[str] = set()
    for card in cards.values():
        if card["room_id"] not in rooms or digest(card["markdown"]) != card["sha256"]:
            raise ValueError("操作卡场所或原文摘要错误")
    for case in data["cases"]:
        family, split = case["family_key"], case["split"]
        report = case["input_snapshot"]
        if families.setdefault(family, split) != split or case["case_key"] in keys:
            raise ValueError("故障族跨分区或题号重复")
        keys.add(case["case_key"])
        if report["room_id"] not in rooms or report["service_item_id"] not in services:
            raise ValueError("首报缺少已登记的场所或服务")
        for revision in case["expected_result"]["required_revisions"]:
            card = cards[revision]
            if (
                card["room_id"] != report["room_id"]
                or card["service_item_id"] != report["service_item_id"]
                or card["status"] != "PUBLISHED"
                or card["audience"] != "CUSTOMER"
            ):
                raise ValueError("金标准引用不可见或不适用的修订")
    return data


def freeze(connection: Any, data: dict[str, Any]) -> None:
    """事务冻结题集，重入仅核对原摘要，禁止覆盖同版本。"""
    manifest = encode(data)
    set_id = digest(data["name"] + "/" + data["version"])[:32]
    checksum = digest(manifest)
    try:
        with connection.cursor() as cursor:
            cursor.execute(
                "INSERT INTO eval_set (id,name,version,manifest,manifest_sha256,frozen_at) "
                "VALUES (%s,%s,%s,%s,%s,UTC_TIMESTAMP(6)) ON DUPLICATE KEY UPDATE id=id",
                (set_id, data["name"], data["version"], manifest, checksum),
            )
            cursor.execute("SELECT manifest_sha256 FROM eval_set WHERE id=%s FOR UPDATE", (set_id,))
            if cursor.fetchone() != (checksum,):
                raise ValueError("同版本题集内容已改变")
            for case in data["cases"]:
                case_id = digest(set_id + "/" + case["case_key"])[:32]
                cursor.execute(
                    "INSERT INTO eval_case (id,set_id,case_key,family_key,split,input_snapshot,"
                    "fixture,expected_result) VALUES (%s,%s,%s,%s,%s,%s,%s,%s) "
                    "ON DUPLICATE KEY UPDATE id=id",
                    (
                        case_id,
                        set_id,
                        case["case_key"],
                        case["family_key"],
                        case["split"],
                        encode(case["input_snapshot"]),
                        encode(case["fixture"]),
                        encode(case["expected_result"]),
                    ),
                )
        connection.commit()
    except Exception:
        connection.rollback()
        raise


def main() -> None:
    """默认只检查夹具；显式选定独立评测库方可建表或导入。"""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=("check", "freeze", "migrate"))
    parser.add_argument(
        "--database", choices=("desk_eval_ci", "desk_eval_test"), default="desk_eval_ci"
    )
    args = parser.parse_args()
    data = load_fixture()
    if args.command != "check":
        with pymysql.connect(
            host=os.environ.get("DESK_EVAL_HOST", "127.0.0.1"),
            port=int(os.environ.get("DESK_EVAL_PORT", "3306")),
            user=os.environ["DESK_EVAL_USER"],
            password=os.environ["DESK_EVAL_PASSWORD"],
            database=args.database,
            charset="utf8mb4",
        ) as connection:
            if args.command == "freeze":
                freeze(connection, data)
            else:
                with connection.cursor() as cursor:
                    for statement in (
                        (ROOT / "V1__offline_evaluation.sql").read_text(encoding="utf-8").split(";")
                    ):
                        if statement.strip():
                            cursor.execute(statement)
    print(f"{args.command} | {len(data['cases'])} 个合成案例 | {digest(encode(data))}")


if __name__ == "__main__":
    main()
