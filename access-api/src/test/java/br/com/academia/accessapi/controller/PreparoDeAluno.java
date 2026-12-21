package br.com.academia.accessapi.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.function.Supplier;

import br.com.academia.accessapi.Navegador;

/** Primeiro acesso, recepção logada e a Maria com o rosto cadastrado (face-service falso), para os testes da F9/F10. */
final class PreparoDeAluno {

    static final Map<String, Object> MARIA = Map.of("nome", "Maria Souza", "cpf", "529.982.247-25",
        "telefone", "(11) 98765-4321", "email", "maria@exemplo.com", "consentimentoBiometria", true,
        "versaoTermo", "2026-12-v1");

    private PreparoDeAluno() {
    }

    static Navegador recepcaoLogada(Supplier<Navegador> novo) {
        var admin = novo.get();
        admin.get("/api/auth/estado");
        admin.post("/api/auth/primeiro-acesso", Map.of("nome", "Diego", "email", "diego@academia.local",
            "senha", "Senha12345"));
        admin.post("/api/auth/login", Map.of("email", "diego@academia.local", "senha", "Senha12345"));
        admin.post("/api/usuarios", Map.of("nome", "Ana Recepção", "email", "ana@academia.local",
            "senha", "Recepcao123", "perfilId", Perfis.id(admin, "RECEPCAO")));
        var recepcao = novo.get();
        recepcao.get("/api/auth/estado");
        recepcao.post("/api/auth/login", Map.of("email", "ana@academia.local", "senha", "Recepcao123"));
        return recepcao;
    }

    static String criarMaria(Navegador recepcao) {
        var criada = recepcao.post("/api/alunos", MARIA);
        assertThat(criada.status()).isEqualTo(201);
        return criada.corpo().get("id").asString();
    }

    static String criarMariaComRosto(Navegador recepcao) {
        String id = criarMaria(recepcao);
        assertThat(recepcao.post("/api/alunos/" + id + "/biometria").status()).isEqualTo(201);
        return id;
    }
}
