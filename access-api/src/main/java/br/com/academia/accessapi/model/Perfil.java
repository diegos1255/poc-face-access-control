package br.com.academia.accessapi.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Perfil do usuário do painel (REQ-17): os menus dele ficam em perfil_menu, editados pelo banco. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "perfil")
public class Perfil extends EntidadeBase {

    public static final String ADMIN = "ADMIN";

    @Column(nullable = false, length = 30, unique = true)
    private String codigo;

    @Column(nullable = false, length = 60)
    private String nome;
}
