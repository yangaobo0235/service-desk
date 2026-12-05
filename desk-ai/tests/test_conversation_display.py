"""验证会话页的历史操作归属、游标和人工反馈展示。作者：yangaobo。"""

import json
import sqlite3

from servicedesk_ai.services.run_reads import _MESSAGE_PAGE, conversation_text


def test_task_records_do_not_displace_or_duplicate_the_first_chat_message() -> None:
    """运行同一分页查询，区分原动作、独立发言及沿原消息续行。"""
    with sqlite3.connect(":memory:") as db:
        db.executescript("""
          CREATE TABLE ai_message(id TEXT,task_id TEXT,sequence_number INT,role TEXT,
            content TEXT,created_at TEXT,conversation_id TEXT);
          CREATE TABLE ai_run(id TEXT,input_message_id TEXT,output_message_id TEXT);
          CREATE TABLE ai_task_event(task_id TEXT,event_type TEXT,details TEXT);
        """)
        for index, (event, content) in enumerate(
            [
                ("TASK_CREATED", '{"goal":"网络连不上","room_id":"内部标识"}'),
                (None, "网络连不上"),
                ("CONTEXT_SYNCED", '{"field_sources":{}}'),
                (
                    "CHECK_ANSWERED",
                    '{"value":false,"execution_status":"PERFORMED","outcome":"UNCHANGED"}',
                ),
                (None, '{"goal":"我粘贴的原文"}'),
            ],
            start=1,
        ):
            message = str(index)
            db.execute(
                "INSERT INTO ai_message VALUES(?, 't', ?, 'USER', ?, '', 'c')",
                (message, index, content),
            )
            if event:
                db.execute(
                    "INSERT INTO ai_task_event VALUES('t',?,?)",
                    (event, json.dumps({"receipt": {"input_message_id": message}})),
                )
        rows = db.execute(_MESSAGE_PAGE, {"conversation": "c", "after": 0, "limit": 2}).fetchall()
        assert [row[0] for row in rows] == ["2", "4"]
        assert conversation_text(rows[1][4], rows[1][-1]) == "否 · 已执行检查 · 现象仍然存在"
        last = db.execute(_MESSAGE_PAGE, {"conversation": "c", "after": 4, "limit": 2}).fetchone()
        assert conversation_text(last[4], last[-1]) == '{"goal":"我粘贴的原文"}'
        db.execute("INSERT INTO ai_run VALUES('r','1',NULL)")
        first = db.execute(_MESSAGE_PAGE, {"conversation": "c", "after": 0, "limit": 1}).fetchone()
        assert conversation_text(first[4], first[-1]) == "网络连不上"
