package br.com.academia.accessapi.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.TestPropertySource;

import br.com.academia.accessapi.FaceServiceFalso;
import br.com.academia.accessapi.IntegracaoBase;
import br.com.academia.accessapi.Navegador;

/** REQ-16: um rosto em um cadastro só; pendências de outros alunos resolvidas antes do cadastro (D-12). */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = "academia.face-service.timeout-exclusao=300ms")
class RostoDeOutroAlunoIntegracaoTest extends IntegracaoBase {

    static final Map<String, Object> JOAO = Map.of("nome", "João Lima", "cpf", "111.444.777-35",
        "consentimentoBiometria", true, "versaoTermo", "2026-12-v1");

    @Autowired
    DataSource dataSource;

    Navegador recepcao;
    String maria;

    @BeforeEach
    void preparar() {
        recepcao = PreparoDeAluno.recepcaoLogada(this::navegador);
        maria = PreparoDeAluno.criarMariaComRosto(recepcao);
        FaceServiceFalso.PEDIDOS.clear();
    }

    String criarJoao() {
        var criado = recepcao.post("/api/alunos", JOAO);
        assertThat(criado.status()).isEqualTo(201);
        return criado.corpo().get("id").asString();
    }

    static String corpoDoRostoDeOutro(String outro) {
        return "{\"timestamp\":\"2026-12-21T10:00:00Z\",\"status\":409,\"code\":\"ROSTO_DE_OUTRO_ALUNO\","
            + "\"message\":\"Este rosto já está cadastrado para outro aluno.\",\"fieldErrors\":[],"
            + "\"outroAlunoId\":\"" + outro + "\"}";
    }

    String biometriaDo(String id) {
        return jdbc.queryForObject("SELECT biometria FROM aluno WHERE id = ?::uuid", String.class, id);
    }

    @Test
    void rostoDeOutroAlunoRepassa409ComOOutroIdEOAlunoContinuaPendente(CapturedOutput saida) {
        String joao = criarJoao();
        FaceServiceFalso.cadastroResponde(409, corpoDoRostoDeOutro(maria));

        var resposta = recepcao.post("/api/alunos/" + joao + "/biometria");

        assertThat(resposta.status()).isEqualTo(409);
        assertThat(resposta.corpo().get("code").asString()).isEqualTo("ROSTO_DE_OUTRO_ALUNO");
        assertThat(resposta.corpo().get("message").asString()).isEqualTo("Este rosto já está cadastrado para outro aluno.");
        assertThat(resposta.corpo().get("outroAlunoId").asString()).isEqualTo(maria);
        assertThat(biometriaDo(joao)).isEqualTo("PENDENTE");
        assertThat(saida.getOut()).contains("aluno_id=" + joao).contains("outro_aluno_id=" + maria)
            .contains("ROSTO_DE_OUTRO_ALUNO").doesNotContain("João Lima");
    }

    @Test
    void alunoCadastradaContinuaCadastradaDepoisDo409() {
        FaceServiceFalso.cadastroResponde(409, corpoDoRostoDeOutro("6b1f8f4e-2c1a-4a51-9d1e-0c9d5e7a1b23"));

        var resposta = recepcao.post("/api/alunos/" + maria + "/biometria?substituir=true");

        assertThat(resposta.status()).isEqualTo(409);
        assertThat(biometriaDo(maria)).isEqualTo("CADASTRADA");
    }

    @Test
    void outrosErrosNaoLevamOutroAlunoId() {
        String joao = criarJoao();
        FaceServiceFalso.cadastroResponde(409, "{\"code\":\"CADASTRO_EM_ANDAMENTO\",\"message\":\"outro\"}");

        var resposta = recepcao.post("/api/alunos/" + joao + "/biometria");

        assertThat(resposta.status()).isEqualTo(409);
        assertThat(resposta.corpo().has("outroAlunoId")).isFalse();
    }

    @Test
    void exclusaoPendenteDeOutroAlunoEResolvidaAntesDoCadastro() {
        FaceServiceFalso.exclusaoResponde(503);
        recepcao.delete("/api/alunos/" + maria); // 202: os vetores da Maria ficam esperando
        FaceServiceFalso.exclusaoResponde(204);
        String joao = criarJoao();
        FaceServiceFalso.PEDIDOS.clear();

        var resposta = recepcao.post("/api/alunos/" + joao + "/biometria");

        assertThat(resposta.status()).isEqualTo(201);
        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("DELETE /rostos/" + maria,
            "POST /rostos/" + joao + "/cadastro?substituir=true");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM pendencia_biometria", Integer.class)).isZero();
    }

    @Test
    void faceServiceSemResponderNasPendenciasDa503SemCadastrarESomaATentativa() {
        FaceServiceFalso.exclusaoResponde(503);
        recepcao.delete("/api/alunos/" + maria);
        FaceServiceFalso.exclusaoResponde(204);
        FaceServiceFalso.atrasarExclusao(1000); // passa do prazo de 300 ms
        String joao = criarJoao();
        FaceServiceFalso.PEDIDOS.clear();

        var resposta = recepcao.post("/api/alunos/" + joao + "/biometria");

        assertThat(resposta.status()).isEqualTo(503);
        assertThat(resposta.corpo().get("code").asString()).isEqualTo("FACE_SERVICE_INDISPONIVEL");
        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("DELETE /rostos/" + maria);
        assertThat(jdbc.queryForObject("SELECT tentativas FROM pendencia_biometria", Integer.class)).isEqualTo(1);
    }

