"""SQLAlchemy 2.0 database engine, session management, and declarative Base."""

from __future__ import annotations

from collections.abc import Generator

from sqlalchemy import create_engine
from sqlalchemy.orm import DeclarativeBase, Session, sessionmaker

from app.core.config import get_settings


class Base(DeclarativeBase):
    """Base class for all LokMitra ORM models."""


def _build_engine(database_url: str):
    connect_args = {}
    if database_url.startswith("sqlite"):
        connect_args["check_same_thread"] = False
    return create_engine(
        database_url,
        future=True,
        pool_pre_ping=True,
        connect_args=connect_args,
    )


_settings = get_settings()
engine = _build_engine(_settings.DATABASE_URL)
SessionLocal = sessionmaker(bind=engine, autoflush=False, autocommit=False, expire_on_commit=False)


def get_db() -> Generator[Session, None, None]:
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


def init_db(target_engine=None) -> None:
    """Create registered SQLAlchemy tables (local dev/tests; prod uses Alembic)."""
    from app.models import (  # noqa: F401
        benefit_application,
        chat_session,
        citizen_profile,
        digilocker_session,
        document_consent,
        sarvam_cache,
        user_document,
        vault_otp_challenge,
    )

    Base.metadata.create_all(bind=target_engine or engine)
