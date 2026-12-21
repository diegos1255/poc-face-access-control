package br.com.academia.accessapi.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.com.academia.accessapi.exception.ApiException;
import br.com.academia.accessapi.model.TentativaLogin;
import br.com.academia.accessapi.repository.TentativaLoginRepository;

/** Relógio fixo; o repositório responde a partir de uma lista em memória com a mesma regra das consultas. */
class LimiteTentativasServiceTest {

    static final OffsetDateTime T0 = OffsetDateTime.of(2026, 12, 20, 10, 0, 0, 0, ZoneOffset.ofHours(-3));
    final List<TentativaLogin> historico = new ArrayList<>();
    final TentativaLoginRepository repositorio = mock(TentativaLoginRepository.class);

    LimiteTentativasServiceTest() {
        when(repositorio.findTop5ByEmailAndSucessoFalseAndOcorridaEmAfterOrderByOcorridaEmDesc(anyString(), any()))
            .thenAnswer(c -> historico.stream()
                .filter(t -> !t.isSucesso() && t.getOcorridaEm().isAfter(c.getArgument(1)))
                .sorted(Comparator.comparing(TentativaLogin::getOcorridaEm).reversed()).limit(5).toList());
        when(repositorio.findTopByEmailAndSucessoTrueOrderByOcorridaEmDesc(anyString()))
            .thenAnswer(c -> historico.stream().filter(TentativaLogin::isSucesso)
                .max(Comparator.comparing(TentativaLogin::getOcorridaEm)));
    }

    LimiteTentativasService em(OffsetDateTime agora) {
        return new LimiteTentativasService(repositorio, Clock.fixed(agora.toInstant(), ZoneOffset.ofHours(-3)));
    }

    void erros(int... minutos) {
        for (int m : minutos) {
            historico.add(new TentativaLogin("diego@academia.local", T0.plusMinutes(m), false));
        }
    }

    @Test
    void quatroErrosNaoBloqueiam() {
        erros(0, 1, 2, 3);

        assertThatCode(() -> em(T0.plusMinutes(4)).conferir("diego@academia.local")).doesNotThrowAnyException();
    }

    @Test
    void cincoErrosEm15MinutosBloqueiamAte15MinutosDepoisDoQuinto() {
        erros(0, 1, 2, 3, 10);

        assertThatThrownBy(() -> em(T0.plusMinutes(24)).conferir("diego@academia.local"))
            .isInstanceOf(ApiException.class).hasMessageContaining("muitas tentativas");
        assertThatCode(() -> em(T0.plusMinutes(25)).conferir("diego@academia.local")).doesNotThrowAnyException();
    }

    @Test
    void cincoErrosEspalhadosEmMaisDe15MinutosNaoBloqueiam() {
        erros(0, 4, 8, 12, 16);

        assertThatCode(() -> em(T0.plusMinutes(17)).conferir("diego@academia.local")).doesNotThrowAnyException();
    }

    @Test
    void loginCertoZeraAContagem() {
        erros(0, 1, 2);
        historico.add(new TentativaLogin("diego@academia.local", T0.plusMinutes(3), true));
        erros(4, 5, 6, 7);

        assertThatCode(() -> em(T0.plusMinutes(8)).conferir("diego@academia.local")).doesNotThrowAnyException();
    }

    @Test
    void semHistoricoNaoBloqueia() {
        assertThatCode(() -> em(T0).conferir("ninguem@academia.local")).doesNotThrowAnyException();
    }
}
