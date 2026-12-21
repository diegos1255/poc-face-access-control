package br.com.academia.accessapi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import br.com.academia.accessapi.exception.ApiException;
import br.com.academia.accessapi.mapper.UsuarioMapper;
import br.com.academia.accessapi.model.Perfil;
import br.com.academia.accessapi.model.UsuarioPainel;
import br.com.academia.accessapi.repository.PerfilRepository;
import br.com.academia.accessapi.repository.UsuarioPainelRepository;
import br.com.academia.accessapi.security.UsuarioAtual;
import br.com.academia.accessapi.security.UsuarioLogado;

/** REQ-17: "último administrador" pelo menu USUARIOS, não por um papel fixo. */
class UsuarioPainelServiceTest {

    UsuarioPainelRepository usuarios = mock(UsuarioPainelRepository.class);
    PerfilRepository perfis = mock(PerfilRepository.class);
    UsuarioAtual atual = mock(UsuarioAtual.class);
    UsuarioPainelService servico;
    UUID eu = UUID.randomUUID();
    UsuarioPainel b;

    @BeforeEach
    void preparar() {
        servico = new UsuarioPainelService(usuarios, mock(PasswordEncoder.class), mock(UsuarioMapper.class), atual,
            perfis);
        when(atual.obter()).thenReturn(new UsuarioLogado(eu, "Eu", UUID.randomUUID(), "ADMIN", "Administrador"));
        var perfil = new Perfil();
        perfil.setId(UUID.randomUUID());
        b = new UsuarioPainel();
        b.setId(UUID.randomUUID());
        b.setPerfil(perfil);
        when(usuarios.findById(b.getId())).thenReturn(Optional.of(b));
    }

    @Test
    void unicoAtivoComOMenuUsuariosNaoPodeSerDesativado() {
        when(perfis.temMenu(b.getPerfil().getId(), "USUARIOS")).thenReturn(true);
        when(usuarios.contarAtivosComMenuExceto("USUARIOS", b.getId())).thenReturn(0L);

        assertThatThrownBy(() -> servico.alterarAtivo(b.getId(), false))
            .isInstanceOfSatisfying(ApiException.class, e -> {
                assertThat(e.getCodigo()).isEqualTo("ULTIMO_ADMIN");
                assertThat(e.getMessage()).isEqualTo("O painel precisa de pelo menos um usuário ativo com o menu Usuários.");
            });
    }

    @Test
    void comOutroAtivoComUsuariosPodeDesativar() {
        when(perfis.temMenu(b.getPerfil().getId(), "USUARIOS")).thenReturn(true);
        when(usuarios.contarAtivosComMenuExceto("USUARIOS", b.getId())).thenReturn(1L);

        servico.alterarAtivo(b.getId(), false);

        assertThat(b.isAtivo()).isFalse();
    }

    @Test
    void semOMenuUsuariosNaoHaConferencia() {
        when(perfis.temMenu(b.getPerfil().getId(), "USUARIOS")).thenReturn(false);
        when(usuarios.contarAtivosComMenuExceto("USUARIOS", b.getId())).thenReturn(0L);

        servico.alterarAtivo(b.getId(), false);

        assertThat(b.isAtivo()).isFalse();
    }

    @Test
    void desativarASiMesmoEConferidoAntes() {
        assertThatThrownBy(() -> servico.alterarAtivo(eu, false))
            .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCodigo()).isEqualTo("NAO_PODE_DESATIVAR_A_SI"));
    }
}
