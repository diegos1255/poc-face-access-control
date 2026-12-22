# Relatório da POC — controle de acesso facial (ACAD-01)

> Situação: **parcial**. As medições de reconhecimento (F4) e de fraude (F5) foram adiadas pelo Diego para depois da POC funcional; os campos marcados como *pendente* são preenchidos quando elas forem feitas.

## 1. O que a POC entrega

- Cadastro de alunos no painel, com CPF, telefone e e-mail cifrados (AES-256-GCM) e CPF buscável por HMAC.
- Consentimento da biometria com versão do termo, revogação (apaga o rosto) e novo aceite.
- Cadastro do rosto pelo painel: 5 amostras pela janela da catraca; só o vetor de 128 números vai para o banco, cifrado; nenhuma imagem é gravada.
- Um rosto em um cadastro só: o cadastro recusa o rosto que já reconhece outro aluno (mesmo limiar do 1:N) e mostra o link para ele.
- Permissões do painel por perfil, vindas do banco (perfil, menu e perfil_menu): a API recusa com 403 a rota cujo menu o perfil não tem, conferindo a cada pedido; o painel monta o menu a partir da API e nenhuma URL leva o id do aluno.
- Dashboard como tela inicial: cartões, roscas por situação e por biometria, passagens dos últimos 7 dias e motivos de negação de hoje, só com contagens (nenhum dado pessoal sai da API).
- Catraca: detecção (YuNet), vivacidade (MiniFASNetV2, 3 quadros reais seguidos), reconhecimento 1:N (SFace, limiar 0,363) e decisão da access-api pela situação do aluno (falha fechada).
- Histórico de passagens (tela Acessos) e exclusão do aluno pela LGPD, com nova tentativa automática para apagar os vetores quando o face-service estiver fora.

## 2. Números

| Item | Valor |
|---|---|
| Limiar de semelhança | 0,363 (do `.env`, `LIMIAR_SEMELHANCA`) |
| Falsa aceitação / falsa rejeição | *pendente (medição da F4)* |
| Fraude barrada por tipo (foto impressa, foto no celular, vídeo) | *pendente (medição da F5)* |
| Tempo médio e percentil 95, do rosto na câmera à faixa | *pendente (medição da F4; o log da catraca já grava `tempo_ms`)* |

## 3. Principais limites

1. **Vivacidade com uma câmera comum**: o MiniFASNetV2 barra parte das fotos e telas, mas não todas (R-1); terminal com câmera infravermelha ou 3D resolve melhor.
2. **Um computador só**: face-service, banco e painel no mesmo Windows, portas só em 127.0.0.1, sem HTTPS (PJ-07).
3. **1:N em memória**: todos os vetores carregados no face-service; bom para centenas de alunos, não para dezenas de milhares sem índice.

## 4. Recomendação

*Pendente das medições.* Critério combinado: se a fraude por foto no celular passar em mais de 1 a cada 5 tentativas mesmo com o limiar de vivacidade ajustado, a recomendação é um **terminal pronto** com câmera de profundidade integrado pela mesma access-api (que já decide pela situação do aluno); senão, **motor próprio** com câmera melhor.

## 5. Roteiro da apresentação (10 minutos)

1. `docker compose up -d --build` e `cd face-service && .venv/Scripts/python -m face_service api`.
2. Painel em <http://127.0.0.1:3020>: entrar, cadastrar um aluno com consentimento.
3. Cadastrar o rosto pelo painel e passar: "LIBERADO — <primeiro nome>".
4. Um colega não cadastrado passa: "NEGADO — desconhecido".
5. Mostrar a foto do apresentador no celular 5 vezes e anotar quantas deram "NEGADO — foto ou tela detectada": __ de 5.
6. Mudar o aluno para Inadimplente e passar: "NEGADO — mensalidade em atraso". Voltar para Ativo.
7. Tela **Acessos**: as passagens acima, sem nome de quem não é aluno.
8. Excluir o aluno: o nome vira "EXCLUÍDO", a catraca passa a negar e o histórico fica só com o código.
