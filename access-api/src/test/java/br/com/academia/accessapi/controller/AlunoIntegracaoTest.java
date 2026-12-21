package br.com.academia.accessapi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
import br.com.academia.accessapi.Navegador.Resposta;
import br.com.academia.accessapi.service.CifradorDados;

/** REQ-09 e REQ-14 (parte F7): aluno com dados cifrados, consentimento, busca, situação e cadastro do rosto. */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = "logging.level.org.springframework.web=DEBUG")
class AlunoIntegracaoTest extends IntegracaoBase {

    static final Map<String, Object> MARIA = Map.of("nome", " Maria Souza ", "cpf", "529.982.247-25",
        "telefone", "(11) 98765-4321", "email", "maria@exemplo.com", "consentimentoBiometria", true,
        "versaoTermo", "2026-12-v1");
    static final List<String> PROIBIDOS = List.of("Maria Souza", "52998224725", "529.982.247-25", "11987654321",
        "maria@exemplo.com", "Senha12345", SERVICE_TOKEN);

    @Autowired
    CifradorDados cifrador;

    Navegador recepcao;
    String usuarioId;

    @BeforeEach
    void entrar() {
        var admin = navegador();
        admin.get("/api/auth/estado");
        admin.post("/api/auth/primeiro-acesso", Map.of("nome", "Diego", "email", "diego@academia.local",
            "senha", "Senha12345"));
        admin.post("/api/auth/login", Map.of("email", "diego@academia.local", "senha", "Senha12345"));
        admin.post("/api/usuarios", Map.of("nome", "Ana Recepção", "email", "ana@academia.local",
            "senha", "Recepcao123", "perfilId", Perfis.id(admin, "RECEPCAO")));
        recepcao = navegador();
        recepcao.get("/api/auth/estado");
        usuarioId = recepcao.post("/api/auth/login", Map.of("email", "ana@academia.local", "senha", "Recepcao123"))
            .corpo().get("id").asString();
    }

    Map<String, Object> maria(String campo, Object valor) {
        var pedido = new HashMap<>(MARIA);
        if (valor == null) {
            pedido.remove(campo);
        } else {
            pedido.put(campo, valor);
        }
        return pedido;
    }

    String criarMaria() {
        Resposta criada = recepcao.post("/api/alunos", MARIA);
        assertThat(criada.status()).isEqualTo(201);
        return criada.corpo().get("id").asString();
    }

    @Test
    void cadastraAMariaComCpfMascaradoTelefoneDecifravelEConsentimentoDoUsuarioLogado() {
        Resposta criada = recepcao.post("/api/alunos", MARIA);

        assertThat(criada.status()).isEqualTo(201);
        var corpo = criada.corpo();
        assertThat(corpo.get("nome").asString()).isEqualTo("Maria Souza");
        assertThat(corpo.get("cpfMascarado").asString()).isEqualTo("***.982.247-**");
        assertThat(corpo.get("situacao").asString()).isEqualTo("ATIVO");
        assertThat(corpo.get("biometria").asString()).isEqualTo("PENDENTE");
        UUID id = UUID.fromString(corpo.get("id").asString());
        byte[] telefone = jdbc.queryForObject("SELECT telefone_cifrado FROM aluno WHERE id = ?", byte[].class, id);
        assertThat(cifrador.decifrar(telefone)).isEqualTo("11987654321");
        var consentimento = jdbc.queryForMap("SELECT versao_termo, registrado_por FROM consentimento WHERE aluno_id = ?", id);
        assertThat(consentimento.get("versao_termo")).isEqualTo("2026-12-v1");
        assertThat(consentimento.get("registrado_por").toString()).isEqualTo(usuarioId);
        assertThat(jdbc.queryForObject("SELECT criado_por FROM aluno WHERE id = ?", UUID.class, id).toString())
            .isEqualTo(usuarioId);
    }

