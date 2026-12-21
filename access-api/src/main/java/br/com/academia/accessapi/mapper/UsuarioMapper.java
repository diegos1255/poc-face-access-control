package br.com.academia.accessapi.mapper;

import org.mapstruct.Mapper;

import br.com.academia.accessapi.dto.MenuResposta;
import br.com.academia.accessapi.dto.PerfilResposta;
import br.com.academia.accessapi.dto.PerfilResumo;
import br.com.academia.accessapi.dto.UsuarioPainelResposta;
import br.com.academia.accessapi.dto.UsuarioResposta;
import br.com.academia.accessapi.model.Perfil;
import br.com.academia.accessapi.model.UsuarioPainel;
import br.com.academia.accessapi.repository.PerfilRepository.MenuDoPerfil;
import br.com.academia.accessapi.security.UsuarioLogado;

@Mapper
public interface UsuarioMapper {

    UsuarioResposta paraResposta(UsuarioPainel usuario);

    default UsuarioResposta paraResposta(UsuarioLogado usuario) {
        return new UsuarioResposta(usuario.id(), usuario.nome(),
            new PerfilResumo(usuario.perfilCodigo(), usuario.perfilNome()));
    }

    PerfilResumo paraResumo(Perfil perfil);

    PerfilResposta paraPerfil(Perfil perfil);

    UsuarioPainelResposta paraPainel(UsuarioPainel usuario);

    MenuResposta paraMenu(MenuDoPerfil menu);
}
