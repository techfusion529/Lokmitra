"""Create unified hybrid document tables (digilocker_sessions, user_documents, document_consents).

Revision ID: 0002_hybrid_documents
Revises: 0001_sarvam_cache
Create Date: 2026-12-26
"""

from __future__ import annotations

from alembic import op
import sqlalchemy as sa

revision = "0002_hybrid_documents"
down_revision = "0001_sarvam_cache"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "digilocker_sessions",
        sa.Column("id", sa.String(length=36), primary_key=True),
        sa.Column("user_id", sa.String(length=128), nullable=False),
        sa.Column("scheme_id", sa.String(length=128), nullable=True),
        sa.Column("sandbox_session_id", sa.String(length=128), nullable=False),
        sa.Column("flow", sa.String(length=32), nullable=False, server_default="signin"),
        sa.Column("requested_doc_types", sa.JSON(), nullable=False),
        sa.Column("consented_doc_types", sa.JSON(), nullable=False),
        sa.Column("retrieved_doc_types", sa.JSON(), nullable=False),
        sa.Column("status", sa.String(length=32), nullable=False, server_default="created"),
        sa.Column("sdk_init_payload", sa.JSON(), nullable=False),
        sa.Column("redirect_url", sa.String(length=512), nullable=True),
        sa.Column("last_webhook_event_id", sa.String(length=128), nullable=True),
        sa.Column("webhook_processed_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("error_code", sa.String(length=64), nullable=True),
        sa.Column("error_message", sa.String(length=512), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("completed_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("expires_at", sa.DateTime(timezone=True), nullable=True),
        sa.UniqueConstraint("sandbox_session_id", name="uq_digilocker_sessions_sandbox_id"),
    )
    op.create_index("ix_digilocker_sessions_user_id", "digilocker_sessions", ["user_id"])
    op.create_index("ix_digilocker_sessions_scheme_id", "digilocker_sessions", ["scheme_id"])
    op.create_index("ix_digilocker_sessions_status", "digilocker_sessions", ["status"])

    op.create_table(
        "user_documents",
        sa.Column("id", sa.String(length=36), primary_key=True),
        sa.Column("user_id", sa.String(length=128), nullable=False),
        sa.Column("scheme_id", sa.String(length=128), nullable=True),
        sa.Column("document_type", sa.String(length=64), nullable=False),
        sa.Column("source", sa.String(length=32), nullable=False),
        sa.Column("original_filename", sa.String(length=256), nullable=True),
        sa.Column("mime_type", sa.String(length=128), nullable=True),
        sa.Column("storage_key", sa.String(length=512), nullable=True),
        sa.Column("file_size_bytes", sa.Integer(), nullable=True),
        sa.Column("digilocker_session_id", sa.String(length=128), nullable=True),
        sa.Column("digilocker_document_reference", sa.String(length=256), nullable=True),
        sa.Column("issuer_name", sa.String(length=256), nullable=True),
        sa.Column("status", sa.String(length=32), nullable=False, server_default="pending"),
        sa.Column("verification_status", sa.String(length=32), nullable=False, server_default="not_started"),
        sa.Column("extracted_data", sa.JSON(), nullable=True),
        sa.Column("validation_errors", sa.JSON(), nullable=True),
        sa.Column("verification_details", sa.JSON(), nullable=True),
        sa.Column("uploaded_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("retrieved_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("verified_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("expires_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("deleted_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_user_documents_user_id", "user_documents", ["user_id"])
    op.create_index("ix_user_documents_scheme_id", "user_documents", ["scheme_id"])
    op.create_index("ix_user_documents_document_type", "user_documents", ["document_type"])
    op.create_index("ix_user_documents_digilocker_session_id", "user_documents", ["digilocker_session_id"])

    op.create_table(
        "document_consents",
        sa.Column("id", sa.String(length=36), primary_key=True),
        sa.Column("citizen_id", sa.String(length=128), nullable=False),
        sa.Column("scheme_id", sa.String(length=128), nullable=True),
        sa.Column("document_types", sa.JSON(), nullable=False),
        sa.Column("purpose", sa.Text(), nullable=False),
        sa.Column("consent_given", sa.Boolean(), nullable=False, server_default=sa.false()),
        sa.Column("file_retention_consented", sa.Boolean(), nullable=False, server_default=sa.false()),
        sa.Column("consent_timestamp", sa.DateTime(timezone=True), nullable=False),
        sa.Column("consent_withdrawn_at", sa.DateTime(timezone=True), nullable=True),
    )
    op.create_index("ix_document_consents_citizen_id", "document_consents", ["citizen_id"])


def downgrade() -> None:
    op.drop_table("document_consents")
    op.drop_table("user_documents")
    op.drop_table("digilocker_sessions")
