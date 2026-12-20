# POC — Controle de acesso facial (Sistema da Academia)

Este projeto usa o plugin sdd-diego. Regras em `.sdd/constituicao.md`; fluxo em `/sdd-diego:status`.

- Três partes no mesmo repositório (D-5): `face-service/` (Python, roda no Windows por causa da webcam), `access-api/` (Java 21 + Spring Boot 4) e `web/` (React).
- Nunca gravar imagem de rosto nem versionar biometria, `.env` ou chaves (PJ-01, PR-13).
- Testes nunca usam a webcam real nem o banco do compose principal (PJ-06).
