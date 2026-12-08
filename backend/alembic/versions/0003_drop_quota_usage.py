"""drop the unused per-user quota_usage table (replaced by quota_ledger)

Revision ID: 0003
Revises: 0002
Create Date: 2026-11-21
"""

from typing import Sequence, Union

import sqlalchemy as sa
from alembic import op

revision: str = "0003"
down_revision: Union[str, None] = "0002"
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    op.drop_table("quota_usage")


def downgrade() -> None:
    op.create_table(
        "quota_usage",
        sa.Column("user_id", sa.String(length=36), sa.ForeignKey("users.id", ondelete="CASCADE"), primary_key=True),
        sa.Column("metric", sa.String(length=32), primary_key=True),
        sa.Column("period_key", sa.String(length=16), primary_key=True),
        sa.Column("used_count", sa.Integer(), nullable=False),
        sa.UniqueConstraint("user_id", "metric", "period_key", name="uq_quota_user_metric_period"),
    )
