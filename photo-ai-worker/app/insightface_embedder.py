from dataclasses import dataclass

import numpy as np
from insightface.app import FaceAnalysis


@dataclass(frozen=True)
class InsightFaceEmbedding:
    left: float
    top: float
    right: float
    bottom: float
    quality_score: float
    embedding: list[float]


class InsightFaceEmbedder:
    embedding_dim = 512

    def __init__(self, model_pack_name: str, model_name: str, model_version: str, det_size: int):
        self.model_name = model_name
        self.model_version = model_version
        self.app = FaceAnalysis(
            name=model_pack_name,
            providers=["CPUExecutionProvider"],
        )
        self.app.prepare(ctx_id=-1, det_size=(det_size, det_size))

    def extract_faces(self, image_bgr):
        faces = self.app.get(image_bgr)
        results = []
        for face in faces:
            embedding = _normalize_embedding(face.normed_embedding)
            left, top, right, bottom = [float(value) for value in face.bbox]
            results.append(
                InsightFaceEmbedding(
                    left=left,
                    top=top,
                    right=right,
                    bottom=bottom,
                    quality_score=float(getattr(face, "det_score", 0.0) or 0.0),
                    embedding=embedding,
                )
            )
        results.sort(key=lambda item: (item.right - item.left) * (item.bottom - item.top), reverse=True)
        return results

    def extract_single_face(self, image_bgr):
        faces = self.extract_faces(image_bgr)
        if not faces:
            raise ValueError("InsightFace did not detect a face in the enrollment crop")
        return faces[0]


def _normalize_embedding(embedding):
    vector = np.asarray(embedding, dtype=np.float32)
    norm = np.linalg.norm(vector)
    if norm == 0 or np.isnan(norm) or np.isinf(norm):
        raise ValueError("InsightFace returned an invalid embedding")
    return (vector / norm).astype(float).tolist()
