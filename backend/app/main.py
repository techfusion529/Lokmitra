"""LokMitra FastAPI application entrypoint (base scaffold)."""

from __future__ import annotations

import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.api.routes.applications import router as applications_router
from app.api.routes.auth import router as auth_router
from app.api.routes.cowork import router as cowork_router
from app.api.routes.documents import router as documents_router
from app.api.routes.i18n_sarvam import router as i18n_sarvam_router
from app.api.routes.schemes import router as schemes_router
from app.api.routes.vault_auth import router as vault_auth_router
from app.api.routes.voice_sarvam import router as voice_sarvam_router
from app.core.config import get_settings
from app.core.database import init_db

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s %(message)s")
logging.getLogger("httpx").setLevel(logging.WARNING)
logging.getLogger("httpcore").setLevel(logging.WARNING)


@asynccontextmanager
async def lifespan(_app: FastAPI):
    settings = get_settings()
    if settings.AUTH_MODE == "firebase":
        try:
            import firebase_admin

            if not firebase_admin._apps:
                options = {"projectId": settings.FIREBASE_PROJECT_ID} if settings.FIREBASE_PROJECT_ID.strip() else None
                firebase_admin.initialize_app(options=options)
                logging.getLogger("lokmitra").info("Firebase Admin initialized via ADC.")
        except Exception:
            logging.getLogger("lokmitra").exception("Failed to initialize Firebase Admin SDK.")
    init_db()
    yield


def create_app() -> FastAPI:
    settings = get_settings()
    application = FastAPI(
        title=settings.APP_NAME,
        version="1.0.0",
        lifespan=lifespan,
    )

    application.add_middleware(
        CORSMiddleware,
        allow_origins=settings.cors_origin_list,
        allow_credentials=True,
        allow_methods=["*"],
        allow_headers=["*"],
    )

    application.include_router(applications_router)
    application.include_router(auth_router)
    application.include_router(cowork_router)
    application.include_router(documents_router)
    application.include_router(i18n_sarvam_router)
    application.include_router(schemes_router)
    application.include_router(vault_auth_router)
    application.include_router(voice_sarvam_router)

    @application.get("/health", tags=["System"])
    async def health() -> dict:
        return {"status": "ok", "service": settings.APP_NAME}

    return application


app = create_app()
