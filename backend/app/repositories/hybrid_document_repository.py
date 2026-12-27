"""SQLAlchemy repositories for DigiLockerSession, UserDocument, and DocumentConsent."""

from __future__ import annotations

from datetime import datetime, timezone
from typing import Optional

from sqlalchemy import select
from sqlalchemy.orm import Session

from app.models.digilocker_session import DigiLockerSession
from app.models.document_consent import DocumentConsent
from app.models.user_document import UserDocument


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


class DigiLockerSessionRepository:
    def __init__(self, db: Session) -> None:
        self._db = db

    def create(self, session: DigiLockerSession) -> DigiLockerSession:
        self._db.add(session)
        self._db.commit()
        self._db.refresh(session)
        return session

    def get_by_id(self, session_id: str) -> Optional[DigiLockerSession]:
        return self._db.get(DigiLockerSession, session_id)

    def get_by_sandbox_session_id(self, sandbox_session_id: str) -> Optional[DigiLockerSession]:
        stmt = select(DigiLockerSession).where(
            DigiLockerSession.sandbox_session_id == sandbox_session_id
        )
        return self._db.scalar(stmt)

    def get_by_any_id(self, session_id: str) -> Optional[DigiLockerSession]:
        found = self.get_by_id(session_id)
        if found is not None:
            return found
        return self.get_by_sandbox_session_id(session_id)

    def get_latest_for_user(self, user_id: str) -> Optional[DigiLockerSession]:
        stmt = (
            select(DigiLockerSession)
            .where(DigiLockerSession.user_id == user_id)
            .order_by(DigiLockerSession.created_at.desc())
            .limit(1)
        )
        return self._db.scalar(stmt)

    def get_latest_succeeded_for_user(self, user_id: str) -> Optional[DigiLockerSession]:
        stmt = (
            select(DigiLockerSession)
            .where(
                DigiLockerSession.user_id == user_id,
                DigiLockerSession.status == "succeeded",
            )
            .order_by(DigiLockerSession.completed_at.desc(), DigiLockerSession.created_at.desc())
            .limit(1)
        )
        return self._db.scalar(stmt)

    def update(self, session: DigiLockerSession) -> DigiLockerSession:
        session.updated_at = _utcnow()
        self._db.add(session)
        self._db.commit()
        self._db.refresh(session)
        return session


class UserDocumentRepository:
    def __init__(self, db: Session) -> None:
        self._db = db

    def create(self, doc: UserDocument) -> UserDocument:
        self._db.add(doc)
        self._db.commit()
        self._db.refresh(doc)
        return doc

    def get_by_id(self, document_id: str) -> Optional[UserDocument]:
        doc = self._db.get(UserDocument, document_id)
        if doc is not None and doc.deleted_at is not None:
            return None
        return doc

    def list_for_user(
        self,
        user_id: str,
        scheme_id: Optional[str] = None,
        document_type: Optional[str] = None,
    ) -> list[UserDocument]:
        stmt = (
            select(UserDocument)
            .where(UserDocument.user_id == user_id, UserDocument.deleted_at.is_(None))
            .order_by(UserDocument.created_at.desc())
        )
        if scheme_id:
            stmt = stmt.where(
                (UserDocument.scheme_id == scheme_id) | (UserDocument.scheme_id.is_(None))
            )
        if document_type:
            stmt = stmt.where(UserDocument.document_type == document_type)
        return list(self._db.scalars(stmt).all())

    def find_by_session_and_type(
        self,
        user_id: str,
        sandbox_session_id: str,
        document_type: str,
    ) -> Optional[UserDocument]:
        stmt = select(UserDocument).where(
            UserDocument.user_id == user_id,
            UserDocument.digilocker_session_id == sandbox_session_id,
            UserDocument.document_type == document_type,
            UserDocument.deleted_at.is_(None),
        )
        return self._db.scalar(stmt)

    def update(self, doc: UserDocument) -> UserDocument:
        doc.updated_at = _utcnow()
        self._db.add(doc)
        self._db.commit()
        self._db.refresh(doc)
        return doc

    def soft_delete(self, doc: UserDocument) -> UserDocument:
        doc.deleted_at = _utcnow()
        doc.storage_key = None
        return self.update(doc)


class ConsentRepository:
    def __init__(self, db: Session) -> None:
        self._db = db

    def create(self, consent: DocumentConsent) -> DocumentConsent:
        self._db.add(consent)
        self._db.commit()
        self._db.refresh(consent)
        return consent
