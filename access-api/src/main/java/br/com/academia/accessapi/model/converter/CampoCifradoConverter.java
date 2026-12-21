package br.com.academia.accessapi.model.converter;

import br.com.academia.accessapi.exception.DadoIlegivelException;
import br.com.academia.accessapi.service.CifradorDados;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * Cifra ao gravar e decifra ao ler; nulo continua nulo. Criado pelo Spring (SpringBeanContainer do Hibernate).
 * O converter não conhece o id da linha: um campo que não decifra vira {@link #ILEGIVEL} e o {@code @PostLoad} do
 * Aluno lança a falha já com o id (CMP-11).
 */
@Converter
public class CampoCifradoConverter implements AttributeConverter<String, byte[]> {

    public static final String ILEGIVEL = "\u0000ilegivel";

    private final CifradorDados cifrador;

    public CampoCifradoConverter(CifradorDados cifrador) {
        this.cifrador = cifrador;
    }

    @Override
    public byte[] convertToDatabaseColumn(String valor) {
        if (ILEGIVEL.equals(valor)) {
            throw new DadoIlegivelException();
        }
        return cifrador.cifrar(valor);
    }

    @Override
    public String convertToEntityAttribute(byte[] cifrado) {
        try {
            return cifrador.decifrar(cifrado);
        } catch (DadoIlegivelException e) {
            return ILEGIVEL;
        }
    }
}
