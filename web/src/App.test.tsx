import { screen } from '@testing-library/react'
import * as auth from './services/auth'
import { renderizar } from './test/apoio'

vi.mock('./services/auth')

/** Fumaça: sem sessão o painel leva ao login; sem nenhum usuário, ao primeiro acesso. */
describe('App', () => {
  beforeEach(() => vi.resetAllMocks())

  it('sem sessão, / vai para o login', async () => {
    vi.mocked(auth.estado).mockResolvedValue({ primeiroAcesso: false, usuario: null })

    renderizar('/')

    expect(await screen.findByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
  })

  it('sem nenhum usuário, / vai para o primeiro acesso', async () => {
    vi.mocked(auth.estado).mockResolvedValue({ primeiroAcesso: true, usuario: null })

    renderizar('/')

    expect(await screen.findByRole('heading', { name: 'Primeiro acesso' })).toBeInTheDocument()
  })
})
