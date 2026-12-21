package br.com.academia.accessapi.integration.face;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClient;

import br.com.academia.accessapi.config.AcademiaProperties;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Cliente do face-service (CMP-13): cadastro com prazo de 30 s e exclusão com prazo de 2 s. */
@Component
public class FaceServiceClient {

    private static final String CABECALHO_TOKEN = "X-Service-Token";
    private static final Duration CONEXAO = Duration.ofSeconds(2);
    private static final Set<Integer> REPASSADOS = Set.of(409, 422, 503);

    private final RestClient cadastro;
    private final RestClient exclusao;
    private final JsonMapper json;

    public FaceServiceClient(AcademiaProperties propriedades, JsonMapper json) {
        var face = propriedades.faceService();
        this.json = json;
        String token = propriedades.serviceToken();
        if (token == null || token.isBlank() || token.equals("troque")) {
            throw new IllegalStateException("SERVICE_TOKEN ausente no .env");
        }
        this.cadastro = cliente(face.url(), propriedades.serviceToken(), face.timeoutCadastro());
        this.exclusao = cliente(face.url(), propriedades.serviceToken(), face.timeoutExclusao());
    }

    private static RestClient cliente(String url, String token, Duration prazo) {
        var fabrica = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(CONEXAO).build());
        fabrica.setReadTimeout(prazo);
        return RestClient.builder().baseUrl(url).requestFactory(fabrica).defaultHeader(CABECALHO_TOKEN, token).build();
    }

    public int cadastrar(UUID alunoId, boolean substituir) {
        Map<?, ?> corpo = executar(() -> cadastro.post()
            .uri("/rostos/{id}/cadastro?substituir={substituir}", alunoId, substituir)
            .retrieve()
            .onStatus(HttpStatusCode::isError, (pedido, resposta) -> traduzir(resposta))
            .body(Map.class));
        if (corpo == null || !(corpo.get("amostras") instanceof Number amostras)) {
            throw new FaceServiceIndisponivelException("resposta do cadastro fora do formato", null);
        }
        return amostras.intValue();
    }

    public void apagar(UUID alunoId) {
        executar(() -> exclusao.delete()
            .uri("/rostos/{id}", alunoId)
            .retrieve()
            .onStatus(HttpStatusCode::isError, (pedido, resposta) -> traduzir(resposta))
            .toBodilessEntity());
    }

    private static <T> T executar(Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (ResourceAccessException e) {
            // conexão que não completou: o pedido nem chegou ao face-service, não há o que compensar
            if (e.getCause() instanceof HttpTimeoutException && !(e.getCause() instanceof HttpConnectTimeoutException)) {
                throw new FaceServiceTimeoutException(e);
            }
            throw new FaceServiceIndisponivelException("face-service fora do ar", e);
        } catch (RestClientException e) {
            // resposta que não é o JSON esperado
            throw new FaceServiceIndisponivelException("resposta do face-service fora do formato", e);
        }
    }

    private void traduzir(ClientHttpResponse resposta) throws IOException {
        int status = resposta.getStatusCode().value();
        String codigo = "FACE_SERVICE_INDISPONIVEL";
        String mensagem = "erro no serviço de reconhecimento";
        UUID outroAlunoId = null;
        try {
            var corpo = json.readTree(resposta.getBody());
            codigo = corpo.path("code").asString(codigo);
            mensagem = corpo.path("message").asString(mensagem);
            outroAlunoId = uuidOuNulo(corpo.path("outroAlunoId").asString(null));
        } catch (JacksonException e) {
            // corpo fora do formato: ficam o código e a mensagem genéricos
        }
        if (!REPASSADOS.contains(status)) {
            // 400, 401 e 500 do face-service são erro de configuração ou interno: para o painel, serviço indisponível
            throw new FaceServiceIndisponivelException("face-service respondeu " + status + " " + codigo, null);
        }
        throw new FaceServiceErroException(status, codigo, mensagem, outroAlunoId);
    }

    private static UUID uuidOuNulo(String valor) {
        try {
            return valor == null ? null : UUID.fromString(valor);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Conexão recusada ou sem resposta no prazo: o face-service está fora (REQ-16, pendências antes do cadastro). */
    public static boolean foraDoAr(RuntimeException e) {
        return e instanceof FaceServiceTimeoutException
            || (e instanceof FaceServiceIndisponivelException && e.getCause() instanceof ResourceAccessException);
    }
}
