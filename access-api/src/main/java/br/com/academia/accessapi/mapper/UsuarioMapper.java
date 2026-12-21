package br.com.academia.accessapi.mapper;

import org.mapstruct.Mapper;

import br.com.academia.accessapi.dto.UsuarioPainelResposta;
import br.com.academia.accessapi.dto.UsuarioResposta;
import br.com.academia.accessapi.model.UsuarioPainel;
import br.com.academia.accessapi.security.UsuarioLogado;

@Mapper
public interface UsuarioMapper {

    UsuarioResposta paraResposta(UsuarioPainel usuario);

    UsuarioResposta paraResposta(UsuarioLogado usuario);

    UsuarioPainelResposta paraPainel(UsuarioPainel usuario);
}
