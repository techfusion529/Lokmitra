"""Environment-driven configuration for LokMitra FastAPI backend."""

from __future__ import annotations

from functools import lru_cache
from typing import Literal

from pydantic import Field, field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Application settings loaded from environment variables or `.env`."""

    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
        case_sensitive=False,
    )

    APP_ENV: Literal["development", "staging", "production", "test"] = "development"
    APP_NAME: str = "LokMitra Backend API"
    API_V1_PREFIX: str = "/api/v1"
    DATABASE_URL: str = "sqlite:///./lokmitra.db"

    AUTH_MODE: Literal["dev_header", "firebase"] = "dev_header"
    FIREBASE_PROJECT_ID: str = ""
    SESSION_SIGNING_SECRET: str = Field(
        default="change-me-in-production-32-byte-secret",
        description="HMAC secret for signing short-lived tokens.",
    )
    CORS_ALLOWED_ORIGINS: str = "*"
    RATE_LIMIT_REQUESTS_PER_MINUTE: int = 60

    # Sandbox.co.in DigiLocker SDK Configuration
    SANDBOX_ENVIRONMENT: Literal["sandbox", "production"] = "sandbox"
    SANDBOX_BASE_URL: str = "https://test-api.sandbox.co.in"
    SANDBOX_API_KEY: str = ""
    SANDBOX_API_SECRET: str = ""
    SANDBOX_API_VERSION: str = "1.0.0"
    SANDBOX_WEBHOOK_SECRET: str = ""
    SANDBOX_REDIRECT_URL: str = "lokmitra://digilocker/callback"
    SANDBOX_TIMEOUT_SECONDS: float = 20.0
    SANDBOX_MAX_RETRIES: int = 2
    SANDBOX_SESSION_TTL_MINUTES: int = 30
    SANDBOX_SUPPORTED_DOC_TYPES: str = "aadhaar,pan,driving_license"

    # Document storage & upload safety limits
    STORAGE_BACKEND: Literal["local", "gcs"] = "local"
    GCS_UPLOAD_BUCKET: str = ""
    LOCAL_UPLOAD_STORAGE_DIR: str = "./storage/uploads"
    MAX_DOCUMENT_BYTES: int = 10 * 1024 * 1024
    ALLOWED_UPLOAD_FORMATS: str = "pdf,jpg,jpeg,png"
    ALLOWED_DOWNLOAD_HOSTS: str = (
        "test-api.sandbox.co.in,api.sandbox.co.in,sandbox.co.in,"
        "api.digitallocker.gov.in,digilocker.meripehchaan.gov.in,"
        "storage.googleapis.com,s3.amazonaws.com,amazonaws.com"
    )
    DOCUMENT_RETENTION_DAYS: int = 30
    NAME_MATCH_TOLERANCE: float = 0.78

    # Sarvam AI sovereign Indic stack
    SARVAM_API_KEY: str = ""
    SARVAM_BASE_URL: str = "https://api.sarvam.ai"
    SARVAM_ENABLED: bool = True
    SARVAM_STT_MODEL: str = "saaras:v4"
    SARVAM_TTS_MODEL: str = "bulbul:v3"
    SARVAM_TTS_SPEAKER: str = "shubh"
    SARVAM_CHAT_MODEL: str = "sarvam-105b-conversations"
    SARVAM_TOKEN_FACTORY_PATH: str = "/v2/chat/completions"
    SARVAM_PRISM_ENABLED: bool = True
    SARVAM_PRISM_MODEL: str = "sarvam-prism"
    SARVAM_TRANSLATE_MODEL: str = "mayura:v1"
    SARVAM_FORMAL_TRANSLATE_MODEL: str = "sarvam-translate:v1"
    SARVAM_VISION_ENABLED: bool = True
    SARVAM_VISION_ENDPOINT: str = "/doc-ai/v1/job/extract"
    SARVAM_TIMEOUT_SECONDS: float = 30.0
    SARVAM_MAX_RETRIES: int = 1

    # Docs Vault Email OTP (SMTP — works with Gmail App Password, Resend, Brevo, SendGrid, SES)
    SMTP_HOST: str = ""
    SMTP_PORT: int = 587
    SMTP_USERNAME: str = ""
    SMTP_PASSWORD: str = ""
    SMTP_FROM_EMAIL: str = ""
    SMTP_FROM_NAME: str = "LokMitra"
    SMTP_USE_TLS: bool = True
    VAULT_OTP_TTL_SECONDS: int = 300
    VAULT_OTP_RESEND_COOLDOWN_SECONDS: int = 60
    VAULT_OTP_MAX_ATTEMPTS: int = 5
    VAULT_SESSION_TTL_SECONDS: int = 900

    # Sarvam Cowork Metrics Reporter Custom API (read-only anonymized aggregates; zero PII)
    COWORK_API_KEY: str = ""

    @field_validator("SANDBOX_BASE_URL", "SARVAM_BASE_URL")
    @classmethod
    def strip_trailing_slash(cls, v: str) -> str:
        return v.strip().rstrip("/")

    @property
    def is_sarvam_configured(self) -> bool:
        return bool(self.SARVAM_ENABLED and self.SARVAM_API_KEY.strip())

    @property
    def active_sarvam_products(self) -> list[str]:
        if not self.is_sarvam_configured:
            return []
        products = [
            "saaras_stt",
            "bulbul_tts",
            "sarvam_105b_chat",
            "token_factory",
            "mayura_translate",
            "sarvam_translate",
        ]
        if self.SARVAM_PRISM_ENABLED:
            products.append("sarvam_prism")
        if self.SARVAM_VISION_ENABLED:
            products.append("sarvam_vision")
        return products

    @property
    def effective_sandbox_base_url(self) -> str:
        if self.SANDBOX_BASE_URL:
            return self.SANDBOX_BASE_URL.rstrip("/")
        return "https://api.sandbox.co.in" if self.SANDBOX_ENVIRONMENT == "production" else "https://test-api.sandbox.co.in"

    @property
    def is_sandbox_configured(self) -> bool:
        return bool(self.SANDBOX_API_KEY.strip() and self.SANDBOX_API_SECRET.strip())

    @property
    def is_email_otp_configured(self) -> bool:
        return bool(self.SMTP_HOST.strip() and (self.SMTP_FROM_EMAIL.strip() or self.SMTP_USERNAME.strip()))

    @property
    def supported_sandbox_doc_types(self) -> list[str]:
        return [item.strip().lower() for item in self.SANDBOX_SUPPORTED_DOC_TYPES.split(",") if item.strip()]

    @property
    def allowed_upload_format_list(self) -> list[str]:
        return [item.strip().lower().lstrip(".") for item in self.ALLOWED_UPLOAD_FORMATS.split(",") if item.strip()]

    @property
    def allowed_download_host_list(self) -> list[str]:
        return [host.strip().lower() for host in self.ALLOWED_DOWNLOAD_HOSTS.split(",") if host.strip()]

    @property
    def cors_origin_list(self) -> list[str]:
        return [o.strip() for o in self.CORS_ALLOWED_ORIGINS.split(",") if o.strip()] or ["*"]


@lru_cache(maxsize=1)
def get_settings() -> Settings:
    return Settings()


def reset_settings_cache() -> None:
    get_settings.cache_clear()
