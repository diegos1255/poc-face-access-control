package br.com.academia.accessapi.service;

/** CPF: só dígitos, dígitos verificadores e máscara ***.XXX.XXX-** (CMP-10). */
public final class Cpf {

    private Cpf() {
    }

    /** Tira ".", "-" e espaços; qualquer outro caractere fica e torna o CPF inválido. */
    public static String normalizar(String cpf) {
        return cpf == null ? null : cpf.replaceAll("[.\\-\\s]", "");
    }

    public static boolean valido(String digitos) {
        if (digitos == null || !digitos.matches("\\d{11}") || digitos.chars().distinct().count() == 1) {
            return false;
        }
        return digitoVerificador(digitos, 9) == digitos.charAt(9) - '0'
            && digitoVerificador(digitos, 10) == digitos.charAt(10) - '0';
    }

    private static int digitoVerificador(String digitos, int quantidade) {
        int soma = 0;
        for (int i = 0; i < quantidade; i++) {
            soma += (digitos.charAt(i) - '0') * (quantidade + 1 - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }

    public static String mascarar(String digitos) {
        if (digitos == null || digitos.length() != 11) {
            return null;
        }
        return "***." + digitos.substring(3, 6) + "." + digitos.substring(6, 9) + "-**";
    }
}
