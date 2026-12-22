-- REQ-19: o Dashboard vira a primeira tela (ordem 0) dos dois perfis da carga. Um DASHBOARD criado à mão pelo
-- DBeaver não derruba a subida; perfis criados à mão não recebem o menu.
INSERT INTO menu (codigo, rotulo, rota, ordem) VALUES ('DASHBOARD', 'Dashboard', '/dashboard', 0)
    ON CONFLICT (codigo) DO NOTHING;

INSERT INTO perfil_menu (perfil_id, menu_id)
    SELECT p.id, m.id FROM perfil p, menu m
    WHERE p.codigo IN ('ADMIN', 'RECEPCAO') AND m.codigo = 'DASHBOARD'
    ON CONFLICT DO NOTHING;
