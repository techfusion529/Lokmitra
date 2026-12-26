"""Create Sarvam AI translation, transliteration, UI string cache, and usage tables.

Revision ID: 0001_sarvam_cache
Revises:
Create Date: 2026-12-26
"""

from __future__ import annotations

from alembic import op
import sqlalchemy as sa

revision = "0001_sarvam_cache"
down_revision = None
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "scheme_translations",
        sa.Column("id", sa.Integer(), primary_key=True, autoincrement=True),
        sa.Column("scheme_id", sa.String(length=128), nullable=False),
        sa.Column("language_code", sa.String(length=16), nullable=False),
        sa.Column("payload_json", sa.Text(), nullable=False),
        sa.Column("provider", sa.String(length=64), nullable=False, server_default="sarvam_translate"),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.UniqueConstraint("scheme_id", "language_code", name="uq_scheme_translation_lang"),
    )
    op.create_index("ix_scheme_translations_scheme_id", "scheme_translations", ["scheme_id"])
    op.create_index("ix_scheme_translations_language_code", "scheme_translations", ["language_code"])

    op.create_table(
        "transliteration_cache",
        sa.Column("input_hash", sa.String(length=64), primary_key=True),
        sa.Column("source_language_code", sa.String(length=16), nullable=False),
        sa.Column("transliterated_text", sa.String(length=256), nullable=False),
        sa.Column("provider", sa.String(length=64), nullable=False, server_default="sarvam_mayura"),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
    )

    op.create_table(
        "sarvam_usage_log",
        sa.Column("id", sa.Integer(), primary_key=True, autoincrement=True),
        sa.Column("product", sa.String(length=64), nullable=False),
        sa.Column("model", sa.String(length=128), nullable=False, server_default=""),
        sa.Column("language_code", sa.String(length=16), nullable=False, server_default="en-IN"),
        sa.Column("outcome", sa.String(length=32), nullable=False, server_default="success"),
        sa.Column("latency_ms", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_sarvam_usage_log_product", "sarvam_usage_log", ["product"])

    op.create_table(
        "ui_string_translations",
        sa.Column("id", sa.Integer(), primary_key=True, autoincrement=True),
        sa.Column("language_code", sa.String(length=16), nullable=False),
        sa.Column("string_key", sa.String(length=128), nullable=False),
        sa.Column("translated_text", sa.Text(), nullable=False),
        sa.Column("provider", sa.String(length=64), nullable=False, server_default="sarvam_translate"),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.UniqueConstraint("language_code", "string_key", name="uq_ui_string_lang_key"),
    )
    op.create_index("ix_ui_string_translations_language_code", "ui_string_translations", ["language_code"])


def downgrade() -> None:
    op.drop_table("ui_string_translations")
    op.drop_table("sarvam_usage_log")
    op.drop_table("transliteration_cache")
    op.drop_table("scheme_translations")
