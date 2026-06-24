import cv2
import numpy as np


def crop_face_with_margin(image_bgr, face, margin_x_ratio=0.22, margin_y_ratio=0.28):
    image_height, image_width = image_bgr.shape[:2]
    face_width = face.right - face.left
    face_height = face.bottom - face.top

    margin_x = face_width * margin_x_ratio
    margin_y = face_height * margin_y_ratio

    left = max(0, int(face.left - margin_x))
    top = max(0, int(face.top - margin_y))
    right = min(image_width, int(face.right + margin_x))
    bottom = min(image_height, int(face.bottom + margin_y))

    if right <= left or bottom <= top:
        raise ValueError("Invalid face crop bounds")

    return image_bgr[top:bottom, left:right]


def align_and_crop_face(image_bgr, face, margin_x_ratio=0.22, margin_y_ratio=0.28):
    if face.left_eye is None or face.right_eye is None:
        return crop_face_with_margin(image_bgr, face, margin_x_ratio, margin_y_ratio)

    left_eye = face.left_eye
    right_eye = face.right_eye
    eyes_center = ((left_eye.x + right_eye.x) * 0.5, (left_eye.y + right_eye.y) * 0.5)
    angle = np.degrees(np.arctan2(right_eye.y - left_eye.y, right_eye.x - left_eye.x))
    rotation = cv2.getRotationMatrix2D(eyes_center, angle, 1.0)
    image_height, image_width = image_bgr.shape[:2]
    rotated = cv2.warpAffine(
        image_bgr,
        rotation,
        (image_width, image_height),
        flags=cv2.INTER_LINEAR,
        borderMode=cv2.BORDER_REPLICATE,
    )

    box_points = np.array(
        [
            [face.left, face.top],
            [face.right, face.top],
            [face.right, face.bottom],
            [face.left, face.bottom],
        ],
        dtype=np.float32,
    )
    rotated_points = cv2.transform(np.array([box_points]), rotation)[0]
    left, top = rotated_points.min(axis=0)
    right, bottom = rotated_points.max(axis=0)

    aligned_face = type(face)(
        left=float(left),
        top=float(top),
        right=float(right),
        bottom=float(bottom),
        quality_score=face.quality_score,
        left_eye=None,
        right_eye=None,
        nose_tip=None,
        mouth_center=None,
    )
    return crop_face_with_margin(rotated, aligned_face, margin_x_ratio, margin_y_ratio)


def save_face_crop(path, face_crop_bgr):
    path.parent.mkdir(parents=True, exist_ok=True)
    cv2.imwrite(str(path), face_crop_bgr)


def crop_bbox_with_margin(image_bgr, left, top, right, bottom, margin_ratio=0.12):
    image_height, image_width = image_bgr.shape[:2]
    width = right - left
    height = bottom - top
    margin_x = width * margin_ratio
    margin_y = height * margin_ratio

    crop_left = max(0, int(left - margin_x))
    crop_top = max(0, int(top - margin_y))
    crop_right = min(image_width, int(right + margin_x))
    crop_bottom = min(image_height, int(bottom + margin_y))

    if crop_right <= crop_left or crop_bottom <= crop_top:
        raise ValueError("Invalid InsightFace crop bounds")

    return image_bgr[crop_top:crop_bottom, crop_left:crop_right]
