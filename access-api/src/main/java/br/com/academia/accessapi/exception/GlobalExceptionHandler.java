package br.com.academia.accessapi.exception;

import java.time.OffsetDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import br.com.academia.accessapi.dto.CampoErro;
import br.com.academia.accessapi.dto.ErroResposta;

/** Erros no formato padrão; nenhuma mensagem ecoa o valor enviado (PJ-04). */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErroResposta> regra(ApiException e) {
        return ResponseEntity.status(e.getStatus()).body(new ErroResposta(OffsetDateTime.now().toString(),
            e.getStatus().value(), e.getCodigo(), e.getMessage(), List.of(), e.getOutroAlunoId()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErroResposta> validacao(MethodArgumentNotValidException e) {
        List<CampoErro> campos = e.getBindingResult().getFieldErrors().stream()
            .map(erro -> new CampoErro(erro.getField(), erro.getDefaultMessage()))
            .toList();
        return resposta(HttpStatus.BAD_REQUEST, "ENTRADA_INVALIDA", "entrada inválida", campos);
    }

    @ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class })
    ResponseEntity<ErroResposta> corpoInvalido(Exception e) {
        return resposta(HttpStatus.BAD_REQUEST, "ENTRADA_INVALIDA", "corpo ou parâmetro inválido", List.of());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ErroResposta> rotaInexistente(NoResourceFoundException e) {
        return resposta(HttpStatus.NOT_FOUND, "NAO_ENCONTRADO", "rota inexistente", List.of());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ErroResposta> metodo(HttpRequestMethodNotSupportedException e) {
        return resposta(HttpStatus.METHOD_NOT_ALLOWED, "METODO_NAO_PERMITIDO", "método não permitido", List.of());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErroResposta> inesperado(Exception e) {
        DadoIlegivelException ilegivel = causa(e, DadoIlegivelException.class);
        if (ilegivel != null) {
            log.error("dado cifrado ilegível aluno_id={}: confira ACADEMIA_CHAVE_DADOS", ilegivel.getAlunoId());
            return resposta(HttpStatus.INTERNAL_SERVER_ERROR, "DADO_ILEGIVEL", "dado cifrado ilegível", List.of());
        }
        if (e instanceof ErrorResponse erroDoMvc) {
            // 415, 406, cabeçalho faltando e afins: erro de quem chamou, com o status que o Spring já escolheu
            HttpStatus status = HttpStatus.valueOf(erroDoMvc.getStatusCode().value());
            return resposta(status, codigoDe(status), "pedido inválido", List.of());
        }
        log.error("erro inesperado: {}", e.getClass().getName()); // só o tipo: a mensagem pode ter dado pessoal
        return resposta(HttpStatus.INTERNAL_SERVER_ERROR, "ERRO_INTERNO", "erro interno; tente de novo", List.of());
    }

    private static String codigoDe(HttpStatus status) {
        return switch (status) {
            case NOT_FOUND -> "NAO_ENCONTRADO";
            case METHOD_NOT_ALLOWED -> "METODO_NAO_PERMITIDO";
            case UNSUPPORTED_MEDIA_TYPE -> "TIPO_NAO_SUPORTADO";
            case NOT_ACCEPTABLE -> "TIPO_NAO_ACEITO";
            default -> status.is4xxClientError() ? "ENTRADA_INVALIDA" : "ERRO_INTERNO";
        };
    }

    private static <T extends Throwable> T causa(Throwable e, Class<T> tipo) {
        for (Throwable atual = e; atual != null; atual = atual.getCause()) {
            if (tipo.isInstance(atual)) {
                return tipo.cast(atual);
            }
        }
        return null;
    }

    static ResponseEntity<ErroResposta> resposta(HttpStatus status, String codigo, String mensagem,
            List<CampoErro> campos) {
        return ResponseEntity.status(status)
            .body(new ErroResposta(OffsetDateTime.now().toString(), status.value(), codigo, mensagem, campos));
    }
}
