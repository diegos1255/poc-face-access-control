# poc-face-access-control

POC de controle de acesso facial para a catraca de uma academia (demanda ACAD-01).

- `face-service/` — Python: câmera, detecção (YuNet), reconhecimento (SFace) e vivacidade. Roda direto no Windows.
- `access-api/` — Java 21 + Spring Boot 4: alunos, consentimento, regra de acesso e histórico.
- `web/` — painel React para a recepção.

## Preparar o ambiente (Windows)

Pré-requisitos: Python 3.12+ (testado no 3.14), Java 21, Node 24, Docker Desktop, Git Bash.

```bash
# 1. chaves e senhas locais (recusa se o .env já existe; --forcar troca tudo e torna ilegíveis os dados gravados)
python scripts/gerar_env.py

# 2. face-service
python -m venv face-service/.venv
face-service/.venv/Scripts/python -m pip install -e "face-service[dev]"
face-service/.venv/Scripts/python face-service/scripts/baixar_modelos.py

# 3. web
cd web && npm install && cd ..
```

## Testes

```bash
face-service/.venv/Scripts/python -m pytest -q scripts face-service/tests
cd access-api && ./mvnw.cmd -q test && cd ..
cd web && npx vitest run && cd ..
```

O passo a passo completo (subir a stack, cadastrar alunos, usar a catraca) chega nas próximas fases.
