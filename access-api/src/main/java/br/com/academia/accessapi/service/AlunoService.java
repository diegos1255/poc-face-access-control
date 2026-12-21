package br.com.academia.accessapi.service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.academia.accessapi.dto.AlunoDetalheResposta;
import br.com.academia.accessapi.dto.AlunoResposta;
import br.com.academia.accessapi.dto.ContatoResposta;
import br.com.academia.accessapi.dto.NovoAlunoRequest;
import br.com.academia.accessapi.dto.PaginaResposta;
import br.com.academia.accessapi.exception.ApiException;
import br.com.academia.accessapi.mapper.AlunoMapper;
import br.com.academia.accessapi.model.Aluno;
import br.com.academia.accessapi.model.Consentimento;
import br.com.academia.accessapi.model.enums.SituacaoAluno;
import br.com.academia.accessapi.repository.AlunoRepository;
import br.com.academia.accessapi.repository.ConsentimentoRepository;
import br.com.academia.accessapi.security.UsuarioAtual;

@Service
public class AlunoService {

    static final int TAMANHO_PAGINA = 20;

    private final AlunoRepository alunos;
    private final ConsentimentoRepository consentimentos;
    private final CifradorDados cifrador;
    private final TermoService termo;
    private final UsuarioAtual usuarioAtual;
    private final AlunoMapper mapper;
    private final Clock relogio;

    public AlunoService(AlunoRepository alunos, ConsentimentoRepository consentimentos, CifradorDados cifrador,
            TermoService termo, UsuarioAtual usuarioAtual, AlunoMapper mapper, Clock relogio) {
        this.alunos = alunos;
        this.consentimentos = consentimentos;
        this.cifrador = cifrador;
        this.termo = termo;
        this.usuarioAtual = usuarioAtual;
        this.mapper = mapper;
        this.relogio = relogio;
    }

    /** Aluno e consentimento na mesma transação; criado_por e registrado_por vêm do usuário logado (PJ-02). */
    @Transactional
    public AlunoResposta criar(NovoAlunoRequest pedido) {
        if (!termo.versaoVigente().equals(pedido.versaoTermo())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "TERMO_DESATUALIZADO",
                "o termo aceito não é a versão vigente; mostre o termo atual ao aluno");
        }
        String hash = cifrador.hashCpf(pedido.cpf());
        if (alunos.existsByCpfHash(hash)) {
            throw cpfRepetido();
        }
        UUID logado = usuarioAtual.obter().id();
        var aluno = new Aluno();
        aluno.setNome(pedido.nome());
        aluno.setCpf(pedido.cpf());
        aluno.setCpfHash(hash);
        aluno.setTelefone(pedido.telefone());
        aluno.setEmail(pedido.email());
        aluno.setCriadoPor(logado);
        try {
            aluno = alunos.saveAndFlush(aluno);
        } catch (DataIntegrityViolationException e) {
            throw cpfRepetido();
        }
        consentimentos.save(new Consentimento(aluno.getId(), pedido.versaoTermo(), OffsetDateTime.now(relogio), logado));
        return mapper.paraResposta(aluno);
    }

    @Transactional(readOnly = true)
    public PaginaResposta<AlunoResposta> listar(String nome, int pagina) {
        var pedido = PageRequest.of(Math.max(pagina, 0), TAMANHO_PAGINA, Sort.by("nome", "id"));
        var resultado = alunos.findBySituacaoNotAndNomeContainingIgnoreCase(SituacaoAluno.EXCLUIDO,
            nome == null ? "" : nome.strip(), pedido);
        return new PaginaResposta<>(resultado.map(mapper::paraResposta).getContent(), resultado.getNumber(),
            resultado.getSize(), resultado.getTotalElements(), resultado.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AlunoResposta buscarPorCpf(String cpf) {
        return alunos.findByCpfHash(cifrador.hashCpf(cpf)).map(mapper::paraResposta)
            .orElseThrow(() -> ApiException.naoEncontrado("nenhum aluno com esse CPF"));
    }

    @Transactional(readOnly = true)
    public AlunoDetalheResposta detalhar(UUID id) {
        var aluno = buscar(id);
        var consentimento = consentimentos.findTopByAlunoIdOrderByAceitoEmDesc(id).orElse(null);
        return mapper.paraDetalhe(aluno, consentimento);
    }

    @Transactional(readOnly = true)
    public ContatoResposta contato(UUID id) {
        var aluno = buscar(id);
        return new ContatoResposta(aluno.getTelefone(), aluno.getEmail());
    }

    @Transactional
    public AlunoResposta alterarSituacao(UUID id, SituacaoAluno situacao) {
        var aluno = alunos.travar(id).orElseThrow(() -> ApiException.naoEncontrado("aluno não encontrado"));
        if (aluno.getSituacao() == SituacaoAluno.EXCLUIDO) {
            throw alunoExcluido();
        }
        aluno.setSituacao(situacao);
        return mapper.paraResposta(aluno);
    }

    private Aluno buscar(UUID id) {
        return alunos.findById(id).orElseThrow(() -> ApiException.naoEncontrado("aluno não encontrado"));
    }

    static ApiException alunoExcluido() {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "ALUNO_EXCLUIDO", "o aluno foi excluído");
    }

    private static ApiException cpfRepetido() {
        return new ApiException(HttpStatus.CONFLICT, "CPF_JA_CADASTRADO", "já existe um aluno com esse CPF");
    }
}
