import io
import logging
import os
from decimal import Decimal, InvalidOperation
from functools import lru_cache
from typing import Annotated

from fastapi import FastAPI, File, Form, Header, HTTPException, UploadFile, status
from PIL import Image
from pydantic import BaseModel

from app.amount_parser import parse_contract_amounts, to_response_payload
from app.ocr_engine import recognize_pages

logger = logging.getLogger("ventourkids.vietocr")
logging.basicConfig(level=os.getenv("LOG_LEVEL", "INFO"))


class Settings(BaseModel):
    api_key: str = os.getenv("VIETOCR_API_KEY", "")
    min_text_chars: int = int(os.getenv("VIETOCR_MIN_TEXT_CHARS", "80"))


class ExtractAmountsResponse(BaseModel):
    engine: str
    mode: str
    totalAmount: float | None
    depositAmount: float | None
    currency: str
    confidence: float
    rawText: str
    pageCount: int
    proposalHints: dict
    parseNotes: list[str]


app = FastAPI(title="VentourKids VietOCR Service", version="1.0.0")


@lru_cache
def settings() -> Settings:
    return Settings()


def require_api_key(authorization: str | None) -> None:
    expected = settings().api_key
    if not expected:
        return
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Missing API key")
    token = authorization.removeprefix("Bearer ").strip()
    if token != expected:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid API key")


def _optional_decimal(value: str | None) -> Decimal | None:
    if value is None or not str(value).strip():
        return None
    try:
        return Decimal(str(value).strip().replace(",", ""))
    except (InvalidOperation, ValueError):
        return None


def _load_images(pages: list[UploadFile]) -> list[Image.Image]:
    images: list[Image.Image] = []
    for page in pages:
        raw = page.file.read()
        if not raw:
            continue
        image = Image.open(io.BytesIO(raw))
        images.append(image.convert("RGB"))
    return images


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok", "service": "vietocr"}


@app.post("/extract-amounts", response_model=ExtractAmountsResponse)
async def extract_amounts(
    authorization: Annotated[str | None, Header()] = None,
    text: Annotated[str | None, Form()] = None,
    proposal_total: Annotated[str | None, Form()] = None,
    proposal_deposit: Annotated[str | None, Form()] = None,
    pages: Annotated[list[UploadFile] | None, File()] = None,
) -> ExtractAmountsResponse:
    require_api_key(authorization)

    proposal_total_amount = _optional_decimal(proposal_total)
    proposal_deposit_amount = _optional_decimal(proposal_deposit)
    proposal_hints = {
        "proposalTotal": float(proposal_total_amount) if proposal_total_amount is not None else None,
        "proposalDeposit": float(proposal_deposit_amount) if proposal_deposit_amount is not None else None,
    }

    normalized_text = (text or "").strip()
    page_count = 0
    mode = "TEXT"

    if len(normalized_text.replace(" ", "")) >= settings().min_text_chars:
        raw_text = normalized_text
    else:
        upload_pages = pages or []
        images = _load_images(upload_pages)
        if not images:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="Provide PDF text or at least one page image",
            )
        mode = "VIETOCR"
        raw_text, page_count = recognize_pages(images)

    if not raw_text.strip():
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="OCR produced no readable text",
        )

    parsed = parse_contract_amounts(
        raw_text,
        proposal_total=proposal_total_amount,
        proposal_deposit=proposal_deposit_amount,
    )
    payload = to_response_payload(
        parsed,
        engine="vietocr",
        mode=mode,
        raw_text=raw_text,
        page_count=page_count,
        proposal_hints=proposal_hints,
    )
    return ExtractAmountsResponse(**payload)
