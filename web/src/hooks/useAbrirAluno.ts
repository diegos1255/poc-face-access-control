import { useCallback } from 'react'
import { useNavigate } from 'react-router'
import { TELAS } from '../utils/menus'
import { useAuth } from './useContextos'

/** Estado da navegação para abrir um aluno: o id vai junto, nunca na URL (REQ-18). */
export function useEstadoDoAluno() {
  const { sessao } = useAuth()
  return useCallback((alunoId: string) => ({ alunoId, sessao }), [sessao])
}

/** Abre o detalhe do aluno em /alunos/detalhe. */
export function useAbrirAluno() {
  const navegar = useNavigate()
  const estado = useEstadoDoAluno()
  return useCallback((alunoId: string) => void navegar(TELAS.detalheAluno, { state: estado(alunoId) }), [navegar, estado])
}
