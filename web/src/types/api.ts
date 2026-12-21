/** Erro padrão da access-api (JS-14). */
export interface ApiErro {
  timestamp: string
  status: number
  code: string
  message: string
  fieldErrors: { field: string; message: string }[]
  /** Só no 409 ROSTO_DE_OUTRO_ALUNO (REQ-16). */
  outroAlunoId?: string
}

export interface Pagina<T> {
  itens: T[]
  pagina: number
  tamanho: number
  totalItens: number
  totalPaginas: number
}
