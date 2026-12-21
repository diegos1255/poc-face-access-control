-- Usuários do painel e tentativas de login (CMP-09).
CREATE TABLE usuario_painel (
    id             UUID PRIMARY KEY,
    nome           VARCHAR(120) NOT NULL,
    email          VARCHAR(160) NOT NULL UNIQUE,
    senha_hash     VARCHAR(100) NOT NULL,
    papel          VARCHAR(10)  NOT NULL CHECK (papel IN ('ADMIN', 'RECEPCAO')),
    ativo          BOOLEAN      NOT NULL DEFAULT TRUE,
    sessao_versao  INT          NOT NULL DEFAULT 0,
    created_date   TIMESTAMPTZ  NOT NULL,
    updated_date   TIMESTAMPTZ  NOT NULL
);

CREATE TABLE tentativa_login (
    id           BIGSERIAL PRIMARY KEY,
    email        VARCHAR(160) NOT NULL,
    ocorrida_em  TIMESTAMPTZ  NOT NULL,
    sucesso      BOOLEAN      NOT NULL
);

CREATE INDEX tentativa_login_email_ocorrida ON tentativa_login (email, ocorrida_em);
