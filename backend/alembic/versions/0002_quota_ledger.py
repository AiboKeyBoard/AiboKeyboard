"""add non-PII quota_ledger table to prevent delete+resignup quota bypass

Revision ID: 0002
Revises: 0001
Create Date: 2026-11-21
"""

from typing import Sequence, Union

import sqlalchemy as sa
from alembic import op

revision: str = "0002"
down_revision: Union[str, None] = "0001"
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    op.create_table(
        "quota_ledger",
        sa.Column("subject_hash", sa.String(length=64), primary_key=True),
        sa.Column("metric", sa.String(length=32), primary_key=True),
        sa.Column("period_key", sa.String(length=16), primary_key=True),
        sa.Column("used_count", sa.Integer(), nullable=False, server_default="0"),
    )


def downgrade() -> None:
    op.drop_table("quota_ledger")
