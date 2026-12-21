package br.com.academia.accessapi;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * face-service de mentira (servidor HTTP do JDK) para os testes de integração: responde o que o teste mandar e
 * guarda os pedidos recebidos (método, caminho e token).
 */
public final class FaceServiceFalso {

    private static final HttpServer SERVIDOR;
    private static volatile int statusCadastro;
    private static volatile String corpoCadastro;
    private static volatile int statusExclusao;
    private static volatile long atrasoMs;
    private static volatile long atrasoExclusaoMs;
    /** Roda no meio do pedido, antes da resposta: simula o que acontece enquanto o face-service trabalha. */
    private static volatile Runnable aoExcluir = () -> { };
    private static volatile Runnable aoCadastrar = () -> { };
    public static final List<String> PEDIDOS = new CopyOnWriteArrayList<>();
    public static final List<String> TOKENS = new CopyOnWriteArrayList<>();

    static {
        try {
            SERVIDOR = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        SERVIDOR.createContext("/", FaceServiceFalso::responder);
        SERVIDOR.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        SERVIDOR.start();
        reiniciar();
    }

    private FaceServiceFalso() {
    }

    public static String url() {
        return "http://127.0.0.1:" + SERVIDOR.getAddress().getPort();
    }

    public static void reiniciar() {
        statusCadastro = 201;
        corpoCadastro = "{\"alunoId\":\"x\",\"amostras\":5}";
        statusExclusao = 204;
        atrasoMs = 0;
        atrasoExclusaoMs = 0;
        aoExcluir = () -> { };
        aoCadastrar = () -> { };
        PEDIDOS.clear();
        TOKENS.clear();
    }

    public static void cadastroResponde(int status, String corpo) {
        statusCadastro = status;
        corpoCadastro = corpo;
    }

    public static void exclusaoResponde(int status) {
        statusExclusao = status;
    }

    public static void duranteAExclusao(Runnable acao) {
        aoExcluir = acao;
    }

    public static void duranteOCadastro(Runnable acao) {
        aoCadastrar = acao;
    }

    public static void atrasarExclusao(long ms) {
        atrasoExclusaoMs = ms;
    }

    public static void atrasarCadastro(long ms) {
        atrasoMs = ms;
    }

    private static void dormir(long ms) {
        if (ms <= 0) {
            return;
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void responder(HttpExchange troca) throws IOException {
        String metodo = troca.getRequestMethod();
        String caminho = troca.getRequestURI().toString();
        PEDIDOS.add(metodo + " " + caminho);
        TOKENS.add(String.valueOf(troca.getRequestHeaders().getFirst("X-Service-Token")));
        if ("DELETE".equals(metodo)) {
            aoExcluir.run();
            dormir(atrasoExclusaoMs);
            troca.sendResponseHeaders(statusExclusao, -1);
            troca.close();
            return;
        }
        aoCadastrar.run();
        dormir(atrasoMs);
        byte[] corpo = corpoCadastro.getBytes(StandardCharsets.UTF_8);
        troca.getResponseHeaders().add("Content-Type", "application/json");
        try {
            troca.sendResponseHeaders(statusCadastro, corpo.length);
            troca.getResponseBody().write(corpo);
        } catch (IOException e) {
            // o cliente desistiu (prazo): nada a fazer
        }
        troca.close();
    }
}
