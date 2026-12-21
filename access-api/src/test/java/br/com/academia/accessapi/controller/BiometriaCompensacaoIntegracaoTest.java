package br.com.academia.accessapi.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import br.com.academia.accessapi.FaceServiceFalso;
import br.com.academia.accessapi.IntegracaoBase;
import br.com.academia.accessapi.Navegador;
import br.com.academia.accessapi.Navegador.Resposta;

/** REQ-14 (parte F7): sem resposta no prazo, a access-api compensa com DELETE. Prazos curtos só neste contexto. */
@TestPropertySource(properties = { "academia.face-service.timeout-cadastro=400ms",
    "academia.face-service.timeout-exclusao=300ms" })
class BiometriaCompensacaoIntegracaoTest extends IntegracaoBase {

    Navegador painel;
    String id;

    @BeforeEach
    void cadastrarMaria() {
        painel = navegador();
        painel.get("/api/auth/estado");
        painel.post("/api/auth/primeiro-acesso", Map.of("nome", "Diego", "email", "diego@academia.local",
            "senha", "Senha12345"));
        painel.post("/api/auth/login", Map.of("email", "diego@academia.local", "senha", "Senha12345"));
        id = painel.post("/api/alunos", Map.of("nome", "Maria Souza", "cpf", "52998224725",
            "consentimentoBiometria", true, "versaoTermo", "2026-12-v1")).corpo().get("id").asString();
    }

    @Test
    void semRespostaNoPrazoApagaOsVetoresEDevolve503ComOAlunoPendente() {
        FaceServiceFalso.atrasarCadastro(1500);

        Resposta resposta = painel.post("/api/alunos/" + id + "/biometria");

        assertThat(resposta.status()).isEqualTo(503);
        assertThat(resposta.corpo().get("code").asString()).isEqualTo("FACE_SERVICE_INDISPONIVEL");
        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("POST /rostos/" + id + "/cadastro?substituir=true",
            "DELETE /rostos/" + id);
        assertThat(painel.get("/api/alunos/" + id).corpo().get("biometria").asString()).isEqualTo("PENDENTE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM pendencia_biometria", Integer.class)).isZero();
    }

    @Test
    void seODeleteDaCompensacaoFalharFicaAPendenciaCompensacao() {
        FaceServiceFalso.atrasarCadastro(1500);
        FaceServiceFalso.exclusaoResponde(500);

        assertThat(painel.post("/api/alunos/" + id + "/biometria").status()).isEqualTo(503);

        var pendencia = jdbc.queryForMap("SELECT tipo, ultimo_erro FROM pendencia_biometria WHERE aluno_id = ?",
            UUID.fromString(id));
        assertThat(pendencia.get("tipo")).isEqualTo("COMPENSACAO");
        assertThat((String) pendencia.get("ultimo_erro")).isEqualTo("FaceServiceIndisponivelException");
    }

    @Test
    void cadastradaQueEstouraOPrazoVoltaAPendente() {
        assertThat(painel.post("/api/alunos/" + id + "/biometria").status()).isEqualTo(201);
        FaceServiceFalso.atrasarCadastro(1500);

        assertThat(painel.post("/api/alunos/" + id + "/biometria?substituir=true").status()).isEqualTo(503);

        assertThat(painel.get("/api/alunos/" + id).corpo().get("biometria").asString()).isEqualTo("PENDENTE");
    }

    @Test
    void faceServiceForaDoArDevolve503SemCompensar() {
        FaceServiceFalso.cadastroResponde(500, "{\"code\":\"ERRO_INTERNO\"}");

        assertThat(painel.post("/api/alunos/" + id + "/biometria").status()).isEqualTo(503);

        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("POST /rostos/" + id + "/cadastro?substituir=true");
    }
}
