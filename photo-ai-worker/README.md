# Photo AI Worker - InsightFace 512D

Python worker for the dual-embedding face recognition flow.

The mobile app still uses TFLite MobileFaceNet 192D. This worker uses InsightFace to generate server-side 512D embeddings for:

- enrollment face crops sent by mobile;
- uploaded group photos / CCTV-like images.

## Setup

Use Python 3.12.

PowerShell:

```powershell
cd 05-Development\photo-ai-worker
py -3.12 -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
Copy-Item .env.example .env
```

Command Prompt:

```bat
cd 05-Development\photo-ai-worker
py -3.12 -m venv .venv
.venv\Scripts\activate.bat
pip install -r requirements.txt
copy .env.example .env
```

## Run

```powershell
$env:API_BASE_URL="http://localhost:8080"
$env:PHOTO_WORKER_TOKEN="local-photo-worker-token"
$env:INSIGHTFACE_MODEL_NAME="buffalo_l"
$env:SERVER_MODEL_NAME="insightface-buffalo-l"
$env:SERVER_MODEL_VERSION="2026-06-19"
python -m app.main
```

Run once:

```powershell
$env:RUN_ONCE="true"
python -m app.main
```

## Notes

- First run downloads the InsightFace model pack to the InsightFace cache.
- The default model pack is `buffalo_l`, which produces 512D normalized embeddings.
- Spring Boot must expose:
  - `/api/v1/face-test/internal/server-sample-jobs/claim`
  - `/api/v1/face-test/internal/server-sample-jobs/{jobId}/embedding`
  - `/internal/photo-test/jobs/claim`
  - `/internal/photo-test/jobs/{jobId}/faces`
- Check the InsightFace model license before production use.
