import cv2


def versao_numerica(versao: str) -> tuple[int, int]:
    maior, menor = versao.split(".")[:2]
    return int(maior), int(menor)


def test_opencv_tem_versao_minima():
    assert versao_numerica(cv2.__version__) >= (4, 10)


def test_opencv_tem_detector_e_reconhecedor_de_rosto():
    assert hasattr(cv2, "FaceDetectorYN")
    assert hasattr(cv2, "FaceRecognizerSF")
