"""Language detection and script consistency helpers for Tamil, English, and Thanglish."""

from __future__ import annotations

import re
from typing import Literal

LanguageCode = Literal["en", "ta", "thanglish"]

_TAMIL_CHAR_RE = re.compile(r"[\u0b80-\u0bff]")
_LATIN_WORD_RE = re.compile(r"[a-zA-Z]+")

# Common Romanized Tamil (Thanglish) vocabulary markers
_THANGLISH_MARKERS = frozenset(
    {
        "naan",
        "nan",
        "nee",
        "neenga",
        "unga",
        "unna",
        "unnakita",
        "enna",
        "epdi",
        "eppadi",
        "enga",
        "enge",
        "eppo",
        "eppothu",
        "yaar",
        "yaaru",
        "yethukku",
        "yen",
        "irukku",
        "irukka",
        "iruken",
        "irukken",
        "illai",
        "illa",
        "panna",
        "pannu",
        "pannunga",
        "pannitten",
        "panniduren",
        "pannalam",
        "pannuvom",
        "sollu",
        "sollunga",
        "solren",
        "solliduren",
        "kudunga",
        "kuduthu",
        "vaanga",
        "vaa",
        "varen",
        "po",
        "pogalam",
        "poren",
        "sari",
        "seri",
        "aama",
        "ama",
        "vanakkam",
        "nandri",
        "naalaiku",
        "naalaikku",
        "innaiku",
        "innaikku",
        "nethu",
        "manikku",
        "mani",
        "kaalai",
        "maalai",
        "iravu",
        "veedu",
        "veetuku",
        "amma",
        "appa",
        "anna",
        "akka",
        "thambi",
        "thangachi",
        "kitta",
        "romba",
        "konjam",
        "mukkiyam",
        "nyabagam",
        "maranthuten",
        "puriyuthu",
        "purinjidhu",
        "theriyum",
        "theriyala",
        "venum",
        "vendam",
        "vei",
        "vaikka",
        "anuppu",
        "anuppunga",
        "paaru",
        "paarunga",
        "pesu",
        "pesunga",
        "pesuren",
        "edhavadhu",
        "ellaam",
        "ellam",
        "idhu",
        "adhu",
        "indha",
        "andha",
        "machan",
        "machi",
        "da",
        "di",
        "pa",
        "bro",
        "la",
        "ku",
        "kku",
        "oda",
        "aal",
    }
)


def contains_tamil_script(text: str) -> bool:
    """Return True if the text contains any Tamil Unicode characters."""
    return bool(_TAMIL_CHAR_RE.search(text))


def detect_language(text: str) -> LanguageCode:
    """Detect whether text is Tamil script, Thanglish (Romanized Tamil), or English."""
    clean = text.strip()
    if not clean:
        return "en"

    tamil_chars = len(_TAMIL_CHAR_RE.findall(clean))
    latin_words = [w.lower() for w in _LATIN_WORD_RE.findall(clean)]

    if tamil_chars >= 2:
        return "ta"

    # Match standalone Thanglish tokens and common Tamil suffixes (-ku, -kku, -la, -oda)
    hits = sum(1 for w in latin_words if w in _THANGLISH_MARKERS)
    suffix_hits = sum(
        1
        for w in latin_words
        if len(w) >= 4
        and any(w.endswith(suf) for suf in ("-ku", "-kku", "-la", "-oda", "-kitta", "pannu", "sollu", "ikku"))
    )
    hyphen_suffix = len(re.findall(r"\b[a-zA-Z]{2,}-(?:ku|kku|la|oda|kitta|aa|nu|um|a)\b", clean, re.I))

    if hits >= 2 or (hits >= 1 and (hyphen_suffix >= 1 or suffix_hits >= 1)):
        return "thanglish"
    if hyphen_suffix >= 1:
        return "thanglish"
    if hits == 1 and len(latin_words) <= 4:
        return "thanglish"
    return "en"


def check_script_consistency(expected_lang: LanguageCode, reply: str) -> tuple[bool, str]:
    """Check whether assistant reply matches the expected language script policy."""
    has_tamil = contains_tamil_script(reply)
    if expected_lang == "thanglish" and has_tamil:
        return False, "Thanglish reply must use Roman/English letters only (no Tamil script)."
    if expected_lang == "en" and has_tamil:
        return False, "English reply should not contain Tamil script."
    if expected_lang == "ta" and not has_tamil:
        return False, "Tamil script query should receive a Tamil script reply."
    return True, "ok"
