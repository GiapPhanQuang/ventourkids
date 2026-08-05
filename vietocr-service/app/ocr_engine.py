"""Lazy VietOCR predictor for scanned contract pages."""

from __future__ import annotations

import logging
import os
from functools import lru_cache
from typing import Iterable

from PIL import Image

logger = logging.getLogger("ventourkids.vietocr")


@lru_cache
def _predictor():
    from vietocr.tool.config import Cfg
    from vietocr.tool.predictor import Predictor

    config_name = os.getenv("VIETOCR_CONFIG", "vgg_transformer")
    device = os.getenv("VIETOCR_DEVICE", "cpu")
    config = Cfg.load_config_from_name(config_name)
    config["device"] = device
    config["predictor"]["beamsearch"] = False
    logger.info("Loading VietOCR config=%s device=%s", config_name, device)
    return Predictor(config)


def recognize_pages(images: Iterable[Image.Image]) -> tuple[str, int]:
    predictor = _predictor()
    chunks: list[str] = []
    page_count = 0
    for image in images:
        page_count += 1
        text = predictor.predict(image) or ""
        chunks.append(text.strip())
    return "\n".join(chunk for chunk in chunks if chunk), page_count
