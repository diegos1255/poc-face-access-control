-- Alunos com CPF, telefone e e-mail cifrados (AES-256-GCM), consentimento e pendências de biometria (CMP-10, 11, 14).
CREATE TABLE aluno (
    id                UUID PRIMARY KEY,
    nome              VARCHAR(120) NOT NULL,
    cpf_cifrado       BYTEA,
    cpf_hash          VARCHAR(80)  NOT NULL UNIQUE,
    telefone_cifrado  BYTEA,
    email_cifrado     BYTEA,
    situacao          VARCHAR(20)  NOT NULL CHECK (situacao IN ('ATIVO', 'INADIMPLENTE', 'INATIVO', 'EXCLUIDO')),
    biometria         VARCHAR(20)  NOT NULL CHECK (biometria IN ('PENDENTE', 'CADASTRADA')),
    criado_por        UUID         NOT NULL REFERENCES usuario_painel (id),
    created_date      TIMESTAMPTZ  NOT NULL,
    updated_date      TIMESTAMPTZ  NOT NULL
);

CREATE INDEX aluno_nome ON aluno (lower(nome));

CREATE TABLE consentimento (
    id              UUID PRIMARY KEY,
    aluno_id        UUID        NOT NULL REFERENCES aluno (id),
    versao_termo    VARCHAR(20) NOT NULL,
    aceito_em       TIMESTAMPTZ NOT NULL,
    revogado_em     TIMESTAMPTZ,
    registrado_por  UUID        NOT NULL REFERENCES usuario_painel (id)
);

CREATE INDEX consentimento_aluno ON consentimento (aluno_id, aceito_em);

CREATE TABLE pendencia_biometria (
    aluno_id           UUID PRIMARY KEY,
    tipo               VARCHAR(15)  NOT NULL CHECK (tipo IN ('COMPENSACAO', 'REVOGACAO', 'EXCLUSAO')),
    criada_em          TIMESTAMPTZ  NOT NULL,
    tentativas         INT          NOT NULL DEFAULT 0,
    proxima_tentativa  TIMESTAMPTZ  NOT NULL,
    ultimo_erro        VARCHAR(200)
);
