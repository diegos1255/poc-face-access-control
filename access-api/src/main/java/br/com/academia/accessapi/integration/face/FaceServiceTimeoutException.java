package br.com.academia.accessapi.integration.face;

/** Sem resposta no prazo: o face-service pode ter gravado mesmo assim (por isso a compensação). */
public class FaceServiceTimeoutException extends FaceServiceIndisponivelException {

    public FaceServiceTimeoutException(Throwable causa) {
        super("face-service sem resposta no prazo", causa);
    }
}
