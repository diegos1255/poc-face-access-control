package br.com.academia.accessapi.exception;

/** Falha ao decifrar um campo: chave trocada ou dado corrompido (CMP-11). */
public class DadoIlegivelException extends RuntimeException {

    private final transient Object alunoId;

    public DadoIlegivelException() {
        this(null);
    }

    public DadoIlegivelException(Object alunoId) {
        super("dado cifrado ilegível");
        this.alunoId = alunoId;
    }

    public Object getAlunoId() {
        return alunoId;
    }
}
