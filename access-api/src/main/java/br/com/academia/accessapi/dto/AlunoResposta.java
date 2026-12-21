package br.com.academia.accessapi.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

import br.com.academia.accessapi.model.enums.SituacaoAluno;
import br.com.academia.accessapi.model.enums.SituacaoBiometria;

public record AlunoResposta(UUID id, String nome, String cpfMascarado, SituacaoAluno situacao,
        SituacaoBiometria biometria, OffsetDateTime criadoEm) {

    @Override
    public String toString() {
        return "AlunoResposta[id=" + id + ", situacao=" + situacao + ", biometria=" + biometria + "]";
    }
}
