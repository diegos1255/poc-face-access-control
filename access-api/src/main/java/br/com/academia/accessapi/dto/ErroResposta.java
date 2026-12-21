package br.com.academia.accessapi.dto;

import java.util.List;

public record ErroResposta(String timestamp, int status, String code, String message, List<CampoErro> fieldErrors) {
}
