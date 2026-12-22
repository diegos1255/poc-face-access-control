package br.com.academia.accessapi.security;

/** Códigos dos menus da carga da V5 e da V6 (tabela menu), usados nas anotações @Menu e nas regras (REQ-17, REQ-19). */
public final class CodigosDeMenu {

    public static final String DASHBOARD = "DASHBOARD";
    public static final String ALUNOS = "ALUNOS";
    public static final String ACESSOS = "ACESSOS";
    /** Quem tem este menu administra os usuários do painel; sempre sobra pelo menos um ativo com ele. */
    public static final String USUARIOS = "USUARIOS";

    private CodigosDeMenu() {
    }
}
