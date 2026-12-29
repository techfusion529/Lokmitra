"""Add benefit_applications table with unique (user_id, scheme_id) constraint."""

from __future__ import annotations

from typing import Sequence, Union

import sqlalchemy as sa
from alembic import op

revision: str = "0006_benefit_applications"
down_revision: Union[str, None] = "0005_chat_sessions_and_photo"
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    op.create_table(
        "benefit_applications",
        sa.Column("id", sa.String(length=36), primary_key=True),
        sa.Column("user_id", sa.String(length=128), nullable=False),
        sa.Column("scheme_id", sa.String(length=128), nullable=False),
        sa.Column("scheme_name", sa.String(length=200), nullable=False),
        sa.Column("status", sa.String(length=32), nullable=False, server_default="draft"),
        sa.Column("reference_number", sa.String(length=64), nullable=True),
        sa.Column("notes", sa.Text(), nullable=True),
        sa.Column("submitted_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.UniqueConstraint("user_id", "scheme_id", name="uq_benefit_applications_user_scheme"),
    )
    op.create_index("ix_benefit_applications_user_id", "benefit_applications", ["user_id"])
    op.create_index("ix_benefit_applications_scheme_id", "benefit_applications", ["scheme_id"])


def downgrade() -> None:
    op.drop_index("ix_benefit_applications_scheme_id", table_name="benefit_applications")
    op.drop_index("ix_benefit_applications_user_id", table_name="benefit_applications")
    op.drop_table("benefit_applications")
