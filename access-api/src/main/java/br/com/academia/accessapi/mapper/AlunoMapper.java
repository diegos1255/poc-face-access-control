package br.com.academia.accessapi.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import br.com.academia.accessapi.dto.AlunoDetalheResposta;
import br.com.academia.accessapi.dto.AlunoResposta;
import br.com.academia.accessapi.dto.ConsentimentoResposta;
import br.com.academia.accessapi.model.Aluno;
import br.com.academia.accessapi.model.Consentimento;
import br.com.academia.accessapi.service.Cpf;

@Mapper(imports = Cpf.class)
public interface AlunoMapper {

    @Mapping(target = "cpfMascarado", expression = "java(Cpf.mascarar(aluno.getCpf()))")
    @Mapping(target = "criadoEm", source = "createdDate")
    AlunoResposta paraResposta(Aluno aluno);

    @Mapping(target = "id", source = "aluno.id")
    @Mapping(target = "nome", source = "aluno.nome")
    @Mapping(target = "situacao", source = "aluno.situacao")
    @Mapping(target = "biometria", source = "aluno.biometria")
    @Mapping(target = "cpfMascarado", expression = "java(Cpf.mascarar(aluno.getCpf()))")
    @Mapping(target = "consentimento", source = "consentimento")
    AlunoDetalheResposta paraDetalhe(Aluno aluno, Consentimento consentimento);

    @Mapping(target = "vigente", expression = "java(consentimento.vigente())")
    ConsentimentoResposta paraResposta(Consentimento consentimento);
}
