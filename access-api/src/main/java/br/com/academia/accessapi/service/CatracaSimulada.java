package br.com.academia.accessapi.service;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Na POC não há catraca física: abrir é uma linha no log (CMP-12). */
@Component
public class CatracaSimulada {

    private static final Logger log = LoggerFactory.getLogger(CatracaSimulada.class);

    public void abrir(UUID alunoId) {
        log.info("CATRACA ABRIR aluno={}", alunoId);
    }
}
