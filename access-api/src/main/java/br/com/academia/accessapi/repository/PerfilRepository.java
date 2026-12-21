package br.com.academia.accessapi.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.academia.accessapi.model.Perfil;

/** Perfis e os menus de cada um (REQ-17), lidos do banco a cada pedido: mudança em perfil_menu vale no pedido seguinte. */
public interface PerfilRepository extends JpaRepository<Perfil, UUID> {

    Optional<Perfil> findByCodigo(String codigo);

    List<Perfil> findAllByOrderByNome();

    @Query(value = """
        SELECT m.codigo AS codigo, m.rotulo AS rotulo, m.rota AS rota FROM menu m
        JOIN perfil_menu pm ON pm.menu_id = m.id WHERE pm.perfil_id = :perfilId ORDER BY m.ordem, m.codigo
        """, nativeQuery = true)
    List<MenuDoPerfil> menusDoPerfil(@Param("perfilId") UUID perfilId);

    @Query(value = """
        SELECT EXISTS (SELECT 1 FROM perfil_menu pm JOIN menu m ON m.id = pm.menu_id
        WHERE pm.perfil_id = :perfilId AND m.codigo = :menu)
        """, nativeQuery = true)
    boolean temMenu(@Param("perfilId") UUID perfilId, @Param("menu") String menu);

    interface MenuDoPerfil {
        String getCodigo();

        String getRotulo();

        String getRota();
    }
}
