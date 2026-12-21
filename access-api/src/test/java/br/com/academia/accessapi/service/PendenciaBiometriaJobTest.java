package br.com.academia.accessapi.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;

/** REQ-13: a cada falha o intervalo dobra (1, 2, 4… min) até 60 min, e o job nunca desiste. */
class PendenciaBiometriaJobTest {

    @Test
    void intervalosDobramAteUmaHora() {
        assertThat(PendenciaBiometriaJob.intervaloDepoisDe(1)).isEqualTo(Duration.ofMinutes(1));
        assertThat(PendenciaBiometriaJob.intervaloDepoisDe(2)).isEqualTo(Duration.ofMinutes(2));
        assertThat(PendenciaBiometriaJob.intervaloDepoisDe(3)).isEqualTo(Duration.ofMinutes(4));
        assertThat(PendenciaBiometriaJob.intervaloDepoisDe(6)).isEqualTo(Duration.ofMinutes(32));
        assertThat(PendenciaBiometriaJob.intervaloDepoisDe(7)).isEqualTo(Duration.ofMinutes(60));
        assertThat(PendenciaBiometriaJob.intervaloDepoisDe(8)).isEqualTo(Duration.ofMinutes(60));
    }

    @Test
    void naoEstouraNemDesisteDepoisDeMilTentativas() {
        assertThat(PendenciaBiometriaJob.intervaloDepoisDe(1441)).isEqualTo(Duration.ofMinutes(60));
        assertThat(PendenciaBiometriaJob.intervaloDepoisDe(Integer.MAX_VALUE)).isEqualTo(Duration.ofMinutes(60));
    }
}
