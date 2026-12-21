import type { Pagina } from '../types/api'
import type { Aluno, AlunoDetalhe, Contato, NovoAluno, SituacaoAluno, Termo } from '../types/aluno'
import { api } from './api'

export async function listarAlunos(nome: string, pagina: number): Promise<Pagina<Aluno>> {
  return (await api.get<Pagina<Aluno>>('/alunos', { params: { nome: nome || undefined, pagina } })).data
}

/** CPF no corpo, nunca na URL (PJ-04). */
export async function buscarPorCpf(cpf: string): Promise<Aluno> {
  return (await api.post<Aluno>('/alunos/busca', { cpf })).data
}

export async function criarAluno(dados: NovoAluno): Promise<Aluno> {
  return (await api.post<Aluno>('/alunos', dados)).data
}

export async function detalharAluno(id: string): Promise<AlunoDetalhe> {
  return (await api.get<AlunoDetalhe>(`/alunos/${id}`)).data
}

export async function contatoDoAluno(id: string): Promise<Contato> {
  return (await api.get<Contato>(`/alunos/${id}/contato`)).data
}

export async function alterarSituacao(id: string, situacao: SituacaoAluno): Promise<Aluno> {
  return (await api.patch<Aluno>(`/alunos/${id}/situacao`, { situacao })).data
}

/** Espera o face-service (até 30 s): a janela da catraca entra em "Cadastro". */
export async function cadastrarRosto(id: string, substituir: boolean): Promise<{ amostras: number }> {
  return (await api.post<{ amostras: number }>(`/alunos/${id}/biometria`, null, { params: { substituir } })).data
}

export async function termoVigente(): Promise<Termo> {
  return (await api.get<Termo>('/termo')).data
}

/** 204: tudo apagado; 202: os dados pessoais já sumiram e a biometria será apagada quando o face-service voltar. */
export async function excluirAluno(id: string): Promise<{ pendente: boolean }> {
  const resposta = await api.delete(`/alunos/${id}`)
  return { pendente: resposta.status === 202 }
}

export async function revogarConsentimento(id: string): Promise<void> {
  await api.delete(`/alunos/${id}/consentimento`)
}

export async function registrarConsentimento(id: string, versaoTermo: string): Promise<void> {
  await api.post(`/alunos/${id}/consentimento`, { versaoTermo })
}
