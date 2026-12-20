-- Vetores do rosto, sempre cifrados (CMP-06). Escrito para servir ao SQLite (F3 a F8) e ao PostgreSQL (F9).
CREATE TABLE IF NOT EXISTS vetor (
    id            UUID PRIMARY KEY,
    aluno_id      UUID NOT NULL,
    vetor_cifrado BYTEA NOT NULL,
    nonce         BYTEA NOT NULL,
    criado_em     TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS vetor_aluno_id ON vetor (aluno_id);
