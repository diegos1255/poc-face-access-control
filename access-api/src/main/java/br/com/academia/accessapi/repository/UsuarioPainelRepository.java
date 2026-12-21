package br.com.academia.accessapi.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import br.com.academia.accessapi.model.UsuarioPainel;
import br.com.academia.accessapi.model.enums.Papel;

public interface UsuarioPainelRepository extends JpaRepository<UsuarioPainel, UUID> {

    Optional<UsuarioPainel> findByEmail(String email);

    boolean existsByEmail(String email);

    long countByPapelAndAtivoTrueAndIdNot(Papel papel, UUID id);

    /**
     * Serializa o primeiro acesso (com dois pedidos juntos, um cria o ADMIN e o outro já vê 1 usuário) e as
     * desativações (sempre sobra um ADMIN ativo).
     */
    @Modifying
    @Query(value = "LOCK TABLE usuario_painel IN SHARE ROW EXCLUSIVE MODE", nativeQuery = true)
    void travarParaPrimeiroAcesso();
}
