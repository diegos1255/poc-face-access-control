package br.com.academia.accessapi.model;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@Entity
@Table(name = "tentativa_login")
public class TentativaLogin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 160)
    private String email;

    @Column(name = "ocorrida_em", nullable = false)
    private OffsetDateTime ocorridaEm;

    @Column(nullable = false)
    private boolean sucesso;

    public TentativaLogin(String email, OffsetDateTime ocorridaEm, boolean sucesso) {
        this.email = email;
        this.ocorridaEm = ocorridaEm;
        this.sucesso = sucesso;
    }
}
