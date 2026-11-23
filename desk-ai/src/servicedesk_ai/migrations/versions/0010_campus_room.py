"""保存诊断任务的可信教学场所，历史任务保留未知。作者：yangaobo。"""

from alembic import op

revision = "0010"
down_revision = "0009"
branch_labels = None
depends_on = None


def upgrade() -> None:
    """从 ticket 获取场所，旧任务不能推断地点。"""
    op.execute("""ALTER TABLE ai_diagnosis_task ADD room_id VARCHAR(32),
        ADD CONSTRAINT ck_ai_task_room CHECK (room_id IS NULL OR
            REGEXP_LIKE(room_id,'^[0-9a-f]{32}$','c'))""")


def downgrade() -> None:
    """保留诊断场所与引用范围，回退使用完整备份。"""
    raise RuntimeError("不支持丢失场所范围的降级")
