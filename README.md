# poc-face-access-control

POC de controle de acesso facial para a catraca de uma academia (demanda ACAD-01).

- `face-service/` — Python: câmera, detecção (YuNet), reconhecimento (SFace) e vivacidade (MiniFASNetV2). Roda direto no Windows, porque o Docker não enxerga a webcam.
- `access-api/` — Java 21 + Spring Boot 4: alunos, consentimento, regra de acesso, histórico e exclusão.
- `web/` — painel React da recepção, servido por nginx.
- PostgreSQL 17 no Docker: esquema `academia` (access-api) e esquema `biometria` (face-service), cada um com o seu usuário.

Tudo fica preso a `127.0.0.1`: painel em 3020, access-api em 8180, face-service em 8100 e PostgreSQL em 5450.

## 1. Preparar o ambiente (Windows, uma vez)

Pré-requisitos: Python 3.12+ (testado no 3.14), Java 21, Node 24, Docker Desktop ligado e Git Bash. Os comandos abaixo são do Git Bash, na raiz do repositório.

```bash
# chaves e senhas locais (recusa se o .env já existe; --forcar troca tudo e torna ilegíveis os dados gravados)
python scripts/gerar_env.py

# face-service
python -m venv face-service/.venv
face-service/.venv/Scripts/python -m pip install -e "face-service[dev]"
face-service/.venv/Scripts/python face-service/scripts/baixar_modelos.py

# web (só para rodar os testes; o painel em si roda no Docker)
cd web && npm install && cd ..
```

O `.env` nunca vai para o git. Ele guarda as chaves AES-256-GCM dos vetores e dos dados pessoais: perder o `.env` torna esses dados ilegíveis.

## 2. Subir a stack

```bash
docker compose up -d --build
```

Sobem o PostgreSQL, a access-api e o painel. Na primeira vez o PostgreSQL cria os dois esquemas e os dois usuários (`docker/postgres/init.sh`).

Em outro terminal, o face-service (abre a janela "Catraca" com a webcam):

```bash
cd face-service
.venv/Scripts/python -m face_service api
```

Ele lê o `.env` da raiz, guarda os vetores no PostgreSQL (`BIOMETRIA_BANCO=postgres`) e pede a decisão de cada passagem à access-api.

Um `.env` criado antes da F9 tem `BIOMETRIA_BANCO=sqlite`: o modo `api` recusa e pede a troca. Edite a linha para `BIOMETRIA_BANCO=postgres` (as chaves continuam as mesmas) e cadastre os rostos de novo pelo painel, porque o PostgreSQL começa vazio.

## 3. Usar

1. Abra <http://127.0.0.1:3020>. Na primeira vez a tela pede o **primeiro acesso**: crie o administrador.
2. Em **Alunos › Novo aluno**, cadastre o aluno com o aceite do termo de consentimento.
3. No detalhe do aluno, clique em **Cadastrar rosto** e olhe para a webcam: a janela da catraca captura 5 amostras.
4. Passe na frente da câmera: a faixa verde mostra "LIBERADO — <primeiro nome>". Desconhecido, foto ou tela no celular, mensalidade em atraso, aluno inativo, sem consentimento ou sem rosto mostram a faixa vermelha com o motivo.
5. Em **Acessos** ficam as passagens do dia, das mais recentes para as mais antigas.
6. No detalhe do aluno: **Mudar situação** (Ativo, Inadimplente, Inativo), **Revogar consentimento** (apaga o rosto) e **Excluir aluno** (apaga nome, CPF, telefone, e-mail e o rosto; o histórico fica só com o código do aluno). Com o face-service desligado, a exclusão responde "Exclusão registrada; a biometria será apagada quando o serviço voltar" e a access-api tenta de novo sozinha (1, 2, 4… até 60 minutos).

Se a access-api cair, a catraca mostra "NEGADO — sistema indisponível" (falha fechada).

**Perfis e menus.** O que cada usuário do painel vê e pode chamar vem do banco: tabelas `academia.perfil`, `academia.menu` e `academia.perfil_menu` (sem tela nesta POC; edite pelo DBeaver). A carga inicial dá ao perfil `ADMIN` os menus Dashboard, Alunos, Acessos e Usuários, e ao `RECEPCAO` Dashboard, Alunos e Acessos. A mudança vale no pedido seguinte, sem sair e entrar: uma linha nova em `perfil_menu` libera o menu, uma apagada faz a API responder 403 e o painel tirar o menu do topo. O perfil de código `ADMIN` **não pode ser apagado nem renomeado**: o primeiro acesso cria o administrador com ele (sem ele, 503 "Perfil ADMIN não encontrado; confira a migração."). Pelo painel, sempre sobra pelo menos um usuário ativo com o menu Usuários; no DBeaver, não tire o menu `USUARIOS` do último perfil que o tem, senão ninguém mais abre a tela de usuários. Depois da migração V5, quem estava logado precisa entrar de novo.

**Dashboard.** Depois de entrar, o painel abre o Dashboard (o menu `DASHBOARD` tem `ordem` 0): cartões com o total de alunos, os ativos e os liberados e negados de hoje, roscas por situação e por biometria, as passagens dos últimos 7 dias e os motivos de negação de hoje. Só contagens, sem dado pessoal; alunos excluídos não entram nas contagens de alunos. O botão Atualizar busca de novo. Para um perfil não ver o Dashboard, tire a linha dele em `perfil_menu`: o login passa a abrir o primeiro menu que sobrou.

**Sem id na URL.** O aluno abre pelo botão **Editar** da lista (ou pela busca por CPF) em `/alunos/detalhe`: o código do aluno não aparece na barra de endereço. Recarregar a página (F5) mantém o aluno aberto até sair do painel.

**Um rosto em um cadastro só.** Ao cadastrar um rosto que a catraca já reconhece como outro aluno, o painel recusa com "Este rosto já está cadastrado para outro aluno." e um link "Ver o aluno com este rosto" (com o selo "Excluído", se for o caso). Se o aviso disser "Este rosto está num cadastro que não existe mais", o vetor ficou de um teste feito direto no face-service: na coleção `face-service/postman/`, rode "Limpar o aluno de teste" trocando o `alunoId` pelo id que aparece como `outro_aluno_id=` no terminal do face-service.

## 4. Parar

```bash
docker compose down        # mantém os dados
docker compose down -v     # apaga os dados do PostgreSQL também
```

O face-service para com Ctrl+C no terminal ou `q` na janela da catraca.

## 5. Testes

Os testes nunca usam a webcam real nem o banco do compose: o PostgreSQL dos testes sobe pelo Testcontainers (o Docker precisa estar ligado; sem ele os testes do banco **falham** com "Docker indisponível").

```bash
face-service/.venv/Scripts/python -m pytest -q scripts face-service/tests
cd access-api && ./mvnw.cmd -q test && cd ..
cd web && npx vitest run && cd ..
```

Coleções do Postman: `access-api/postman/` e `face-service/postman/`.

## 6. Medições e relatório

- `face-service` `catraca` e `cadastrar` usam um SQLite local (`face-service/dados/`, fora do git) só para as pessoas de teste das medições.
- O relatório da POC, com o roteiro de apresentação, está em `docs/relatorio-poc.md`.
