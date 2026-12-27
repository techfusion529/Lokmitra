"""Add citizen_profiles table for Aadhaar-derived and employment eligibility details."""

from __future__ import annotations

from typing import Sequence, Union

import sqlalchemy as sa
from alembic import op

revision: str = "0003_citizen_profiles"
down_revision: Union[str, None] = "0002_hybrid_documents"
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    op.create_table(
        "citizen_profiles",
        sa.Column("user_id", sa.String(length=128), primary_key=True),
        sa.Column("full_name", sa.String(length=160), nullable=True),
        sa.Column("date_of_birth", sa.String(length=32), nullable=True),
        sa.Column("gender", sa.String(length=24), nullable=True),
        sa.Column("father_name", sa.String(length=160), nullable=True),
        sa.Column("domicile_state", sa.String(length=80), nullable=True),
        sa.Column("district", sa.String(length=80), nullable=True),
        sa.Column("employment_status", sa.String(length=40), nullable=True),
        sa.Column("aadhaar_synced_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
    )


def downgrade() -> None:
    op.drop_table("citizen_profiles")
