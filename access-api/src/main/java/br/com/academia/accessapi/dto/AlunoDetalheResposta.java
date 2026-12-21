package br.com.academia.accessapi.dto;

import java.util.UUID;

import br.com.academia.accessapi.model.enums.SituacaoAluno;
import br.com.academia.accessapi.model.enums.SituacaoBiometria;

/** Sem telefone e e-mail: esses só vêm no /contato, quando a recepção abre o "olhinho". */
public record AlunoDetalheResposta(UUID id, String nome, String cpfMascarado, SituacaoAluno situacao,
        SituacaoBiometria biometria, ConsentimentoResposta consentimento) {

    @Override
    public String toString() {
        return "AlunoDetalheResposta[id=" + id + ", situacao=" + situacao + ", biometria=" + biometria + "]";
    }
}
