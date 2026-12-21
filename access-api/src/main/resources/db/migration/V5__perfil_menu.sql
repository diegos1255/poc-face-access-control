-- REQ-17: perfis e menus em tabelas; o papel fixo do usuário vira perfil_id. Editáveis pelo DBeaver (sem tela na POC).
CREATE TABLE perfil (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    codigo        VARCHAR(30) NOT NULL UNIQUE,
    nome          VARCHAR(60) NOT NULL,
    created_date  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_date  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE menu (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    codigo        VARCHAR(30) NOT NULL UNIQUE,
    rotulo        VARCHAR(60) NOT NULL,
    rota          VARCHAR(80) NOT NULL CHECK (rota ~ '^/[a-z0-9/-]+$'),
    ordem         INT         NOT NULL,
    created_date  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_date  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE perfil_menu (
    perfil_id  UUID NOT NULL REFERENCES perfil (id) ON DELETE CASCADE,
    menu_id    UUID NOT NULL REFERENCES menu (id) ON DELETE CASCADE,
    PRIMARY KEY (perfil_id, menu_id)
);

INSERT INTO perfil (codigo, nome) VALUES ('ADMIN', 'Administrador'), ('RECEPCAO', 'Recepção');
INSERT INTO menu (codigo, rotulo, rota, ordem) VALUES
    ('ALUNOS', 'Alunos', '/alunos', 1),
    ('ACESSOS', 'Acessos', '/acessos', 2),
    ('USUARIOS', 'Usuários', '/usuarios', 3);
INSERT INTO perfil_menu (perfil_id, menu_id)
    SELECT p.id, m.id FROM perfil p, menu m WHERE p.codigo = 'ADMIN' OR m.codigo IN ('ALUNOS', 'ACESSOS');

ALTER TABLE usuario_painel ADD COLUMN perfil_id UUID REFERENCES perfil (id) ON DELETE RESTRICT;
UPDATE usuario_painel u SET perfil_id = p.id FROM perfil p WHERE p.codigo = u.papel;
ALTER TABLE usuario_painel ALTER COLUMN perfil_id SET NOT NULL;
ALTER TABLE usuario_painel DROP COLUMN papel;
CREATE INDEX ix_usuario_painel_perfil ON usuario_painel (perfil_id);

-- o JWT deixa de levar o papel: as sessões abertas antes desta migração precisam entrar de novo
UPDATE usuario_painel SET sessao_versao = sessao_versao + 1;
