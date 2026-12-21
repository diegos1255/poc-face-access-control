package br.com.academia.accessapi.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.academia.accessapi.model.UsuarioPainel;

public interface UsuarioPainelRepository extends JpaRepository<UsuarioPainel, UUID> {

    Optional<UsuarioPainel> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Usuários ativos, fora o informado, cujo perfil tem o menu (regra do último usuário com o menu Usuários, REQ-17). */
    @Query(value = """
        SELECT count(*) FROM usuario_painel u JOIN perfil_menu pm ON pm.perfil_id = u.perfil_id
        JOIN menu m ON m.id = pm.menu_id WHERE u.ativo AND u.id <> :id AND m.codigo = :menu
        """, nativeQuery = true)
    long contarAtivosComMenuExceto(@Param("menu") String menu, @Param("id") UUID id);

    /**
     * Serializa o primeiro acesso (com dois pedidos juntos, um cria o administrador e o outro já vê 1 usuário) e as
     * desativações (sempre sobra pelo menos um ativo com o menu Usuários).
     */
    @Modifying
    @Query(value = "LOCK TABLE usuario_painel IN SHARE ROW EXCLUSIVE MODE", nativeQuery = true)
    void travarUsuariosDoPainel();
}
