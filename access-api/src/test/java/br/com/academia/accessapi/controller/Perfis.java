package br.com.academia.accessapi.controller;

import br.com.academia.accessapi.Navegador;

/** Id do perfil pelo código, como o formulário de usuário do painel faz (GET /api/perfis). */
final class Perfis {

    private Perfis() {
    }

    static String id(Navegador admin, String codigo) {
        for (var perfil : admin.get("/api/perfis").corpo()) {
            if (perfil.get("codigo").asString().equals(codigo)) {
                return perfil.get("id").asString();
            }
        }
        throw new IllegalStateException("perfil " + codigo + " não existe");
    }
}
