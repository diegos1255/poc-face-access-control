# Constituição — Sistema da Academia

> Regras inegociáveis deste projeto. Os revisores do sdd-diego cobram cada item e citam o id. Mudanças aqui só com o "aprovo" do Diego.

## O sistema

- **Objetivo:** POC de controle de acesso facial para a catraca de uma academia (ACAD-01): webcam → reconhecimento facial → decisão de acesso, com cadastro de alunos num painel web e dados sensíveis criptografados (LGPD). Serve de base para o sistema real da academia.
- **Quem usa:** o Diego (desenvolvimento e apresentação aos colegas); no painel, usuários da recepção (`ADMIN` e `RECEPCAO`). Tudo roda só neste computador.
- **Repositório:** um só nesta POC, `poc-face-access-control` (D-5), com três partes: `face-service/` (Python), `access-api/` (Java) e `web/` (React). No sistema real, front e back ficam em repositórios separados.
- **face-service:** Python 3.14, OpenCV (YuNet + SFace), ONNX Runtime (MiniFASNetV2), FastAPI; roda direto no Windows (o Docker não enxerga a webcam); testes com pytest, lint com ruff.
- **access-api:** Java 21 + Spring Boot 4 (Maven), PostgreSQL 17 com Flyway, Docker Compose.
- **web:** React + Vite + TypeScript + Tailwind, Vitest, ESLint; servido por nginx no Docker Compose.
- **Portas (todas em 127.0.0.1):** painel 3020, access-api 8180, face-service 8100, PostgreSQL 5450.
- **Branch principal:** master

## Regras deste projeto (sobrescrevem os perfis)

- **PJ-01** Nenhuma imagem de rosto é gravada em disco, banco ou log; só vetores cifrados com AES-256-GCM. O rosto de pessoa real nunca vai para o repositório (testes usam fotos de domínio público, D-2).
- **PJ-02** Sem multiusuário por tenant: alunos e acessos são da academia, não de um usuário; sobrescreve JS-07 (`user_id`). O usuário logado do painel vai para `criado_por` e `registrado_por`, sempre do contexto de segurança, nunca do payload.
- **PJ-03** face-service e access-api nunca leem o esquema um do outro; cada um tem o seu usuário de banco; conversam só por HTTP com `X-Service-Token`.
- **PJ-04** Nome do aluno, CPF, telefone, e-mail, senha, cookie, vetor, imagem, chaves e tokens nunca aparecem em log nem em resposta de erro; o CPF nunca vai na URL e sai sempre mascarado.
- **PJ-05** A exclusão do aluno apaga os dados pessoais (exceção ao soft-delete do JS-08, pela LGPD) e os vetores; o histórico de acessos fica só com o `aluno_id`.
- **PJ-06** Testes automáticos nunca usam a webcam real nem o banco do compose principal (câmera falsa, imagens de teste, Testcontainers).
- **PJ-07** As portas publicadas ficam presas a `127.0.0.1`; abrir para a rede exige fase própria, com HTTPS e revisão de segurança.

## Perfis incluídos

# Perfil: processo (sempre incluído)

Regras de processo do Diego. Os revisores citam o id da regra (ex.: `PR-04`) ao apontar desvio.

## Fluxo e aprovações

- **PR-01** Toda mudança passa por uma WORK: feature e fix com plano → spec → código; mudanças pequenas pelo fluxo de ajuste.
  - *Modo demanda:* a demanda é viva até entrar na master: uma pasta, uma sessão, uma branch e um merge no fim. Do pedido do dev nasce a spec (modelo 04) com as fases do plano dev na seção 11; pedido novo no meio do caminho (funcionalidade, bug, mudança) vira **fase nova** da mesma demanda, nunca outra demanda ou sessão.
- **PR-02** Só o Diego aprova portões (plano, protótipo, spec, commit, finalizar), escrevendo no início da mensagem. Ninguém declara aprovação em nome dele.
  - *Modo demanda:* portões SPEC (spec + plano dev, "aprovo"), COMMIT de cada fase ("pode commitar", depois do teste do Diego) e FINALIZAR ("pode finalizar"). Uma fase por vez; fases juntas só quando o Diego pede.
