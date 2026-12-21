import { AxiosError, AxiosHeaders, type InternalAxiosRequestConfig } from 'axios'
import { api, EVENTO_SEM_PERMISSAO, EVENTO_SESSAO_EXPIRADA } from '../services/api'

/** Resposta de erro da access-api sem rede: o adapter do axios devolve o status e o código. */
function respondendo(status: number, code: string) {
  return async (config: InternalAxiosRequestConfig) => {
    throw new AxiosError('erro', String(status), config, null, {
      status, statusText: '', headers: {}, config: { ...config, headers: new AxiosHeaders() }, data: { code, message: 'x' },
    })
  }
}

describe('REQ-17 cliente da API avisa o painel', () => {
  it('403 SEM_PERMISSAO dispara o evento de menus; o 403 de CSRF não', async () => {
    const ouvinte = vi.fn()
    window.addEventListener(EVENTO_SEM_PERMISSAO, ouvinte)

    await expect(api.get('/alunos', { adapter: respondendo(403, 'SEM_PERMISSAO') })).rejects.toBeInstanceOf(AxiosError)
    await expect(api.get('/alunos', { adapter: respondendo(403, 'CSRF_INVALIDO') })).rejects.toBeInstanceOf(AxiosError)

    window.removeEventListener(EVENTO_SEM_PERMISSAO, ouvinte)
    expect(ouvinte).toHaveBeenCalledOnce()
  })

  it('401 fora do login dispara a sessão expirada', async () => {
    const ouvinte = vi.fn()
    window.addEventListener(EVENTO_SESSAO_EXPIRADA, ouvinte)

    await expect(api.get('/menus', { adapter: respondendo(401, 'NAO_AUTENTICADO') })).rejects.toBeInstanceOf(AxiosError)

    window.removeEventListener(EVENTO_SESSAO_EXPIRADA, ouvinte)
    expect(ouvinte).toHaveBeenCalledOnce()
  })
})
