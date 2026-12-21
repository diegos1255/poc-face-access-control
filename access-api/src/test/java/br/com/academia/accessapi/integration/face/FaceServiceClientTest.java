package br.com.academia.accessapi.integration.face;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

import br.com.academia.accessapi.config.AcademiaProperties;
import tools.jackson.databind.json.JsonMapper;

/** Contra um servidor HTTP do JDK no lugar do face-service (prazo curto para o teste de timeout). */
class FaceServiceClientTest {

    static final UUID ALUNO = UUID.fromString("0f8d7c1e-5b2a-4f3d-9c4e-1a2b3c4d5e6f");
    HttpServer servidor;
    final AtomicReference<String> token = new AtomicReference<>();
    final AtomicReference<String> caminho = new AtomicReference<>();

    @AfterEach
    void parar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    FaceServiceClient clienteRespondendo(int status, String corpo, long atrasoMs) throws IOException {
        return clienteRespondendo(status, corpo, atrasoMs, "application/json");
    }

    FaceServiceClient clienteRespondendo(int status, String corpo, long atrasoMs, String tipo) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", troca -> {
            token.set(troca.getRequestHeaders().getFirst("X-Service-Token"));
            caminho.set(troca.getRequestMethod() + " " + troca.getRequestURI());
            try {
                Thread.sleep(atrasoMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);
            troca.getResponseHeaders().add("Content-Type", tipo);
            try {
                troca.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
                if (bytes.length > 0) {
                    troca.getResponseBody().write(bytes);
                }
            } catch (IOException e) {
                // cliente desistiu
            }
            troca.close();
        });
        servidor.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        servidor.start();
        return cliente("http://127.0.0.1:" + servidor.getAddress().getPort());
    }

    static FaceServiceClient cliente(String url) {
        var face = new AcademiaProperties.FaceService(url, Duration.ofMillis(500), Duration.ofMillis(300));
        return new FaceServiceClient(new AcademiaProperties(null, null, null, null, "token-x", face),
            JsonMapper.builder().build());
    }

    @Test
    void cadastroDevolveAsAmostrasEMandaOToken() throws IOException {
        var cliente = clienteRespondendo(201, "{\"alunoId\":\"x\",\"amostras\":5}", 0);

        assertThat(cliente.cadastrar(ALUNO, true)).isEqualTo(5);
        assertThat(token.get()).isEqualTo("token-x");
        assertThat(caminho.get()).isEqualTo("POST /rostos/" + ALUNO + "/cadastro?substituir=true");
    }

    @Test
    void erro422ERepassadoComOCodigoDoFaceService() throws IOException {
        var cliente = clienteRespondendo(422, "{\"code\":\"QUALIDADE_INSUFICIENTE\",\"message\":\"rosto pequeno\"}", 0);

        assertThatThrownBy(() -> cliente.cadastrar(ALUNO, false)).isInstanceOfSatisfying(FaceServiceErroException.class,
            e -> {
                assertThat(e.getStatus()).isEqualTo(422);
                assertThat(e.getCodigo()).isEqualTo("QUALIDADE_INSUFICIENTE");
                assertThat(e.getMessage()).isEqualTo("rosto pequeno");
            });
    }

    @Test
    void erro500OuTokenRecusadoViramIndisponivel() throws IOException {
        var cliente = clienteRespondendo(500, "{\"code\":\"ERRO_INTERNO\",\"message\":\"x\"}", 0);

        assertThatThrownBy(() -> cliente.cadastrar(ALUNO, false)).isExactlyInstanceOf(FaceServiceIndisponivelException.class);
    }

    @Test
    void respostaForaDoFormatoViraIndisponivel() throws IOException {
        assertThatThrownBy(() -> clienteRespondendo(201, "<html>", 0, "text/html").cadastrar(ALUNO, false))
            .isExactlyInstanceOf(FaceServiceIndisponivelException.class);
        parar();
        assertThatThrownBy(() -> clienteRespondendo(201, "{\"amostras\":\"cinco\"}", 0).cadastrar(ALUNO, false))
            .isExactlyInstanceOf(FaceServiceIndisponivelException.class);
    }

    @Test
    void respostaLentaViraTimeout() throws IOException {
        var cliente = clienteRespondendo(201, "{\"amostras\":5}", 1500);

        assertThatThrownBy(() -> cliente.cadastrar(ALUNO, false)).isInstanceOf(FaceServiceTimeoutException.class);
    }

    @Test
    void servicoForaDoArViraIndisponivelSemSerTimeout() throws IOException {
        int porta;
        try (var socket = new ServerSocket(0)) {
            porta = socket.getLocalPort();
        }

        assertThatThrownBy(() -> cliente("http://127.0.0.1:" + porta).cadastrar(ALUNO, false))
            .isExactlyInstanceOf(FaceServiceIndisponivelException.class);
    }

    @Test
    void conexaoQueNaoCompletaEIndisponivelENaoTimeoutDeResposta() {
        // endereço que não responde: estoura o prazo de conexão (2 s) ou falha na hora, conforme a rede; o prazo da
        // resposta (5 s) fica maior que o da conexão, como no .env (30 s)
        var face = new AcademiaProperties.FaceService("http://10.255.255.1:8100", Duration.ofSeconds(5), Duration.ofSeconds(5));
        var cliente = new FaceServiceClient(new AcademiaProperties(null, null, null, null, "token-x", face),
            JsonMapper.builder().build());
        assertThatThrownBy(() -> cliente.cadastrar(ALUNO, false))
            .isExactlyInstanceOf(FaceServiceIndisponivelException.class);
    }

    @Test
    void tokenDeServicoVazioOuDoModeloImpedeASubida() {
        var face = new AcademiaProperties.FaceService("http://127.0.0.1:1", Duration.ofSeconds(1), Duration.ofSeconds(1));
        for (String token : new String[] { null, " ", "troque" }) {
            assertThatThrownBy(() -> new FaceServiceClient(new AcademiaProperties(null, null, null, null, token, face),
                JsonMapper.builder().build())).isInstanceOf(IllegalStateException.class)
                .hasMessage("SERVICE_TOKEN ausente no .env");
        }
    }

    @Test
    void exclusaoUsaOPrazoCurto() throws IOException {
        var cliente = clienteRespondendo(204, "", 800);

        assertThatThrownBy(() -> cliente.apagar(ALUNO)).isInstanceOf(FaceServiceTimeoutException.class);
        assertThat(caminho.get()).isEqualTo("DELETE /rostos/" + ALUNO);
    }
}
