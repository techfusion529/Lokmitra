"""Sarvam AI translation, transliteration, UI string caching & language registry routes."""

from __future__ import annotations

from typing import Dict

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field
from sqlalchemy.orm import Session

from app.core.config import Settings, get_settings
from app.core.database import get_db
from app.integrations.sarvam.exceptions import SarvamError
from app.integrations.sarvam.languages import list_all_languages
from app.services.sarvam_service import SarvamService

router = APIRouter(tags=["Sarvam Multilingual & i18n"])


def get_sarvam_service(
    settings: Settings = Depends(get_settings),
    db: Session = Depends(get_db),
) -> SarvamService:
    return SarvamService(settings=settings, db=db)


class TranslateRequest(BaseModel):
    text: str = Field(..., min_length=1, max_length=2000)
    source_language_code: str = "en-IN"
    target_language_code: str = "hi-IN"
    mode: str = "modern-colloquial"
    official: bool = False


class TranslateResponse(BaseModel):
    translated_text: str
    source_language_code: str
    target_language_code: str
    model: str
    provider: str


class UiStringsRequest(BaseModel):
    language_code: str
    strings: Dict[str, str]


class UiStringsResponse(BaseModel):
    language_code: str
    strings: Dict[str, str]


class TransliterateRequest(BaseModel):
    text: str = Field(..., min_length=1, max_length=200)
    target_language_code: str


class TransliterateResponse(BaseModel):
    original: str
    transliterated: str
    target_language_code: str


@router.get("/api/v1/sarvam/status")
def sarvam_status(service: SarvamService = Depends(get_sarvam_service)) -> dict:
    return service.usage_summary()


@router.get("/api/v1/sarvam/languages")
def sarvam_languages() -> dict:
    langs = list_all_languages()
    return {
        "count": len(langs),
        "languages": [
            {
                "iso_code": l.iso_code,
                "bcp47_code": l.bcp47_code,
                "english_name": l.english_name,
                "native_name": l.native_name,
                "supports_mayura": l.supports_mayura,
                "supports_tts": l.supports_tts,
            }
            for l in langs
        ],
    }


@router.post("/api/v1/translate", response_model=TranslateResponse)
async def translate_text(
    payload: TranslateRequest,
    service: SarvamService = Depends(get_sarvam_service),
) -> TranslateResponse:
    try:
        res = await service.translate_text(
            text=payload.text,
            target_language_code=payload.target_language_code,
            source_language_code=payload.source_language_code,
            official=payload.official,
            mode=payload.mode,
        )
        return TranslateResponse(
            translated_text=res.translated_text,
            source_language_code=res.source_language_code,
            target_language_code=res.target_language_code,
            model=res.model,
            provider=res.provider,
        )
    except SarvamError as exc:
        raise HTTPException(status_code=exc.status_code, detail=exc.message) from exc


@router.post("/api/v1/i18n/ui", response_model=UiStringsResponse)
async def translate_ui_strings(
    payload: UiStringsRequest,
    service: SarvamService = Depends(get_sarvam_service),
) -> UiStringsResponse:
    out = await service.translate_ui_strings_batch(
        language_code=payload.language_code,
        strings=payload.strings,
    )
    return UiStringsResponse(language_code=payload.language_code, strings=out)


@router.post("/api/v1/transliterate/text", response_model=TransliterateResponse)
async def transliterate_text(
    payload: TransliterateRequest,
    service: SarvamService = Depends(get_sarvam_service),
) -> TransliterateResponse:
    out = await service.transliterate_to_language_cached(
        text=payload.text,
        target_language_code=payload.target_language_code,
    )
    return TransliterateResponse(
        original=payload.text,
        transliterated=out,
        target_language_code=payload.target_language_code,
    )