    @Test
    void nenhumDadoSensivelFicaLegivelNoBanco() {
        UUID id = UUID.fromString(criarMaria());

        var linha = jdbc.queryForMap("SELECT cpf_cifrado, telefone_cifrado, email_cifrado, cpf_hash FROM aluno WHERE id = ?", id);

        for (String coluna : List.of("cpf_cifrado", "telefone_cifrado", "email_cifrado")) {
            byte[] bytes = (byte[]) linha.get(coluna);
            String comoTexto = new String(bytes, StandardCharsets.UTF_8);
            String comoHex = HexFormat.of().formatHex(bytes);
            for (String claro : List.of("52998224725", "11987654321", "maria@exemplo.com")) {
                assertThat(comoTexto).doesNotContain(claro);
                assertThat(comoHex).doesNotContain(HexFormat.of().formatHex(claro.getBytes(StandardCharsets.UTF_8)));
            }
        }
        assertThat((String) linha.get("cpf_hash")).matches("[0-9a-f]{64}");
    }

    @Test
    void campoQueNaoDecifraResponde500DadoIlegivelELogaSoOIdDoAluno(CapturedOutput saida) {
        String id = criarMaria();
        jdbc.update("UPDATE aluno SET telefone_cifrado = ? WHERE id = ?", new byte[40], UUID.fromString(id));

        Resposta detalhe = recepcao.get("/api/alunos/" + id);
        Resposta lista = recepcao.get("/api/alunos");

        assertThat(detalhe.status()).isEqualTo(500);
        assertThat(detalhe.corpo().get("code").asString()).isEqualTo("DADO_ILEGIVEL");
        assertThat(lista.status()).isEqualTo(500);
        assertThat(saida.getAll()).contains("dado cifrado ilegível aluno_id=" + id);
    }

    @Test
    void listaTrazADataDeCadastro() {
        criarMaria();

        var item = recepcao.get("/api/alunos").corpo().get("itens").get(0);

        assertThat(java.time.OffsetDateTime.parse(item.get("criadoEm").asString()))
            .isCloseTo(java.time.OffsetDateTime.now(), org.assertj.core.api.Assertions.within(1, java.time.temporal.ChronoUnit.MINUTES));
    }

    @Test
    void consentimentoFalsoOuTermoInvalidoSaoRecusadosSemGravar() {
        Resposta semConsentimento = recepcao.post("/api/alunos", maria("consentimentoBiometria", false));
        assertThat(semConsentimento.status()).isEqualTo(400);
        assertThat(semConsentimento.corpo().get("fieldErrors").get(0).get("field").asString())
            .isEqualTo("consentimentoBiometria");

        for (Object versao : new Object[] { null, "v1" }) {
            Resposta resposta = recepcao.post("/api/alunos", maria("versaoTermo", versao));
            assertThat(resposta.status()).isEqualTo(400);
            assertThat(resposta.corpo().get("fieldErrors").get(0).get("field").asString()).isEqualTo("versaoTermo");
        }

        Resposta desatualizado = recepcao.post("/api/alunos", maria("versaoTermo", "2030-01-v9"));
        assertThat(desatualizado.status()).isEqualTo(422);
        assertThat(desatualizado.corpo().get("code").asString()).isEqualTo("TERMO_DESATUALIZADO");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM aluno", Integer.class)).isZero();
    }

    @Test
    void termoVigenteVemDoArquivoDoBackend() {
        Resposta termo = recepcao.get("/api/termo");

        assertThat(termo.status()).isEqualTo(200);
        assertThat(termo.corpo().get("versao").asString()).isEqualTo("2026-12-v1");
        assertThat(termo.corpo().get("texto").asString()).contains("biometria facial");
    }

    @Test
    void detalheNaoTrazContatoEOContatoVemSoNoOlhinho() {
        String id = criarMaria();

        Resposta detalhe = recepcao.get("/api/alunos/" + id);
        Resposta contato = recepcao.get("/api/alunos/" + id + "/contato");

        assertThat(detalhe.texto()).doesNotContain("11987654321").doesNotContain("maria@exemplo.com");
        assertThat(detalhe.corpo().get("consentimento").get("vigente").asBoolean()).isTrue();
        assertThat(contato.corpo().get("telefone").asString()).isEqualTo("11987654321");
        assertThat(contato.corpo().get("email").asString()).isEqualTo("maria@exemplo.com");
    }

