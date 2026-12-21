package br.com.academia.accessapi.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CpfTest {

    @Test
    void normalizaPontosTracoEEspacos() {
        assertThat(Cpf.normalizar(" 529.982.247-25 ")).isEqualTo("52998224725");
    }

    @ParameterizedTest
    @ValueSource(strings = { "52998224725", "11144477735" })
    void digitosVerificadoresCertosSaoValidos(String cpf) {
        assertThat(Cpf.valido(cpf)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "52998224724", "11111111111", "00000000000", "5299822472", "529982247250", "5299822472a", "" })
    void digitoErradoRepetidoOuTamanhoErradoSaoInvalidos(String cpf) {
        assertThat(Cpf.valido(cpf)).isFalse();
    }

    @Test
    void mascaraEscondeOsTresPrimeirosEOsDoisUltimos() {
        assertThat(Cpf.mascarar("52998224725")).isEqualTo("***.982.247-**");
    }
}
