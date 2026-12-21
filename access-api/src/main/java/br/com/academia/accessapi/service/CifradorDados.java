package br.com.academia.accessapi.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import br.com.academia.accessapi.exception.DadoIlegivelException;

/**
 * AES-256-GCM para CPF, telefone e e-mail no formato nonce(12) || cifra || tag(16), com nonce novo a cada gravação,
 * e HMAC-SHA256 do CPF (só dígitos) para a busca (CMP-11).
 */
public class CifradorDados {

    private static final int TAMANHO_CHAVE = 32;
    private static final int TAMANHO_NONCE = 12;
    private static final int BITS_TAG = 128;

    private final SecretKeySpec chaveDados;
    private final SecretKeySpec chaveHmac;
    private final SecureRandom aleatorio = new SecureRandom();

    CifradorDados(byte[] chaveDados, byte[] chaveHmac) {
        this.chaveDados = new SecretKeySpec(chaveDados, "AES");
        this.chaveHmac = new SecretKeySpec(chaveHmac, "HmacSHA256");
    }

    public static CifradorDados deBase64(String chaveDados, String chaveHmac) {
        return new CifradorDados(decodificar(chaveDados, "ACADEMIA_CHAVE_DADOS"),
            decodificar(chaveHmac, "ACADEMIA_CHAVE_HMAC"));
    }

    private static byte[] decodificar(String base64, String nome) {
        byte[] bytes;
        try {
            bytes = base64 == null ? new byte[0] : Base64.getDecoder().decode(base64.strip());
        } catch (IllegalArgumentException e) {
            bytes = new byte[0];
        }
        if (bytes.length != TAMANHO_CHAVE) {
            throw new IllegalStateException(nome + " ausente ou com tamanho errado");
        }
        return bytes;
    }

    public byte[] cifrar(String texto) {
        if (texto == null) {
            return null;
        }
        try {
            byte[] nonce = new byte[TAMANHO_NONCE];
            aleatorio.nextBytes(nonce);
            Cipher cifra = Cipher.getInstance("AES/GCM/NoPadding");
            cifra.init(Cipher.ENCRYPT_MODE, chaveDados, new GCMParameterSpec(BITS_TAG, nonce));
            byte[] cifrado = cifra.doFinal(texto.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.allocate(nonce.length + cifrado.length).put(nonce).put(cifrado).array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("falha ao cifrar", e);
        }
    }

    public String decifrar(byte[] dado) {
        if (dado == null) {
            return null;
        }
        try {
            Cipher cifra = Cipher.getInstance("AES/GCM/NoPadding");
            cifra.init(Cipher.DECRYPT_MODE, chaveDados, new GCMParameterSpec(BITS_TAG, dado, 0, TAMANHO_NONCE));
            return new String(cifra.doFinal(dado, TAMANHO_NONCE, dado.length - TAMANHO_NONCE), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new DadoIlegivelException();
        }
    }

    public String hashCpf(String cpfSoDigitos) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(chaveHmac);
            return HexFormat.of().formatHex(mac.doFinal(cpfSoDigitos.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("falha no HMAC", e);
        }
    }
}
