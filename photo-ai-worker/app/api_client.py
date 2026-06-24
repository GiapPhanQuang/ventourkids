import requests


class PhotoApiClient:
    def __init__(self, base_url: str, worker_token: str):
        self.base_url = base_url.rstrip("/")
        self.session = requests.Session()
        self.session.headers.update({"X-Photo-Worker-Token": worker_token})

    def claim_jobs(self):
        response = self.session.post(f"{self.base_url}/internal/photo-test/jobs/claim", timeout=15)
        response.raise_for_status()
        body = response.json()
        return body.get("data", {}).get("jobs", [])

    def claim_server_sample_jobs(self):
        response = self.session.post(
            f"{self.base_url}/api/v1/face-test/internal/server-sample-jobs/claim",
            timeout=15,
        )
        response.raise_for_status()
        body = response.json()
        return body.get("data", {}).get("jobs", [])

    def submit_server_sample_embedding(self, job_id: str, payload: dict):
        response = self.session.post(
            f"{self.base_url}/api/v1/face-test/internal/server-sample-jobs/{job_id}/embedding",
            json=payload,
            timeout=60,
        )
        response.raise_for_status()
        return response.json().get("data", {})

    def submit_faces(self, job_id: str, payload: dict):
        response = self.session.post(
            f"{self.base_url}/internal/photo-test/jobs/{job_id}/faces",
            json=payload,
            timeout=60,
        )
        response.raise_for_status()
        return response.json().get("data", {})
