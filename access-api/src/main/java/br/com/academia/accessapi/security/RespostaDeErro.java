package br.com.academia.accessapi.security;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import br.com.academia.accessapi.dto.ErroResposta;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/** Erros dos filtros de segurança no mesmo formato do @RestControllerAdvice (JS-14). */
@Component
public class RespostaDeErro {

    private final JsonMapper json;

    public RespostaDeErro(JsonMapper json) {
        this.json = json;
    }

    public void escrever(HttpServletResponse resposta, int status, String codigo, String mensagem) throws IOException {
        resposta.setStatus(status);
        resposta.setContentType(MediaType.APPLICATION_JSON_VALUE);
        resposta.setCharacterEncoding("UTF-8");
        ErroResposta corpo = new ErroResposta(OffsetDateTime.now().toString(), status, codigo, mensagem, List.of());
        resposta.getWriter().write(json.writeValueAsString(corpo));
    }
}
