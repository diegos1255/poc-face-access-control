package br.com.academia.accessapi.service;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.academia.accessapi.dto.NovoUsuarioRequest;
import br.com.academia.accessapi.dto.UsuarioPainelResposta;
import br.com.academia.accessapi.exception.ApiException;
import br.com.academia.accessapi.mapper.UsuarioMapper;
import br.com.academia.accessapi.model.UsuarioPainel;
import br.com.academia.accessapi.model.enums.Papel;
import br.com.academia.accessapi.repository.UsuarioPainelRepository;
import br.com.academia.accessapi.security.UsuarioAtual;

@Service
public class UsuarioPainelService {

    private final UsuarioPainelRepository usuarios;
    private final PasswordEncoder senhas;
    private final UsuarioMapper mapper;
    private final UsuarioAtual usuarioAtual;

    public UsuarioPainelService(UsuarioPainelRepository usuarios, PasswordEncoder senhas, UsuarioMapper mapper,
            UsuarioAtual usuarioAtual) {
        this.usuarios = usuarios;
        this.senhas = senhas;
        this.mapper = mapper;
        this.usuarioAtual = usuarioAtual;
    }

    @Transactional(readOnly = true)
    public List<UsuarioPainelResposta> listar() {
        return usuarios.findAll(Sort.by("nome")).stream().map(mapper::paraPainel).toList();
    }

    @Transactional
    public UsuarioPainelResposta criar(NovoUsuarioRequest pedido) {
        String email = pedido.email().toLowerCase(Locale.ROOT);
        if (usuarios.existsByEmail(email)) {
            throw emailRepetido();
        }
        var usuario = new UsuarioPainel();
        usuario.setNome(pedido.nome());
        usuario.setEmail(email);
        usuario.setSenhaHash(senhas.encode(pedido.senha()));
        usuario.setPapel(pedido.papel());
        try {
            return mapper.paraPainel(usuarios.saveAndFlush(usuario));
        } catch (DataIntegrityViolationException e) {
            throw emailRepetido();
        }
    }

    /** Desativar encerra as sessões abertas do usuário; um ADMIN não desativa a si mesmo. */
    @Transactional
    public UsuarioPainelResposta alterarAtivo(UUID id, boolean ativo) {
        if (!ativo && id.equals(usuarioAtual.obter().id())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "NAO_PODE_DESATIVAR_A_SI",
                "você não pode desativar o seu próprio usuário");
        }
        usuarios.travarParaPrimeiroAcesso(); // serializa desativações: dois ADMIN não se desativam ao mesmo tempo
        var usuario = usuarios.findById(id).orElseThrow(() -> ApiException.naoEncontrado("usuário não encontrado"));
        if (!ativo && usuario.getPapel() == Papel.ADMIN
                && usuarios.countByPapelAndAtivoTrueAndIdNot(Papel.ADMIN, id) == 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "ULTIMO_ADMIN",
                "o painel precisa de pelo menos um ADMIN ativo");
        }
        if (usuario.isAtivo() && !ativo) {
            usuario.encerrarSessoes();
        }
        usuario.setAtivo(ativo);
        return mapper.paraPainel(usuario);
    }

    private static ApiException emailRepetido() {
        return new ApiException(HttpStatus.CONFLICT, "EMAIL_JA_CADASTRADO", "já existe um usuário com esse e-mail");
    }
}
