package br.com.academia.accessapi.integration.face;

public class FaceServiceIndisponivelException extends RuntimeException {

    public FaceServiceIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
