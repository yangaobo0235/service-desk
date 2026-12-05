"""将已授权证据转换为本轮模型可读的来源与历史定位。作者：yangaobo。"""

from __future__ import annotations

import json

from servicedesk_ai.infrastructure.models import ModelMessage
from servicedesk_ai.services.evidence import Evidence


def knowledge_candidates(
    items: list[Evidence], messages: list[ModelMessage] | None = None
) -> list[dict[str, object]]:
    """恢复未在当前工具回执展示的历史定位，避免重复目录挤占正文预算。"""
    presented: set[int] = set()
    for message in messages or []:
        if message.role == "tool":
            values = json.loads(message.content or "[]")
            for value in values:
                if isinstance(value, dict) and isinstance(value.get("sourceNumber"), int):
                    presented.add(value["sourceNumber"])
    candidates: dict[tuple[object, object], dict[str, object]] = {}
    for item in items:
        if (
            item.usage_kind != "METADATA"
            or item.source_type not in {"CHUNK", "PROCEDURE_CHECK"}
            or item.number in presented
        ):
            continue
        source = item.source_version.get("knowledge_source")
        if not isinstance(source, dict):
            continue
        document_id = source.get("document_id")
        if not document_id:
            continue
        procedure_keys = source.get("procedure_check_keys", [])
        # 审核检查由文档和检查键定位；同修订多个片段不需要重复整份目录。
        key = (document_id, None if procedure_keys else item.chunk_id)
        candidates[key] = {
            "documentId": document_id,
            "title": item.title,
            "procedureCheckKeys": procedure_keys,
            **({"chunkId": item.chunk_id} if item.chunk_id and not procedure_keys else {}),
        }
    return list(candidates.values())[:8]


def evidence_message(item: Evidence) -> dict[str, object]:
    """展示真实来源号与摘录，预览不冒充完整知识正文。"""
    source = item.source_version.get("knowledge_source")
    value = {
        "sourceNumber": item.number,
        "sourceType": item.source_type,
        "usageKind": item.usage_kind,
        "title": item.title,
        "content": item.excerpt,
        "factId": item.fact_id,
        "messageId": item.message_id,
        "messageRole": item.source_version.get("message_role", "UNKNOWN")
        if item.source_type == "MESSAGE"
        else None,
        "factSourceType": item.source_version.get("fact_source_type", "UNKNOWN")
        if item.source_type == "FACT"
        else None,
        "complete": item.usage_kind == "CONTENT"
        and item.source_version.get("content_complete", True),
        "offset": item.source_version.get("content_offset"),
        "endOffset": item.source_version.get("content_end"),
        "totalCharacters": item.source_version.get("content_length"),
        "chunkId": item.chunk_id,
        "documentId": source.get("document_id") if isinstance(source, dict) else None,
        "procedureCheckKeys": source.get("procedure_check_keys", [])
        if isinstance(source, dict)
        else [],
        "sectionPart": item.source_version.get("section_part"),
        "sectionParts": item.source_version.get("section_parts"),
        "previousSectionId": item.source_version.get("previous_section_id"),
        "nextSectionId": item.source_version.get("next_section_id"),
        "attachmentId": item.attachment_id,
        "redactionVersion": str(item.source_version["redaction_version"])
        if item.attachment_id
        else None,
        "nextOffset": item.source_version.get("next_offset")
        if item.usage_kind == "CONTENT"
        else None,
        "readFromOffset": 0
        if item.source_type == "CHUNK" and item.usage_kind == "METADATA"
        else None,
    }
    if item.usage_kind == "METADATA":
        for name in ("offset", "endOffset", "totalCharacters"):
            value.pop(name, None)
    elif item.source_type == "CHUNK":
        value["contentScope"] = "SECTION"
        value["scopeNotice"] = "complete仅表示本章节读完，不证明整篇文档已读或没有其他内容。"
    # 不重复发送与当前来源无关的空字段；真实定位和继续阅读身份仍完整保留。
    return {key: item for key, item in value.items() if item is not None and item != []}
