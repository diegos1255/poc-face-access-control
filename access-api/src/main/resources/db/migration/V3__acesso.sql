-- Histórico de passagens na catraca (CMP-12). Só o aluno_id: depois da exclusão a linha continua (PJ-05).
CREATE TABLE acesso (
    id           UUID PRIMARY KEY,
    aluno_id     UUID,
    resultado    VARCHAR(10)  NOT NULL CHECK (resultado IN ('LIBERADO', 'NEGADO')),
    motivo       VARCHAR(30)  NOT NULL CHECK (motivo IN ('OK', 'DESCONHECIDO', 'FRAUDE', 'INADIMPLENTE', 'INATIVO',
                                                         'EXCLUIDO', 'SEM_CONSENTIMENTO', 'SEM_BIOMETRIA')),
    semelhanca   NUMERIC(4, 3),
    vivacidade   NUMERIC(4, 3),
    ocorrido_em  TIMESTAMPTZ  NOT NULL
);

CREATE INDEX acesso_ocorrido_em ON acesso (ocorrido_em DESC);
CREATE INDEX acesso_aluno ON acesso (aluno_id, ocorrido_em DESC);
