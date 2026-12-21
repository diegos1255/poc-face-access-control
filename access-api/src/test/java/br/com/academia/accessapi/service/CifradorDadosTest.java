package br.com.academia.accessapi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;

import org.junit.jupiter.api.Test;

import br.com.academia.accessapi.exception.DadoIlegivelException;

class CifradorDadosTest {

    static final String CHAVE_A = Base64.getEncoder().encodeToString(new byte[32]);
    static final String CHAVE_B = Base64.getEncoder().encodeToString("b".repeat(32).getBytes());

    @Test
    void cifraEDecifraComNonceNovoACadaVez() {
        var cifrador = CifradorDados.deBase64(CHAVE_A, CHAVE_B);

        byte[] primeira = cifrador.cifrar("11987654321");
        byte[] segunda = cifrador.cifrar("11987654321");

        assertThat(primeira).isNotEqualTo(segunda);
        assertThat(primeira).hasSize(12 + "11987654321".length() + 16);
        assertThat(cifrador.decifrar(primeira)).isEqualTo("11987654321");
    }

    @Test
    void byteAlteradoOuChaveErradaNaoDecifram() {
        var cifrador = CifradorDados.deBase64(CHAVE_A, CHAVE_B);
        byte[] dado = cifrador.cifrar("maria@exemplo.com");
        dado[dado.length - 1] ^= 1;

        assertThatThrownBy(() -> cifrador.decifrar(dado)).isInstanceOf(DadoIlegivelException.class);
        byte[] outro = CifradorDados.deBase64(CHAVE_B, CHAVE_B).cifrar("x");
        assertThatThrownBy(() -> cifrador.decifrar(outro)).isInstanceOf(DadoIlegivelException.class);
        assertThatThrownBy(() -> cifrador.decifrar(new byte[5])).isInstanceOf(DadoIlegivelException.class);
    }

    @Test
    void chaveAusenteOuCurtaImpedeASubidaSemMostrarAChave() {
        String curta = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> CifradorDados.deBase64(curta, CHAVE_B)).isInstanceOf(IllegalStateException.class)
            .hasMessage("ACADEMIA_CHAVE_DADOS ausente ou com tamanho errado");
        assertThatThrownBy(() -> CifradorDados.deBase64(CHAVE_A, "")).isInstanceOf(IllegalStateException.class)
            .hasMessage("ACADEMIA_CHAVE_HMAC ausente ou com tamanho errado");
    }

    @Test
    void hashDoCpfEDeterministicoEDependeDaChave() {
        String hash = CifradorDados.deBase64(CHAVE_A, CHAVE_B).hashCpf("52998224725");

        assertThat(hash).matches("[0-9a-f]{64}").isEqualTo(CifradorDados.deBase64(CHAVE_B, CHAVE_B).hashCpf("52998224725"));
        assertThat(hash).isNotEqualTo(CifradorDados.deBase64(CHAVE_A, CHAVE_A).hashCpf("52998224725"));
        assertThat(hash).isNotEqualTo(CifradorDados.deBase64(CHAVE_A, CHAVE_B).hashCpf("11144477735"));
    }
}
