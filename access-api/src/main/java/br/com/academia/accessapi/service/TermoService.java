package br.com.academia.accessapi.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import br.com.academia.accessapi.config.AcademiaProperties;
import br.com.academia.accessapi.dto.TermoResposta;

/** O texto vigente fica no backend, em termo/<versão>.md; a versão vem de TERMO_VERSAO_ATUAL. */
@Service
public class TermoService {

    private final TermoResposta vigente;

    public TermoService(AcademiaProperties propriedades) {
        String versao = propriedades.termoVersaoAtual();
        var arquivo = new ClassPathResource("termo/" + versao + ".md");
        if (!arquivo.exists()) {
            throw new IllegalStateException("termo da versão " + versao + " não encontrado em termo/" + versao + ".md");
        }
        try {
            this.vigente = new TermoResposta(versao, arquivo.getContentAsString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public TermoResposta vigente() {
        return vigente;
    }

    public String versaoVigente() {
        return vigente.versao();
    }
}
