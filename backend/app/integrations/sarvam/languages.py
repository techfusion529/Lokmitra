"""Canonical registry for all 22 scheduled Indian languages + English supported by Sarvam AI."""

from __future__ import annotations

from dataclasses import dataclass
from typing import Optional


@dataclass(frozen=True)
class SarvamLanguageSpec:
    iso_code: str
    bcp47_code: str
    english_name: str
    native_name: str
    supports_mayura: bool
    supports_formal_translate: bool = True
    supports_stt: bool = True
    supports_tts: bool = True
    supports_vision: bool = True


# Core 11 (Mayura + Full Voice & Document Stack) + Extended 12 Scheduled Indian Languages
SARVAM_LANGUAGES: dict[str, SarvamLanguageSpec] = {
    # Core 11
    "en": SarvamLanguageSpec("en", "en-IN", "English", "English", supports_mayura=True),
    "hi": SarvamLanguageSpec("hi", "hi-IN", "Hindi", "हिन्दी", supports_mayura=True),
    "bn": SarvamLanguageSpec("bn", "bn-IN", "Bengali", "বাংলা", supports_mayura=True),
    "gu": SarvamLanguageSpec("gu", "gu-IN", "Gujarati", "ગુજરાતી", supports_mayura=True),
    "kn": SarvamLanguageSpec("kn", "kn-IN", "Kannada", "ಕನ್ನಡ", supports_mayura=True),
    "ml": SarvamLanguageSpec("ml", "ml-IN", "Malayalam", "മലയാളം", supports_mayura=True),
    "mr": SarvamLanguageSpec("mr", "mr-IN", "Marathi", "मराठी", supports_mayura=True),
    "od": SarvamLanguageSpec("od", "od-IN", "Odia", "ଓଡ଼ିଆ", supports_mayura=True),
    "pa": SarvamLanguageSpec("pa", "pa-IN", "Punjabi", "ਪੰਜਾਬੀ", supports_mayura=True),
    "ta": SarvamLanguageSpec("ta", "ta-IN", "Tamil", "தமிழ்", supports_mayura=True),
    "te": SarvamLanguageSpec("te", "te-IN", "Telugu", "తెలుగు", supports_mayura=True),
    # Extended 12 Scheduled Indian Languages
    "as": SarvamLanguageSpec("as", "as-IN", "Assamese", "অসমীয়া", supports_mayura=False, supports_tts=False),
    "brx": SarvamLanguageSpec("brx", "brx-IN", "Bodo", "बड़ो", supports_mayura=False, supports_tts=False),
    "doi": SarvamLanguageSpec("doi", "doi-IN", "Dogri", "डोगरी", supports_mayura=False, supports_tts=False),
    "kok": SarvamLanguageSpec("kok", "kok-IN", "Konkani", "कोंकणी", supports_mayura=False, supports_tts=False),
    "ks": SarvamLanguageSpec("ks", "ks-IN", "Kashmiri", "कॉशुर", supports_mayura=False, supports_tts=False),
    "mai": SarvamLanguageSpec("mai", "mai-IN", "Maithili", "मैथिली", supports_mayura=False, supports_tts=False),
    "mni": SarvamLanguageSpec("mni", "mni-IN", "Manipuri", "ꯃꯩꯇꯩꯂꯣꯟ", supports_mayura=False, supports_tts=False),
    "ne": SarvamLanguageSpec("ne", "ne-IN", "Nepali", "नेपाली", supports_mayura=False, supports_tts=False),
    "sa": SarvamLanguageSpec("sa", "sa-IN", "Sanskrit", "संस्कृतम्", supports_mayura=False, supports_tts=False),
    "sat": SarvamLanguageSpec("sat", "sat-IN", "Santali", "ᱥᱟᱱᱛᱟᱲᱤ", supports_mayura=False, supports_tts=False),
    "sd": SarvamLanguageSpec("sd", "sd-IN", "Sindhi", "सिन्धी", supports_mayura=False, supports_tts=False),
    "ur": SarvamLanguageSpec("ur", "ur-IN", "Urdu", "اردو", supports_mayura=False, supports_tts=False),
}

_ALIASES: dict[str, str] = {
    "or": "od",
    "or-in": "od",
    "odia": "od",
    "oriya": "od",
    "eng": "en",
    "hin": "hi",
    "tam": "ta",
    "ben": "bn",
    "kan": "kn",
    "tel": "te",
    "mal": "ml",
    "mar": "mr",
    "guj": "gu",
    "pan": "pa",
    "urd": "ur",
}


def resolve_language(raw: Optional[str]) -> SarvamLanguageSpec:
    """Resolve an ISO code, BCP-47 tag, or alias into a canonical SarvamLanguageSpec."""
    if not raw:
        return SARVAM_LANGUAGES["en"]
    cleaned = raw.strip().lower().replace("_", "-")
    if cleaned in _ALIASES:
        return SARVAM_LANGUAGES[_ALIASES[cleaned]]
    base = cleaned.split("-", 1)[0]
    if base in _ALIASES:
        return SARVAM_LANGUAGES[_ALIASES[base]]
    return SARVAM_LANGUAGES.get(base, SARVAM_LANGUAGES["en"])


def to_bcp47(raw: Optional[str]) -> str:
    return resolve_language(raw).bcp47_code


def detect_indic_script_bcp47(text: str) -> Optional[str]:
    """Detect common Indian scripts in a short string (e.g., Aadhaar holder_name) for transliteration."""
    if not text:
        return None
    for ch in text:
        cp = ord(ch)
        if 0x0B80 <= cp <= 0x0BFF:
            return "ta-IN"
        if 0x0900 <= cp <= 0x097F:
            return "hi-IN"
        if 0x0980 <= cp <= 0x09FF:
            return "bn-IN"
        if 0x0C80 <= cp <= 0x0CFF:
            return "kn-IN"
        if 0x0C00 <= cp <= 0x0C7F:
            return "te-IN"
        if 0x0D00 <= cp <= 0x0D7F:
            return "ml-IN"
        if 0x0A80 <= cp <= 0x0AFF:
            return "gu-IN"
        if 0x0A00 <= cp <= 0x0A7F:
            return "pa-IN"
        if 0x0B00 <= cp <= 0x0B7F:
            return "od-IN"
        if 0x0600 <= cp <= 0x06FF:
            return "ur-IN"
    return None


def list_all_languages() -> list[SarvamLanguageSpec]:
    return list(SARVAM_LANGUAGES.values())
