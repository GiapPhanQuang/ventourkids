FROM python:3.12-slim

WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends libglib2.0-0 libgl1 \
    && rm -rf /var/lib/apt/lists/*

COPY requirements.txt ./
RUN pip install --no-cache-dir --upgrade pip \
    && pip install --no-cache-dir -r requirements.txt

COPY app app

ENV API_BASE_URL=http://api:8080
ENV PHOTO_WORKER_TOKEN=local-photo-worker-token
ENV INSIGHTFACE_MODEL_NAME=buffalo_l
ENV INSIGHTFACE_DET_SIZE=640
ENV SERVER_MODEL_NAME=insightface-buffalo-l
ENV SERVER_MODEL_VERSION=2026-06-19
ENV POLL_SECONDS=3
ENV RUN_ONCE=false
ENV PYTHONUNBUFFERED=1

CMD ["python", "-m", "app.main"]
