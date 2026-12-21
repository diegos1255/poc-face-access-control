package br.com.academia.accessapi.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.academia.accessapi.dto.MenuResposta;
import br.com.academia.accessapi.dto.PerfilResposta;
import br.com.academia.accessapi.mapper.UsuarioMapper;
import br.com.academia.accessapi.repository.PerfilRepository;
import br.com.academia.accessapi.security.UsuarioAtual;

/** Menus do perfil de quem está logado e a lista de perfis do formulário de usuário (REQ-17). */
@Service
public class MenuService {

    private final PerfilRepository perfis;
    private final UsuarioAtual usuarioAtual;
    private final UsuarioMapper mapper;

    public MenuService(PerfilRepository perfis, UsuarioAtual usuarioAtual, UsuarioMapper mapper) {
        this.perfis = perfis;
        this.usuarioAtual = usuarioAtual;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<MenuResposta> meusMenus() {
        return perfis.menusDoPerfil(usuarioAtual.obter().perfilId()).stream().map(mapper::paraMenu).toList();
    }

    @Transactional(readOnly = true)
    public List<PerfilResposta> perfis() {
        return perfis.findAllByOrderByNome().stream().map(mapper::paraPerfil).toList();
    }
}
