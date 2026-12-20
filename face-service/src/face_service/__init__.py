"""face-service: câmera, rosto e vetores da POC de catraca (ACAD-01)."""

import os

# Sem isto, o Media Foundation do Windows leva cerca de 9 s para abrir a webcam (medido: 9,2 s → 1,2 s).
# Precisa estar definido antes do primeiro import do cv2.
os.environ.setdefault("OPENCV_VIDEOIO_MSMF_ENABLE_HW_TRANSFORMS", "0")
