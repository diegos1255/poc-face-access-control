import axios from 'axios'
import { CODIGO_SEM_PERMISSAO } from '../utils/apiError'

/**
 * Cliente único da API (RT-02). A sessão vai no cookie HttpOnly ACAD_SESSAO; o axios copia o cookie
 * XSRF-TOKEN para o cabeçalho X-XSRF-TOKEN (CSRF).
 */
export const api = axios.create({
  baseURL: '/api',
  withCredentials: true,
  xsrfCookieName: 'XSRF-TOKEN',
  xsrfHeaderName: 'X-XSRF-TOKEN',
})

export const EVENTO_SESSAO_EXPIRADA = 'academia:sessao-expirada'
/** O perfil perdeu o menu da chamada (REQ-17): o painel recarrega os menus e volta para a rota padrão. */
export const EVENTO_SEM_PERMISSAO = 'academia:sem-permissao'

/** Rotas em que o 401 faz parte do fluxo (senha errada) e não deve derrubar a tela. */
const ROTAS_DE_ENTRADA = ['/auth/login', '/auth/primeiro-acesso', '/auth/logout']

api.interceptors.response.use(undefined, (erro) => {
  const url: string = erro?.config?.url ?? ''
  if (erro?.response?.status === 401 && !ROTAS_DE_ENTRADA.includes(url)) {
    window.dispatchEvent(new Event(EVENTO_SESSAO_EXPIRADA))
  }
  if (erro?.response?.status === 403 && erro.response.data?.code === CODIGO_SEM_PERMISSAO) {
    window.dispatchEvent(new Event(EVENTO_SEM_PERMISSAO))
  }
  return Promise.reject(erro)
})