    @Test
    void outraFalhaNasPendenciasSomaATentativaEOCadastroSegue() {
        FaceServiceFalso.exclusaoResponde(503);
        recepcao.delete("/api/alunos/" + maria);
        String joao = criarJoao();
        FaceServiceFalso.PEDIDOS.clear();

        var resposta = recepcao.post("/api/alunos/" + joao + "/biometria");

        assertThat(resposta.status()).isEqualTo(201);
        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("DELETE /rostos/" + maria,
            "POST /rostos/" + joao + "/cadastro?substituir=true");
        var pendencia = jdbc.queryForMap("SELECT tentativas, ultimo_erro FROM pendencia_biometria");
        assertThat(pendencia.get("tentativas")).isEqualTo(1);
        assertThat(pendencia.get("ultimo_erro")).isNotNull();
    }

    @Test
    void pendenciaTravadaPeloJobEPuladaSemDelete() throws Exception {
        FaceServiceFalso.exclusaoResponde(503);
        recepcao.delete("/api/alunos/" + maria);
        FaceServiceFalso.exclusaoResponde(204);
        String joao = criarJoao();
        FaceServiceFalso.PEDIDOS.clear();

        try (Connection job = dataSource.getConnection()) {
            job.setAutoCommit(false);
            job.createStatement().execute("SELECT aluno_id FROM pendencia_biometria FOR UPDATE");

            var resposta = recepcao.post("/api/alunos/" + joao + "/biometria");

            job.rollback();
            assertThat(resposta.status()).isEqualTo(201);
        }
        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("POST /rostos/" + joao + "/cadastro?substituir=true");
    }

    String criarExcluidoComPendencia(Map<String, Object> dados) {
        String id = recepcao.post("/api/alunos", dados).corpo().get("id").asString();
        FaceServiceFalso.exclusaoResponde(503);
        assertThat(recepcao.delete("/api/alunos/" + id).status()).isEqualTo(202);
        FaceServiceFalso.exclusaoResponde(204);
        return id;
    }

    @Test
    void pendenciaQueSumiuEntreALeituraEATravaNaoGeraDelete() {
        String pedro = criarExcluidoComPendencia(Map.of("nome", "Pedro Alves", "cpf", "123.456.789-09",
            "consentimentoBiometria", true, "versaoTermo", "2026-12-v1"));
        FaceServiceFalso.exclusaoResponde(503);
        recepcao.delete("/api/alunos/" + maria);
        FaceServiceFalso.exclusaoResponde(204);
        String joao = criarJoao();
        // enquanto apaga a primeira (Pedro), o job resolve a segunda (Maria)
        FaceServiceFalso.duranteAExclusao(() ->
            jdbc.update("DELETE FROM pendencia_biometria WHERE aluno_id = ?::uuid", maria));
        FaceServiceFalso.PEDIDOS.clear();

        var resposta = recepcao.post("/api/alunos/" + joao + "/biometria");

        assertThat(resposta.status()).isEqualTo(201);
        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("DELETE /rostos/" + pedro,
            "POST /rostos/" + joao + "/cadastro?substituir=true");
    }

    @Test
    void revogacaoDeQuemJaDeuNovoAceiteFicaParaOCadastroDele() {
        FaceServiceFalso.exclusaoResponde(503);
        recepcao.delete("/api/alunos/" + maria + "/consentimento");
        FaceServiceFalso.exclusaoResponde(204);
        recepcao.post("/api/alunos/" + maria + "/consentimento", Map.of("versaoTermo", "2026-12-v1"));
        String joao = criarJoao();
        FaceServiceFalso.PEDIDOS.clear();

        assertThat(recepcao.post("/api/alunos/" + joao + "/biometria").status()).isEqualTo(201);

        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("POST /rostos/" + joao + "/cadastro?substituir=true");
        assertThat(jdbc.queryForObject("SELECT tipo FROM pendencia_biometria", String.class)).isEqualTo("REVOGACAO");
    }

    @Test
    void pendenciaDoProprioAlunoNaoEChamadaAntesDoCadastro() {
        FaceServiceFalso.exclusaoResponde(503);
        recepcao.delete("/api/alunos/" + maria + "/consentimento"); // REVOGACAO da própria Maria
        FaceServiceFalso.exclusaoResponde(204);
        recepcao.post("/api/alunos/" + maria + "/consentimento", Map.of("versaoTermo", "2026-12-v1"));
        FaceServiceFalso.PEDIDOS.clear();

        var resposta = recepcao.post("/api/alunos/" + maria + "/biometria");

        assertThat(resposta.status()).isEqualTo(201);
        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("POST /rostos/" + maria + "/cadastro?substituir=true");
    }
}