    @Test
    void nomeEmBrancoCpfRepetidoNosDigitosETelefoneCurtoSaoRecusados() {
        assertThat(recepcao.post("/api/alunos", maria("nome", "   ")).status()).isEqualTo(400);
        Resposta cpfInvalido = recepcao.post("/api/alunos", maria("cpf", "111.111.111-11"));
        assertThat(cpfInvalido.status()).isEqualTo(400);
        assertThat(cpfInvalido.corpo().get("fieldErrors").get(0).get("message").asString()).isEqualTo("CPF inválido");
        assertThat(cpfInvalido.texto()).doesNotContain("111.111.111-11").doesNotContain("11111111111");
        assertThat(recepcao.post("/api/alunos", maria("telefone", "1234")).status()).isEqualTo(400);
    }

    @Test
    void cpfJaCadastradoResponde409() {
        criarMaria();

        Resposta repetido = recepcao.post("/api/alunos", maria("cpf", "52998224725"));

        assertThat(repetido.status()).isEqualTo(409);
        assertThat(repetido.corpo().get("code").asString()).isEqualTo("CPF_JA_CADASTRADO");
    }

    @Test
    void buscaPorCpfNoCorpo() {
        String id = criarMaria();

        Resposta achou = recepcao.post("/api/alunos/busca", Map.of("cpf", "52998224725"));
        Resposta naoAchou = recepcao.post("/api/alunos/busca", Map.of("cpf", "11144477735"));

        assertThat(achou.status()).isEqualTo(200);
        assertThat(achou.corpo().get("id").asString()).isEqualTo(id);
        assertThat(naoAchou.status()).isEqualTo(404);
    }

    @Test
    void listaPaginaDe20PorNomeSemOsExcluidos() {
        List<String> cpfs = cpfsValidos(25);
        for (int i = 0; i < 25; i++) {
            String nome = i < 3 ? "Mariana Aluna " + i : "Aluno Numero " + i;
            var pedido = maria("cpf", cpfs.get(i));
            pedido.put("nome", nome);
            assertThat(recepcao.post("/api/alunos", pedido).status()).isEqualTo(201);
        }
        jdbc.update("UPDATE aluno SET situacao = 'EXCLUIDO' WHERE nome = 'Mariana Aluna 0'");

        Resposta filtrada = recepcao.get("/api/alunos?nome=MAR");
        Resposta primeira = recepcao.get("/api/alunos?pagina=0");

        assertThat(filtrada.corpo().get("itens")).hasSize(2);
        assertThat(filtrada.texto()).doesNotContain("Mariana Aluna 0");
        assertThat(primeira.corpo().get("itens")).hasSize(20);
        assertThat(primeira.corpo().get("totalItens").asInt()).isEqualTo(24);
    }

    @Test
    void situacaoExcluidoERecusadaEAlunoExcluidoNaoMudaDeSituacao() {
        String id = criarMaria();

        assertThat(recepcao.patch("/api/alunos/" + id + "/situacao", Map.of("situacao", "EXCLUIDO")).status())
            .isEqualTo(400);
        Resposta inadimplente = recepcao.patch("/api/alunos/" + id + "/situacao", Map.of("situacao", "INADIMPLENTE"));
        assertThat(inadimplente.corpo().get("situacao").asString()).isEqualTo("INADIMPLENTE");

        jdbc.update("UPDATE aluno SET situacao = 'EXCLUIDO' WHERE id = ?", UUID.fromString(id));
        Resposta excluido = recepcao.patch("/api/alunos/" + id + "/situacao", Map.of("situacao", "ATIVO"));
        assertThat(excluido.status()).isEqualTo(422);
        assertThat(excluido.corpo().get("code").asString()).isEqualTo("ALUNO_EXCLUIDO");
    }

    @Test
    void cadastroDoRostoPendenteChamaOFaceServiceComSubstituirEFicaCadastrada() {
        String id = criarMaria();

        Resposta rosto = recepcao.post("/api/alunos/" + id + "/biometria");

        assertThat(rosto.status()).isEqualTo(201);
        assertThat(rosto.corpo().get("amostras").asInt()).isEqualTo(5);
        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("POST /rostos/" + id + "/cadastro?substituir=true");
        assertThat(FaceServiceFalso.TOKENS).containsExactly(SERVICE_TOKEN);
        assertThat(recepcao.get("/api/alunos/" + id).corpo().get("biometria").asString()).isEqualTo("CADASTRADA");
    }

