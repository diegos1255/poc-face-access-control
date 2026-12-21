import axios from 'axios'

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

/** Rotas em que o 401 faz parte do fluxo (senha errada) e não deve derrubar a tela. */
const ROTAS_DE_ENTRADA = ['/auth/login', '/auth/primeiro-acesso', '/auth/logout']

api.interceptors.response.use(undefined, (erro) => {
  const url: string = erro?.config?.url ?? ''
  if (erro?.response?.status === 401 && !ROTAS_DE_ENTRADA.includes(url)) {
    window.dispatchEvent(new Event(EVENTO_SESSAO_EXPIRADA))
  }
  return Promise.reject(erro)
})
