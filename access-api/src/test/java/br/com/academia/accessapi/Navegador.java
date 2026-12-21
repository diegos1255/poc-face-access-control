package br.com.academia.accessapi;


import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Faz o que o painel faz: guarda os cookies que a API grava (ACAD_SESSAO e XSRF-TOKEN) e manda o valor do XSRF-TOKEN
 * no cabeçalho X-XSRF-TOKEN em todo POST, PATCH e DELETE.
 */
public class Navegador {

    private final MockMvc mvc;
    private final JsonMapper json;
    private final Map<String, String> cookies = new LinkedHashMap<>();
    private boolean mandarCsrf = true;

    Navegador(MockMvc mvc, JsonMapper json) {
        this.mvc = mvc;
        this.json = json;
    }

    public Navegador semCsrf() {
        mandarCsrf = false;
        return this;
    }

    public String cookie(String nome) {
        return cookies.get(nome);
    }

    public void usarCookie(String nome, String valor) {
        cookies.put(nome, valor);
    }

    public Resposta get(String url) {
        return enviar(MockMvcRequestBuilders.get(url), false);
    }

    public Resposta post(String url, Object corpo) {
        return enviar(MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(paraJson(corpo)), true);
    }

    public Resposta postTexto(String url, String texto) {
        return enviar(MockMvcRequestBuilders.post(url).contentType(MediaType.TEXT_PLAIN).content(texto), true);
    }

    public Resposta post(String url) {
        return enviar(MockMvcRequestBuilders.post(url), true);
    }

    public Resposta patch(String url, Object corpo) {
        return enviar(MockMvcRequestBuilders.patch(url).contentType(MediaType.APPLICATION_JSON).content(paraJson(corpo)), true);
    }

    public Resposta delete(String url) {
        return enviar(MockMvcRequestBuilders.delete(url), true);
    }

    private String paraJson(Object corpo) {
        return corpo instanceof String texto ? texto : json.writeValueAsString(corpo);
    }

    private Resposta enviar(MockHttpServletRequestBuilder pedido, boolean alteraEstado) {
        if (!cookies.isEmpty()) {
            pedido.cookie(cookies.entrySet().stream().map(c -> new Cookie(c.getKey(), c.getValue()))
                .toArray(Cookie[]::new));
        }
        if (alteraEstado && mandarCsrf && cookies.containsKey("XSRF-TOKEN")) {
            pedido.header("X-XSRF-TOKEN", cookies.get("XSRF-TOKEN"));
        }
        try {
            MockHttpServletResponse resposta = mvc.perform(pedido).andReturn().getResponse();
            for (Cookie cookie : resposta.getCookies()) {
                if (cookie.getMaxAge() == 0) {
                    cookies.remove(cookie.getName());
                } else {
                    cookies.put(cookie.getName(), cookie.getValue());
                }
            }
            return new Resposta(resposta, json);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public record Resposta(MockHttpServletResponse bruta, JsonMapper json) {

        public int status() {
            return bruta.getStatus();
        }

        public JsonNode corpo() {
            try {
                return json.readTree(bruta.getContentAsString());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        public String texto() {
            try {
                return bruta.getContentAsString();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
