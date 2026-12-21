package br.com.academia.accessapi.dto;

public record ContatoResposta(String telefone, String email) {

    @Override
    public String toString() {
        return "ContatoResposta[***]";
    }
}
