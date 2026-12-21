package br.com.academia.accessapi.controller;

import java.util.UUID;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.academia.accessapi.dto.AlunoDetalheResposta;
import br.com.academia.accessapi.dto.AlunoResposta;
import br.com.academia.accessapi.dto.BiometriaResposta;
import br.com.academia.accessapi.dto.BuscaCpfRequest;
import br.com.academia.accessapi.dto.ConsentimentoRequest;
import br.com.academia.accessapi.dto.ConsentimentoResposta;
import br.com.academia.accessapi.dto.ContatoResposta;
import br.com.academia.accessapi.dto.NovoAlunoRequest;
import br.com.academia.accessapi.dto.PaginaResposta;
import br.com.academia.accessapi.dto.SituacaoRequest;
import br.com.academia.accessapi.model.enums.SituacaoAluno;
import br.com.academia.accessapi.security.CodigosDeMenu;
import br.com.academia.accessapi.security.Menu;
import br.com.academia.accessapi.service.AlunoService;
import br.com.academia.accessapi.service.BiometriaService;
import br.com.academia.accessapi.service.ExclusaoService;
import jakarta.validation.Valid;

@Menu(CodigosDeMenu.ALUNOS)
@RestController
@RequestMapping("/api/alunos")
public class AlunoController {

    private final AlunoService alunos;
    private final BiometriaService biometria;
    private final ExclusaoService exclusao;

    public AlunoController(AlunoService alunos, BiometriaService biometria, ExclusaoService exclusao) {
        this.alunos = alunos;
        this.biometria = biometria;
        this.exclusao = exclusao;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AlunoResposta criar(@Valid @RequestBody NovoAlunoRequest pedido) {
        return alunos.criar(pedido);
    }

    @GetMapping
    public PaginaResposta<AlunoResposta> listar(@RequestParam(required = false) String nome,
            @RequestParam(defaultValue = "0") int pagina) {
        return alunos.listar(nome, pagina);
    }

    /** CPF no corpo, nunca na URL (PJ-04). */
    @PostMapping("/busca")
    public AlunoResposta buscar(@Valid @RequestBody BuscaCpfRequest pedido) {
        return alunos.buscarPorCpf(pedido.cpf());
    }

    @GetMapping("/{id}")
    public AlunoDetalheResposta detalhar(@PathVariable UUID id) {
        return alunos.detalhar(id);
    }

    @GetMapping("/{id}/contato")
    public ContatoResposta contato(@PathVariable UUID id) {
        return alunos.contato(id);
    }

    @PatchMapping("/{id}/situacao")
    public AlunoResposta alterarSituacao(@PathVariable UUID id, @Valid @RequestBody SituacaoRequest pedido) {
        return alunos.alterarSituacao(id, SituacaoAluno.valueOf(pedido.situacao()));
    }

    @PostMapping("/{id}/biometria")
    @ResponseStatus(HttpStatus.CREATED)
    public BiometriaResposta cadastrarRosto(@PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean substituir) {
        return biometria.cadastrar(id, substituir);
    }

    /** 204 com os vetores apagados; 202 quando o face-service não respondeu e o job vai tentar de novo (CMP-14). */
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Boolean>> excluir(@PathVariable UUID id) {
        return exclusao.excluir(id) ? ResponseEntity.noContent().build()
            : ResponseEntity.accepted().body(Map.of("exclusaoPendente", true));
    }

    @DeleteMapping("/{id}/consentimento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revogarConsentimento(@PathVariable UUID id) {
        exclusao.revogar(id);
    }

    @PostMapping("/{id}/consentimento")
    @ResponseStatus(HttpStatus.CREATED)
    public ConsentimentoResposta novoConsentimento(@PathVariable UUID id, @Valid @RequestBody ConsentimentoRequest pedido) {
        return exclusao.novoConsentimento(id, pedido.versaoTermo());
    }
}
