# VietOCR Service

Internal FastAPI microservice for **local** contract amount OCR (no external AI).

## Endpoints

- `GET /health`
- `POST /extract-amounts` — multipart form:
  - `text` (optional): PDF text layer from Spring
  - `pages` (optional): PNG page images for scanned PDFs
  - `proposalTotal`, `proposalDeposit` (optional hints)

## Local run

```bash
cd 05-Development/vietocr-service
python -m venv .venv
.venv\Scripts\activate
pip install -r requirements.txt
uvicorn app.main:app --host 0.0.0.0 --port 8089
```

## Docker (compose profile `ocr` local / always-on in prod)

```bash
# Local — flag --profile phải đứng trước lệnh up
docker compose --profile ocr up -d --build vietocr

# Production (VPS)
docker compose -f docker-compose.prod.yml up -d vietocr
```

Image prod: `$CI_REGISTRY_IMAGE/ventourkid-vietocr:latest` (GitLab job `build-vietocr`).

Set `booking.contract.ocr.engine=vietocr` and `VIETOCR_BASE_URL=http://vietocr:8089` in the API.
