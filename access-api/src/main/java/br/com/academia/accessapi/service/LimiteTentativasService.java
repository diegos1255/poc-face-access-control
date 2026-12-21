package br.com.academia.accessapi.service;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.com.academia.accessapi.exception.ApiException;
import br.com.academia.accessapi.model.TentativaLogin;
import br.com.academia.accessapi.repository.TentativaLoginRepository;

/**
 * 5 erros do mesmo e-mail (em minúsculas) em até 15 min bloqueiam o login até 15 min depois do 5º erro. Um login
 * certo zera a contagem. Pedidos recusados com 429 não são gravados.
 */
@Service
public class LimiteTentativasService {

    static final int MAXIMO_ERROS = 5;
    static final Duration JANELA = Duration.ofMinutes(15);

    private final TentativaLoginRepository tentativas;
    private final Clock relogio;

    public LimiteTentativasService(TentativaLoginRepository tentativas, Clock relogio) {
        this.tentativas = tentativas;
        this.relogio = relogio;
    }

    @Transactional(readOnly = true)
    public void conferir(String email) {
        OffsetDateTime agora = OffsetDateTime.now(relogio);
        OffsetDateTime desde = agora.minus(JANELA.multipliedBy(2));
        var ultimoSucesso = tentativas.findTopByEmailAndSucessoTrueOrderByOcorridaEmDesc(email);
        if (ultimoSucesso.isPresent() && ultimoSucesso.get().getOcorridaEm().isAfter(desde)) {
            desde = ultimoSucesso.get().getOcorridaEm();
        }
        List<TentativaLogin> erros =
            tentativas.findTop5ByEmailAndSucessoFalseAndOcorridaEmAfterOrderByOcorridaEmDesc(email, desde);
        if (erros.size() < MAXIMO_ERROS) {
            return;
        }
        OffsetDateTime quintoErro = erros.get(0).getOcorridaEm();
        OffsetDateTime primeiroErro = erros.get(MAXIMO_ERROS - 1).getOcorridaEm();
        boolean dentroDaJanela = Duration.between(primeiroErro, quintoErro).compareTo(JANELA) <= 0;
        if (dentroDaJanela && agora.isBefore(quintoErro.plus(JANELA))) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "MUITAS_TENTATIVAS",
                "muitas tentativas de login; tente de novo em alguns minutos");
        }
    }

    /** Em transação própria: o erro de login fica gravado mesmo com o pedido terminando em 401. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrar(String email, boolean sucesso) {
        tentativas.save(new TentativaLogin(email, OffsetDateTime.now(relogio), sucesso));
    }
}
