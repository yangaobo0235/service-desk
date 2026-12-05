"""对检索副本返回的授权候选执行确定性的排名融合。作者：yangaobo。"""

from collections.abc import Sequence


def reciprocal_rank_fusion(rankings: Sequence[Sequence[str]], rrf_k: int, limit: int) -> list[str]:
    """累加各路从 1 开始的倒数名次，同分按片段标识排序后截取结果。"""
    scores: dict[str, float] = {}
    for results in rankings:
        for rank, chunk_id in enumerate(results, 1):
            scores[chunk_id] = scores.get(chunk_id, 0) + 1 / (rrf_k + rank)
    return sorted(scores, key=lambda cid: (-scores[cid], cid))[:limit]