- **PR-03** Nada de código antes da spec aprovada. A spec alterada depois de aprovada precisa ser validada e aprovada de novo (mudança simples não altera a spec: PR-17).
- **PR-04** Nada de commit antes do teste manual do Diego e do "pode commitar". Nada de merge ou push antes do "pode finalizar".
- **PR-05** Mudança de ideia do Diego vira decisão nova (`D-x`) na spec, sem apagar o histórico.

## Specs e documentação

- **PR-06** Specs sempre no modelo `04-development-spec-system-design-template.md` (Variant A), com todas as seções na ordem; seção que não se aplica fica "n/a — motivo".
- **PR-07** Requisitos com critérios Dado / Quando / Então com valores reais.
- **PR-08** Cada WORK tem pasta `docs/specs/WORK-XX-assunto/` com plano, spec, tarefas, validações e evidências.
- **PR-09** A coleção de API (ex.: Postman) é atualizada a cada endpoint novo ou alterado.

## Git

- **PR-10** Branch por WORK a partir da principal: `feature/work-XX-assunto` ou `fix/work-XX-assunto`.
  - *Modo demanda:* uma branch por demanda, com o mesmo nome em todos os projetos dela (`feature/<ID>-assunto`), criada da principal atualizada e enviada ao GitHub a cada fase. Os commits citam a fase: `feat(<ID>.Fn): …`.
- **PR-11** Commits separados por área (backend, frontend, docs), mensagem `feat|fix|docs(WORK-XX): …` e linha de coautoria.
- **PR-12** Merge `--no-ff` na principal; nunca `push --force`, `reset --hard` ou apagar a principal.
  - *Modo demanda:* um único FINALIZAR, depois da última fase: merge `--no-ff` e push em cada projeto, apagando a branch no local e no remoto, cada passo registrado (`finalizacao registrar`). No `works` nunca `stash`, `reset --hard`, `clean` nem `checkout`/`restore` amplos.
- **PR-13** Nunca versionar dado pessoal (planilhas, extratos), `.env`, chaves ou senhas.

## Testes

- **PR-14** Teste antes do código (TDD). Todo teste precisa poder falhar se a regra quebrar.
- **PR-15** Proibido teste banal: asserção trivial, só getter/setter, só "não lançou exceção", mock da regra testada.
- **PR-16** Teste manual com dados reais antes do commit; usuário de teste para API e tela, apagado no fim.

## Agilidade (0.8.0)

- **PR-17** Mudança simples (texto, cor, tamanho, posição, ícone ou layout sem regra de negócio nova nem dado novo) não mexe na spec e não passa por revisores. Ela vira uma linha no `decisoes.md` da WORK (`sdd.mjs decisao`; depois da validação, `sdd.mjs ajuste-leve`) e entra na spec no fechamento.
- **PR-18** WORK que mexe em tela tem protótipo navegável (`<pasta>/prototipo.html`, um arquivo só, sem internet) aprovado pelo Diego antes da spec (portão PROTÓTIPO).
  - *Modo demanda:* protótipo opcional, sem portão próprio; a tela é aprovada com a spec.
- **PR-19** Testes no jeito do QA: durante a tarefa, só os testes dela; antes do teste do Diego, os testes ligados ao que mudou mais a fumaça do projeto (`sdd.mjs checar`). A suíte inteira (`checar --completo`) roda só quando o Diego pedir. Teste instável (falha e passa na repetição) fica no relatório e vira tarefa de correção.

# Perfil: java-spring

Padrão de backend do Diego, tirado do projeto `financial` (Java 21 + Spring Boot 4). Os revisores citam o id (ex.: `JS-07`).

## Arquitetura

- **JS-01** Pacotes por camada: `controller · service · repository · model (+ enums) · dto · mapper · exception · config · integration`.
- **JS-02** Controller "burro": recebe DTO, chama o service, devolve DTO. **Toda regra de negócio fica no service.**
- **JS-03** Entity nunca sai do service. DTOs de entrada e saída são `record`; conversão com **MapStruct**. Lombok nas entidades.
- **JS-04** Integração externa (ex.: cotações) isolada em `integration/`, com cache (Redis) e falha tratada sem derrubar a tela.
- **JS-05** Funcionalidade nova arriscada nasce atrás de flag (`@ConditionalOnProperty`).
- **JS-06** Em sistema modular (ERP): um módulo nunca lê tabela de outro; conversa pela interface pública do outro módulo; teste de arquitetura (Spring Modulith ou ArchUnit) garante.

