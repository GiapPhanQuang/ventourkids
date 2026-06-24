import os
from dataclasses import dataclass


@dataclass(frozen=True)
class WorkerConfig:
    api_base_url: str
    worker_token: str
    insightface_model_name: str
    insightface_det_size: int
    server_model_name: str
    server_model_version: str
    poll_seconds: float
    run_once: bool


def load_config() -> WorkerConfig:
    return WorkerConfig(
        api_base_url=os.getenv("API_BASE_URL", "http://localhost:8080").rstrip("/"),
        worker_token=os.getenv("PHOTO_WORKER_TOKEN", "local-photo-worker-token"),
        insightface_model_name=os.getenv("INSIGHTFACE_MODEL_NAME", "buffalo_l"),
        insightface_det_size=int(os.getenv("INSIGHTFACE_DET_SIZE", "640")),
        server_model_name=os.getenv("SERVER_MODEL_NAME", "insightface-buffalo-l"),
        server_model_version=os.getenv("SERVER_MODEL_VERSION", "2026-06-19"),
        poll_seconds=float(os.getenv("POLL_SECONDS", "3")),
        run_once=os.getenv("RUN_ONCE", "false").lower() == "true",
    )
