# Glossário — Sistema da Academia

> Termos do domínio, uma linha cada.

- **Aluno:** pessoa matriculada na academia, com situação `ATIVO`, `INADIMPLENTE`, `INATIVO` ou `EXCLUIDO`.
- **Usuário do painel:** pessoa da academia que entra no painel web (`ADMIN` ou `RECEPCAO`); não é aluno.
- **Catraca:** ponto de passagem; na POC é a janela "Catraca" do face-service e um log de "abrir".
- **Passagem / acesso:** cada tentativa de entrar pela catraca, com resultado `LIBERADO` ou `NEGADO` e um motivo.
- **Vetor do rosto (embedding):** 128 números que o SFace gera a partir do rosto; é o que se compara, nunca a foto.
- **Semelhança:** semelhança do cosseno entre dois vetores (0 a 1); acima do limiar, é a mesma pessoa.
- **Limiar de semelhança:** valor mínimo de semelhança para identificar um aluno, escolhido pela medição da F4.
- **1:N (identificação):** comparar o rosto com todos os cadastrados para descobrir quem é.
- **Vivacidade (liveness):** checagem de que há uma pessoa real na frente da câmera, e não foto, tela ou vídeo.
- **Fraude:** tentativa com foto, tela ou vídeo; vira o motivo `FRAUDE`.
- **Amostra:** uma captura do rosto aprovada na checagem de qualidade durante o cadastro (alvo de 5, mínimo 3).
- **Consentimento:** aceite específico do aluno para o uso da biometria, com a versão do termo (LGPD art. 11).
- **Revogação:** o aluno retira o consentimento; os vetores dele são apagados.
- **Pendência de biometria:** apagar vetores que ficou para depois porque o face-service não respondeu.
