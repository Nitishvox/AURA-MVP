"""Small, deterministic parsers for the built-in offline assistant."""
from __future__ import annotations

import re

WORD_NUMBERS = {
    "one": 1, "two": 2, "three": 3, "four": 4, "five": 5, "six": 6, "seven": 7, "eight": 8,
    "nine": 9, "ten": 10, "eleven": 11, "twelve": 12, "fifteen": 15, "twenty": 20,
    "thirty": 30, "forty": 40, "forty-five": 45, "forty five": 45, "sixty": 60, "ninety": 90,
}

PHRASE_REPLACEMENTS = [
    (r"\bhalf an hour\b", "30 minutes"),
    (r"\bhalf hour\b", "30 minutes"),
    (r"\bone and a half hours?\b", "90 minutes"),
    (r"\bhalf (a )?(plate|bowl|cup|glass|serving|packet)\b", r"0.5 \2"),
    (r"\ban hour\b", "1 hour"),
    (r"\ba glass of water\b", "1 glass of water"),
    (r"\ba cup of water\b", "1 cup of water"),
    (r"\ba (plate|bowl|cup|glass|piece|slice|serving|packet) of\b", r"1 \1 of"),
]


def normalize_text(raw: str) -> str:
    text = " ".join(raw.strip().lower().split())
    for pattern, replacement in PHRASE_REPLACEMENTS:
        text = re.sub(pattern, replacement, text)
    for word, number in sorted(WORD_NUMBERS.items(), key=lambda item: -len(item[0])):
        text = re.sub(rf"\b{re.escape(word)}\b", str(number), text)
    return text


def parse_duration_minutes(value: str, unit: str) -> int:
    amount = float(value)
    if unit.startswith("h"):
        amount *= 60
    return max(1, int(round(amount)))


def infer_meal(hour: int) -> str:
    if hour < 11:
        return "breakfast"
    if hour < 15:
        return "lunch"
    if hour < 18:
        return "snack"
    return "dinner"


QUANTITY_RE = re.compile(
    r"^(?:(\d+(?:\.\d+)?)\s+)?(?:(piece|pieces|bowl|bowls|plate|plates|cup|cups|glass|glasses|"
    r"slice|slices|serving|servings|packet|packets)\s+)?(?:of\s+)?(.+)$"
)


def parse_food_phrase(phrase: str) -> tuple[float, str]:
    phrase = phrase.strip(" .!?")
    phrase = re.sub(r"^(?:some|a|an)\s+", "", phrase)
    match = QUANTITY_RE.match(phrase)
    if not match:
        return 1.0, phrase
    quantity = float(match.group(1)) if match.group(1) else 1.0
    name = match.group(3).strip()
    name = re.sub(r"^(?:some|a|an)\s+", "", name)
    return quantity, name


def clean_sentence(text: str) -> str:
    return text.strip().strip(".!?").strip()
