"""Parse contract total / deposit amounts from Vietnamese OCR text."""

from __future__ import annotations

import re
from dataclasses import dataclass
from decimal import Decimal, InvalidOperation
from typing import Any

TOTAL_KEYWORDS = (
    "tổng giá trị",
    "tong gia tri",
    "tổng cộng",
    "tong cong",
    "thành tiền",
    "thanh tien",
    "giá trị hợp đồng",
    "gia tri hop dong",
    "tổng tiền",
    "tong tien",
    "tổng thanh toán",
    "tong thanh toan",
)

DEPOSIT_KEYWORDS = (
    "tiền cọc",
    "tien coc",
    "đặt cọc",
    "dat coc",
    "cọc",
    "coc",
)

AMOUNT_PATTERN = re.compile(
    r"(?P<amount>\d[\d.,\s]{2,}(?:\.\d{1,2})?)\s*(?:đ|vnđ|vnd|dong)?",
    re.IGNORECASE,
)


@dataclass
class ParsedAmounts:
    total_amount: Decimal | None
    deposit_amount: Decimal | None
    currency: str
    confidence: float
    parse_notes: list[str]


def _normalize_text(text: str) -> str:
    return re.sub(r"\s+", " ", (text or "").strip().lower())


def _parse_number(raw: str) -> Decimal | None:
    cleaned = raw.strip().replace(" ", "")
    if not cleaned:
        return None
    if "," in cleaned and "." in cleaned:
        if cleaned.rfind(",") > cleaned.rfind("."):
            cleaned = cleaned.replace(".", "").replace(",", ".")
        else:
            cleaned = cleaned.replace(",", "")
    else:
        cleaned = cleaned.replace(",", "")
        if cleaned.count(".") > 1:
            cleaned = cleaned.replace(".", "")
        elif cleaned.count(".") == 1:
            integer, fraction = cleaned.split(".", 1)
            if len(fraction) == 3 and fraction.isdigit():
                cleaned = integer + fraction
    try:
        value = Decimal(cleaned)
        return value if value > 0 else None
    except (InvalidOperation, ValueError):
        return None


def _find_amount_near_keywords(text: str, keywords: tuple[str, ...]) -> tuple[Decimal | None, str | None]:
    normalized = _normalize_text(text)
    for keyword in keywords:
        start = 0
        while True:
            index = normalized.find(keyword, start)
            if index < 0:
                break
            window = normalized[index : index + len(keyword) + 80]
            match = AMOUNT_PATTERN.search(window)
            if match:
                amount = _parse_number(match.group("amount"))
                if amount is not None:
                    return amount, keyword
            start = index + len(keyword)
    return None, None


def _largest_amount(text: str) -> Decimal | None:
    candidates: list[Decimal] = []
    for match in AMOUNT_PATTERN.finditer(text or ""):
        amount = _parse_number(match.group("amount"))
        if amount is not None and amount >= Decimal("1000"):
            candidates.append(amount)
    if not candidates:
        return None
    return max(candidates)


def parse_contract_amounts(
    text: str,
    proposal_total: Decimal | None = None,
    proposal_deposit: Decimal | None = None,
) -> ParsedAmounts:
    notes: list[str] = []
    total, total_kw = _find_amount_near_keywords(text, TOTAL_KEYWORDS)
    deposit, deposit_kw = _find_amount_near_keywords(text, DEPOSIT_KEYWORDS)

    if total is None:
        total = _largest_amount(text)
        if total is not None:
            notes.append("total_from_largest_amount")
    elif total_kw:
        notes.append(f"total_keyword:{total_kw}")

    if deposit is None and deposit_kw is None:
        # Avoid treating total line as deposit when only one amount exists.
        if total is not None and proposal_deposit is not None:
            for match in AMOUNT_PATTERN.finditer(text or ""):
                amount = _parse_number(match.group("amount"))
                if amount is not None and amount != total and amount == proposal_deposit:
                    deposit = amount
                    notes.append("deposit_matched_proposal")
                    break
    elif deposit_kw:
        notes.append(f"deposit_keyword:{deposit_kw}")

    confidence = 0.35
    if total is not None:
        confidence += 0.25
    if deposit is not None:
        confidence += 0.15
    if total_kw or deposit_kw:
        confidence += 0.15
    if proposal_total is not None and total is not None and total == proposal_total:
        confidence += 0.05
    if proposal_deposit is not None and deposit is not None and deposit == proposal_deposit:
        confidence += 0.05
    confidence = min(confidence, 0.98)

    return ParsedAmounts(
        total_amount=total,
        deposit_amount=deposit,
        currency="VND",
        confidence=confidence,
        parse_notes=notes,
    )


def to_response_payload(
    parsed: ParsedAmounts,
    *,
    engine: str,
    mode: str,
    raw_text: str,
    page_count: int,
    proposal_hints: dict[str, Any] | None = None,
) -> dict[str, Any]:
    return {
        "engine": engine,
        "mode": mode,
        "totalAmount": float(parsed.total_amount) if parsed.total_amount is not None else None,
        "depositAmount": float(parsed.deposit_amount) if parsed.deposit_amount is not None else None,
        "currency": parsed.currency,
        "confidence": parsed.confidence,
        "rawText": raw_text,
        "pageCount": page_count,
        "proposalHints": proposal_hints or {},
        "parseNotes": parsed.parse_notes,
    }
