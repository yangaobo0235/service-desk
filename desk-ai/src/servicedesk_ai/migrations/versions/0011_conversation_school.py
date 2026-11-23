"""将私有会话的学校绑定迁移至校园字典。作者：yangaobo。"""

from alembic import op

revision = "0011"
down_revision = "0010"
branch_labels = None
depends_on = None


def upgrade() -> None:
    """原地保留已绑定的学校及历史咨询空值。"""
    op.execute("""ALTER TABLE ai_conversation
        DROP CHECK ck_ai_conversation_binding, DROP CHECK ck_ai_conversation_customer_id_id,
        RENAME COLUMN customer_id TO school_id,
        ADD CONSTRAINT ck_ai_conversation_school CHECK (school_id IS NULL OR
            REGEXP_LIKE(school_id,'^[0-9a-f]{32}$','c')),
        ADD CONSTRAINT ck_ai_conversation_binding CHECK (
            (mode='TECHNICIAN_ASSIST' AND ticket_id IS NOT NULL AND school_id IS NOT NULL)
            OR (mode='CUSTOMER_SELF_SERVICE' AND ticket_id IS NULL AND school_id IS NOT NULL)
            OR (mode='CONSULT' AND ticket_id IS NULL))""")


def downgrade() -> None:
    """需要回退时使用同版本备份。"""
    raise RuntimeError("须恢复会话与工单的一致备份")
