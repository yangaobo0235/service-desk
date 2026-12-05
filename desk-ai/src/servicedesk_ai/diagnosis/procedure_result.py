"""根据本轮证据还原审核规程的检查、澄清及恢复提议。作者：yangaobo。"""

from __future__ import annotations

import json

from servicedesk_ai.errors.common import BusinessError, CommonErrorCode
from servicedesk_ai.schemas.procedures import ProcedureCheck
from servicedesk_ai.schemas.runs import (
    ProcedureChecks,
    ProcedureClarification,
    ProcedureResult,
    RunResult,
)
from servicedesk_ai.schemas.tasks import (
    AnswerSchema,
    CheckProposal,
    NormalizedAnswer,
    TaskEnvironment,
)
from servicedesk_ai.services.evidence import Evidence


def missing_procedure_fields(evidence: list[Evidence], context: TaskEnvironment | None) -> set[str]:
    """模型可问与提交可问共用同一审核规程环境缺口，不能把观察检查改为自由澄清。"""
    required: set[str] = set()
    for source in evidence:
        if source.source_type != "PROCEDURE_CHECK" or source.usage_kind != "CONTENT":
            continue
        snapshot = source.source_version.get("procedure")
        if not isinstance(snapshot, dict):
            raise BusinessError(CommonErrorCode.UPSTREAM_PROTOCOL_ERROR)
        check = ProcedureCheck.model_validate(snapshot["check"])
        required.update(snapshot["required_fields"])
        required.update(check.required_fields)
    return {
        field
        for field in required
        if context is None or getattr(context, field) in {None, "UNKNOWN"}
    }


def restoration_source_numbers(evidence: list[Evidence], context_version: int | None) -> set[int]:
    """枚举已输入的当前环境恢复反馈，只约束模型选择，不替代提交时的数据库复核。"""
    numbers = set()
    for source in evidence:
        if (
            source.source_type != "MESSAGE"
            or source.usage_kind != "CONTENT"
            or not source.source_version.get("check_id")
        ):
            continue
        payload = json.loads(source.excerpt)
        answer = NormalizedAnswer.model_validate(payload["answer"]).answer
        if (
            payload["context_version"] == context_version
            and answer.execution_status == "PERFORMED"
            and answer.outcome == "RESTORED_REPORTED"
        ):
            numbers.add(source.number)
    return numbers


class ModelOutputRejected(BusinessError):
    """模型提议违反可纠正的输出合同；事务回滚后允许一次有预算的纠正。"""

    def __init__(self, reason: str) -> None:
        """原因仅由宿主固定文本提供，不拼接外部正文或供应商异常。"""
        super().__init__(CommonErrorCode.INVALID_REQUEST)
        self.reason = reason


def bind_procedure_dependencies(proposal: CheckProposal, snapshot: dict) -> CheckProposal:
    """宿主强制合并审核定义的环境依赖，模型可追加但不能删掉失效条件。"""
    check = ProcedureCheck.model_validate(snapshot["check"])
    required = set(snapshot["required_fields"]) | set(check.required_fields)
    return CheckProposal.model_validate(
        proposal.model_dump()
        | {"dependency_fields": sorted(set(proposal.dependency_fields) | required)}
    )


def expand_procedure_result(result: ProcedureResult, evidence: list[Evidence]) -> RunResult:
    """从本轮完整审核来源组装检查，不让模型重写指令、选项或文档身份。

    此处只转换公开提议；复查身份由任务状态绑定，角色、环境、原修订、前置答案及重复检查仍在最终事务校验，
    不产生任何正式操作或已执行事实。
    """
    sources = {
        item.number: item
        for item in evidence
        if item.source_type == "PROCEDURE_CHECK" and item.usage_kind == "CONTENT"
    }
    checks = []
    citations = list(result.citation_numbers)
    action = result.next_action
    for selection in action.selections if isinstance(action, ProcedureChecks) else []:
        source = sources.get(selection.source_number)
        if source is None:
            raise ModelOutputRejected("CHECKS只能选择本轮完整load_procedure来源号")
        snapshot = source.source_version.get("procedure")
        if not isinstance(snapshot, dict) or not source.procedure_document_id:
            raise BusinessError(CommonErrorCode.UPSTREAM_PROTOCOL_ERROR)
        check = ProcedureCheck.model_validate(snapshot["check"])
        if source.procedure_check_key != check.check_key:
            raise BusinessError(CommonErrorCode.CONFLICT)
        proposal = CheckProposal(
            check_key=check.check_key,
            check_kind="CHECK",
            instruction=check.instruction,
            answer_schema=check.answer_schema,
            dependency_fields=check.required_fields,
            procedure_document_id=source.procedure_document_id,
            procedure_check_key=check.check_key,
            source_numbers=[source.number],
        )
        checks.append(bind_procedure_dependencies(proposal, snapshot))
        if source.number not in citations:
            citations.append(source.number)
    if isinstance(action, ProcedureClarification):
        question = action
        checks.append(
            CheckProposal(
                check_key=question.check_key,
                check_kind="CLARIFICATION",
                instruction=question.question,
                answer_schema=AnswerSchema(kind="TEXT"),
                dependency_fields=question.dependency_fields,
                previous_check_id=question.previous_check_id,
            )
        )
    if isinstance(action, ProcedureChecks):
        explanation = "请按下面的检查说明操作，并反馈实际观察；完成操作不代表原问题已经恢复。"
    elif isinstance(action, ProcedureClarification):
        explanation = "继续排查前，需要确认以下信息；不确定的内容请如实说明。"
    elif action.answer_type == "ANSWERED":
        explanation = "根据您提交的复测反馈，原问题已恢复。这是您的反馈记录，尚未经现场实测核验。"
        if action.feedback_source_number is None:
            raise ModelOutputRejected("恢复结论缺少人工复测反馈来源")
        if action.feedback_source_number not in citations:
            citations.append(action.feedback_source_number)
    elif action.answer_type == "HANDOVER":
        explanation = "本轮自动排查已停止，请联系支持人员结合现有资料和反馈继续处理。"
    else:
        explanation = "目前证据不足以继续判断，请补充相关资料或联系支持人员核对。"
    return RunResult.model_validate(
        result.model_dump(exclude={"next_action"})
        | {
            "text": explanation,
            "checks": checks,
            "citation_numbers": citations,
            "answer_type": "ANSWERED"
            if isinstance(action, ProcedureChecks)
            else "CLARIFICATION"
            if isinstance(action, ProcedureClarification)
            else action.answer_type,
        }
    )
