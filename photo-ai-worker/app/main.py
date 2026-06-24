import time
from pathlib import Path

import cv2

from app.api_client import PhotoApiClient
from app.config import load_config
from app.image_preprocess import crop_bbox_with_margin, save_face_crop
from app.insightface_embedder import InsightFaceEmbedder


def process_server_sample_job(job, api_client, embedder):
    print(
        f"Processing server sample job={job['jobId']} "
        f"subject={job['subjectId']} mobileSample={job.get('mobileSampleId')}",
        flush=True,
    )
    local_path = Path(job["localPath"])
    image = cv2.imread(str(local_path))
    if image is None:
        raise RuntimeError(f"Cannot read enrollment crop: {local_path}")

    face = embedder.extract_single_face(image)
    payload = {
        "subjectId": job["subjectId"],
        "mobileSampleId": job.get("mobileSampleId"),
        "modelName": embedder.model_name,
        "modelVersion": embedder.model_version,
        "embeddingDim": embedder.embedding_dim,
        "embedding": face.embedding,
        "qualityScore": face.quality_score,
    }
    result = api_client.submit_server_sample_embedding(job["jobId"], payload)
    print(
        f"Processed server sample={result.get('serverSampleId')} "
        f"subject={result.get('subjectId')} status={result.get('status')}",
        flush=True,
    )


def process_photo_job(job, api_client, embedder):
    print(f"Processing photo job={job['jobId']} photo={job['photoId']}", flush=True)
    local_path = Path(job["localPath"])
    image = cv2.imread(str(local_path))
    if image is None:
        raise RuntimeError(f"Cannot read image: {local_path}")

    faces = embedder.extract_faces(image)
    print(f"InsightFace detected {len(faces)} face(s) for photo={job['photoId']}", flush=True)
    face_payloads = []
    crop_dir = local_path.parent.parent.parent / "faces" / local_path.stem

    for index, face in enumerate(faces, start=1):
        face_crop = crop_bbox_with_margin(
            image,
            face.left,
            face.top,
            face.right,
            face.bottom,
        )
        crop_path = crop_dir / f"face-{index}.jpg"
        save_face_crop(crop_path, face_crop)

        face_payloads.append(
            {
                "faceCropKey": str(crop_path),
                "bboxLeft": face.left,
                "bboxTop": face.top,
                "bboxRight": face.right,
                "bboxBottom": face.bottom,
                "qualityScore": face.quality_score,
                "embeddingDim": embedder.embedding_dim,
                "embedding": face.embedding,
            }
        )

    payload = {
        "photoId": job["photoId"],
        "modelName": embedder.model_name,
        "modelVersion": embedder.model_version,
        "embeddingDim": embedder.embedding_dim,
        "faces": face_payloads,
    }
    result = api_client.submit_faces(job["jobId"], payload)
    print(
        f"Processed photo={job['photoId']} faces={result.get('faceCount')} "
        f"matched={result.get('matchedCount')} status={result.get('photoStatus')}",
        flush=True,
    )


def run_once(api_client, embedder):
    did_work = False

    sample_jobs = api_client.claim_server_sample_jobs()
    for job in sample_jobs:
        did_work = True
        process_server_sample_job(job, api_client, embedder)

    photo_jobs = api_client.claim_jobs()
    for job in photo_jobs:
        did_work = True
        process_photo_job(job, api_client, embedder)

    if not did_work:
        print("No jobs claimed", flush=True)


def main():
    config = load_config()
    api_client = PhotoApiClient(config.api_base_url, config.worker_token)
    embedder = InsightFaceEmbedder(
        model_pack_name=config.insightface_model_name,
        model_name=config.server_model_name,
        model_version=config.server_model_version,
        det_size=config.insightface_det_size,
    )

    print("Photo AI worker started with InsightFace server embeddings", flush=True)
    while True:
        try:
            run_once(api_client, embedder)
        except Exception as error:
            print(f"Worker error: {error!r}", flush=True)

        if config.run_once:
            break

        time.sleep(config.poll_seconds)


if __name__ == "__main__":
    main()