    @Test
    void comACompensacaoPendenteONovoCadastroRemoveAPendencia() {
        String id = criarMaria();
        jdbc.update("INSERT INTO pendencia_biometria (aluno_id, tipo, criada_em, proxima_tentativa) "
            + "VALUES (?, 'COMPENSACAO', now(), now())", UUID.fromString(id));

        assertThat(recepcao.post("/api/alunos/" + id + "/biometria").status()).isEqualTo(201);

        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("POST /rostos/" + id + "/cadastro?substituir=true");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM pendencia_biometria", Integer.class)).isZero();
    }

    @Test
    void cadastradaRepassaOSubstituirRecebido() {
        String id = criarMaria();
        recepcao.post("/api/alunos/" + id + "/biometria");
        FaceServiceFalso.PEDIDOS.clear();

        recepcao.post("/api/alunos/" + id + "/biometria");

        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("POST /rostos/" + id + "/cadastro?substituir=false");
    }

    @Test
    void erroDoFaceServiceERepassadoComOMesmoCodigo() {
        String id = criarMaria();
        FaceServiceFalso.cadastroResponde(409, "{\"code\":\"CADASTRO_EM_ANDAMENTO\",\"message\":\"outro cadastro\"}");

        Resposta resposta = recepcao.post("/api/alunos/" + id + "/biometria");

        assertThat(resposta.status()).isEqualTo(409);
        assertThat(resposta.corpo().get("code").asString()).isEqualTo("CADASTRO_EM_ANDAMENTO");
        assertThat(recepcao.get("/api/alunos/" + id).corpo().get("biometria").asString()).isEqualTo("PENDENTE");
    }

    @Test
    void alunoExcluidoNaoCadastraORosto() {
        String id = criarMaria();
        jdbc.update("UPDATE aluno SET situacao = 'EXCLUIDO' WHERE id = ?", UUID.fromString(id));

        Resposta resposta = recepcao.post("/api/alunos/" + id + "/biometria");

        assertThat(resposta.status()).isEqualTo(422);
        assertThat(resposta.corpo().get("code").asString()).isEqualTo("ALUNO_EXCLUIDO");
        assertThat(FaceServiceFalso.PEDIDOS).isEmpty();
    }

    @Test
    void academiaAppNaoLeOEsquemaDaBiometria() throws Exception {
        try (var biometria = DriverManager.getConnection(urlAcademia(), "biometria_app", SENHA_BIOMETRIA)) {
            biometria.createStatement().execute("CREATE TABLE IF NOT EXISTS biometria.teste_permissao (id int)");
        }
        try (var academia = DriverManager.getConnection(urlAcademia(), "academia_app", SENHA_ACADEMIA)) {
            assertThatThrownBy(() -> academia.createStatement().executeQuery("SELECT * FROM biometria.teste_permissao"))
                .hasMessageContaining("permission denied");
        }
    }

    @Test
    void logNaoTemDadoSensivelNemComOWebEmDebug(CapturedOutput saida) {
        criarMaria();
        recepcao.post("/api/alunos", maria("cpf", "111.111.111-11"));
        recepcao.post("/api/alunos/busca", Map.of("cpf", "52998224725"));

        String log = saida.getAll();
        assertThat(org.slf4j.LoggerFactory.getLogger("org.springframework.web").isDebugEnabled()).isTrue();
        for (String proibido : PROIBIDOS) {
            assertThat(log).as(proibido).doesNotContain(proibido);
        }
        assertThat(log).doesNotContain("11111111111");
    }

    static List<String> cpfsValidos(int quantidade) {
        List<String> cpfs = new java.util.ArrayList<>();
        for (int base = 100000001; cpfs.size() < quantidade; base++) {
            String nove = String.valueOf(base);
            int d1 = digito(nove, 10);
            int d2 = digito(nove + d1, 11);
            String cpf = nove + d1 + d2;
            if (!cpf.equals("52998224725")) {
                cpfs.add(cpf);
            }
        }
        return cpfs;
    }

    private static int digito(String parte, int peso) {
        int soma = 0;
        for (int i = 0; i < parte.length(); i++) {
            soma += (parte.charAt(i) - '0') * (peso - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }
}
