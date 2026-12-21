package br.com.academia.accessapi.model;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import lombok.Getter;
import lombok.Setter;

/** id UUID e datas de criação e alteração em TIMESTAMPTZ (JS-09). */
@Getter
@Setter
@MappedSuperclass
public abstract class EntidadeBase {

    @Id
    private UUID id;

    @Column(name = "created_date", nullable = false, updatable = false)
    private OffsetDateTime createdDate;

    @Column(name = "updated_date", nullable = false)
    private OffsetDateTime updatedDate;

    @PrePersist
    void antesDeGravar() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdDate = OffsetDateTime.now();
        updatedDate = createdDate;
    }

    @PreUpdate
    void antesDeAlterar() {
        updatedDate = OffsetDateTime.now();
    }
}
