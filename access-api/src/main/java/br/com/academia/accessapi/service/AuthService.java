package br.com.academia.accessapi.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.academia.accessapi.dto.EstadoResposta;
import br.com.academia.accessapi.dto.LoginRequest;
import br.com.academia.accessapi.dto.PrimeiroAcessoRequest;
import br.com.academia.accessapi.dto.UsuarioResposta;
import br.com.academia.accessapi.exception.ApiException;
import br.com.academia.accessapi.mapper.UsuarioMapper;
import br.com.academia.accessapi.model.UsuarioPainel;
import br.com.academia.accessapi.model.Perfil;
import br.com.academia.accessapi.repository.PerfilRepository;
import br.com.academia.accessapi.repository.UsuarioPainelRepository;
import br.com.academia.accessapi.security.JwtService;
import br.com.academia.accessapi.security.UsuarioLogado;

@Service
public class AuthService {

    /** Uma só instância da access-api nesta POC: travas na memória bastam (64 faixas por hash do e-mail). */
    private static final ReentrantLock[] TRAVAS = new ReentrantLock[64];

    static {
        for (int i = 0; i < TRAVAS.length; i++) {
            TRAVAS[i] = new ReentrantLock();
        }
    }

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UsuarioPainelRepository usuarios;
    private final PerfilRepository perfis;
    private final PasswordEncoder senhas;
    private final LimiteTentativasService limite;
    private final JwtService jwt;
    private final UsuarioMapper mapper;
    /** E-mail inexistente também passa pelo BCrypt: a resposta leva o mesmo tempo da senha errada. */
    private final String hashFicticio;

    public AuthService(UsuarioPainelRepository usuarios, PasswordEncoder senhas, LimiteTentativasService limite,
            JwtService jwt, UsuarioMapper mapper, PerfilRepository perfis) {
        this.usuarios = usuarios;
        this.perfis = perfis;
        this.senhas = senhas;
        this.limite = limite;
        this.jwt = jwt;
        this.mapper = mapper;
        this.hashFicticio = senhas.encode(UUID.randomUUID().toString());
    }

    @Transactional(readOnly = true)
    public EstadoResposta estado(UsuarioLogado logado) {
        return new EstadoResposta(usuarios.count() == 0, logado == null ? null : mapper.paraResposta(logado));
    }

    /** Só sem nenhum usuário; depois disso a rota "não existe" (404), inclusive com dois pedidos ao mesmo tempo. */
    @Transactional
    public UsuarioResposta primeiroAcesso(PrimeiroAcessoRequest pedido) {
        usuarios.travarUsuariosDoPainel();
        if (usuarios.count() > 0) {
            throw ApiException.naoEncontrado("rota inexistente");
        }
        Perfil perfilAdmin = perfis.findByCodigo(Perfil.ADMIN).orElseThrow(() -> {
            log.error("perfil ADMIN ausente no banco; o primeiro acesso não pode criar o administrador");
            return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PERFIL_ADMIN_AUSENTE",
                "Perfil ADMIN não encontrado; confira a migração.");
        });
        var admin = new UsuarioPainel();
        admin.setNome(pedido.nome());
        admin.setEmail(pedido.email().toLowerCase(Locale.ROOT));
        admin.setSenhaHash(senhas.encode(pedido.senha()));
        admin.setPerfil(perfilAdmin);
        return mapper.paraResposta(usuarios.save(admin));
    }

    public Login login(LoginRequest pedido) {
        String email = pedido.email().strip().toLowerCase(Locale.ROOT);
        // pedidos do mesmo e-mail um de cada vez: conferir, BCrypt e registrar sem corrida (5 tentativas valem 5)
        ReentrantLock trava = TRAVAS[Math.floorMod(email.hashCode(), TRAVAS.length)];
        trava.lock();
        try {
            return entrar(email, pedido.senha());
        } finally {
            trava.unlock();
        }
    }

    private Login entrar(String email, String senha) {
        limite.conferir(email);
        var usuario = usuarios.findByEmail(email);
        String hash = usuario.map(UsuarioPainel::getSenhaHash).orElse(hashFicticio);
        // o BCrypt só usa 72 bytes: senha maior nunca foi aceita no cadastro e não pode bater pelo prefixo
        boolean cabeNoBcrypt = senha.getBytes(StandardCharsets.UTF_8).length <= 72;
        boolean senhaCerta = senhas.matches(cabeNoBcrypt ? senha : "", hash) && cabeNoBcrypt;
        if (usuario.isEmpty() || !senhaCerta || !usuario.get().isAtivo()) {
            limite.registrar(email, false);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "CREDENCIAIS_INVALIDAS", "e-mail ou senha inválidos");
        }
        limite.registrar(email, true);
        var u = usuario.get();
        return new Login(mapper.paraResposta(u), jwt.gerar(u.getId(), u.getSessaoVersao()));
    }

    /** Soma 1 na versão da sessão: o JWT antigo deixa de valer na hora. */
    @Transactional
    public void logout(UsuarioLogado logado) {
        if (logado != null) {
            usuarios.findById(logado.id()).ifPresent(UsuarioPainel::encerrarSessoes);
        }
    }

    public record Login(UsuarioResposta usuario, String token) {

        @Override
        public String toString() {
            return "Login[" + usuario + "]";
        }
    }
}