## Dados

- **JS-07** Toda tabela de domínio tem `user_id`; o `user_id` vem **sempre** do contexto de segurança, **nunca** do payload, e toda consulta filtra por ele.
- **JS-08** Soft-delete: nada de DELETE físico de dado de negócio (`active=false` ou status).
- **JS-09** Entidade base com `id` UUID, `created_date` e `updated_date` em `TIMESTAMP WITH TIME ZONE`.
- **JS-10** Dinheiro em `NUMERIC(12,2)` e `BigDecimal`, arredondamento `HALF_UP` com escala 2; nunca `double`.
- **JS-11** Datas de negócio em `America/Sao_Paulo`; comparação de dia usa `LocalDate` na zona, não UTC.
- **JS-12** Schema: `ddl-auto=update` no `financial`; **Flyway** em projetos novos (ERP), um schema por módulo.

## API e erros

- **JS-13** Validação na entrada com `@Valid` + anotações Jakarta no DTO, mensagens em português.
- **JS-14** Regra de negócio violada → exceção própria; um `@RestControllerAdvice` traduz para o payload padrão `{timestamp, status, code, message, fieldErrors}`.
- **JS-15** Erro previsível nunca vira 500: 400 (entrada), 404 (não encontrado ou de outro usuário), 409 (conflito), 422 (regra), 503 (dependência fora).
- **JS-16** Autenticação: JWT em cookie `HttpOnly` + proteção CSRF (lib `security`), senha com BCrypt.

## Código e testes

- **JS-17** Sem comentário óbvio; comentário só para o "porquê" de algo não óbvio. Nomes dizem o que a coisa faz.
- **JS-18** Build com `./mvnw`; testes com JUnit 5 + Mockito + AssertJ; `isEqualByComparingTo` para `BigDecimal`.
- **JS-19** Teste de service com repositório mockado e `SecurityContext` preenchido com o usuário de teste; isolamento entre usuários testado.

# Perfil: react-ts

Padrão de frontend do Diego, tirado do `financial-front` (React + Vite + TypeScript + Tailwind). Os revisores citam o id (ex.: `RT-05`).

## Estrutura

- **RT-01** Pastas: `pages · components/ui · services · types · hooks · contexts · guards · utils`.
- **RT-02** Um **service por recurso** sobre um cliente `axios` único; os tipos em `types/` espelham os DTOs do backend.
- **RT-03** Em sistema modular (ERP): uma pasta por módulo (`src/modules/<modulo>/`), carregada sob demanda.

## Componentes e estado

- **RT-04** Reutilize os componentes de UI do projeto (`Button`, `Input`, `Select`, `CurrencyInput`, `Modal`, `ConfirmModal`, `Table`, `KpiCard`, `SectionTitle`, `PageHeader`) antes de criar outro.
- **RT-05** Modal montado só quando abre; sem `setState` síncrono dentro de `useEffect` (regra do lint `react-hooks/set-state-in-effect`).
- **RT-06** Erro da API mostrado com `extractApiError` + toast; nunca engolido.
- **RT-07** Dinheiro e data formatados pelos utilitários únicos (`formatCurrency`, `formatDate`); sem formatação ad hoc.
- **RT-08** Rotas protegidas por guard; logout por inatividade.

## Visual

- **RT-09** Tailwind com os tons de cada área (tom da página, cores de status); consistência entre telas.
- **RT-10** Valores sensíveis respeitam o "olhinho" (esconder valores).
- **RT-11** Animações respeitam "reduzir movimento" (`motion-safe`).
- **RT-12** Gráficos com Recharts, rótulos e tooltips formatados em pt-BR.

## Qualidade

- **RT-13** `tsc` sem erro; ESLint sem erro **novo** (o projeto pode ter erros antigos conhecidos, controlados por `limiteErros`).
- **RT-14** Texto de interface em português, do ponto de vista do usuário.
