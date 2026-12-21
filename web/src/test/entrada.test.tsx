import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import * as alunos from '../services/alunos'
import * as auth from '../services/auth'
import { MUITAS_TENTATIVAS } from '../utils/apiError'
import { ADMIN, erroDaApi, MENU_ACESSOS, MENU_ALUNOS, MENU_USUARIOS, renderizar } from './apoio'

vi.mock('../services/auth')
vi.mock('../services/alunos')

describe('REQ-10 primeiro acesso e login', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    vi.mocked(alunos.listarAlunos).mockResolvedValue({ itens: [], pagina: 0, tamanho: 20, totalItens: 0, totalPaginas: 0 })
  })

  it('primeiro acesso cria o ADMIN, entra com ele e abre Alunos', async () => {
    vi.mocked(auth.estado).mockResolvedValue({ primeiroAcesso: true, usuario: null })
    vi.mocked(auth.criarPrimeiroAdmin).mockResolvedValue()
    vi.mocked(auth.entrar).mockResolvedValue(ADMIN)
    vi.mocked(auth.menus).mockResolvedValue([MENU_ALUNOS, MENU_ACESSOS, MENU_USUARIOS])
    renderizar('/primeiro-acesso')

    await userEvent.type(await screen.findByLabelText('Nome'), 'Diego')
    await userEvent.type(screen.getByLabelText('E-mail'), 'diego@academia.local')
    await userEvent.type(screen.getByLabelText('Senha'), 'Senha12345')
    await userEvent.type(screen.getByLabelText('Confirme a senha'), 'Senha12345')
    await userEvent.click(screen.getByRole('button', { name: 'Criar administrador e entrar' }))

    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(auth.criarPrimeiroAdmin).toHaveBeenCalledWith({ nome: 'Diego', email: 'diego@academia.local', senha: 'Senha12345' })
    expect(auth.entrar).toHaveBeenCalledWith({ email: 'diego@academia.local', senha: 'Senha12345' })
  })

  it('confirmação diferente não envia', async () => {
    vi.mocked(auth.estado).mockResolvedValue({ primeiroAcesso: true, usuario: null })
    renderizar('/primeiro-acesso')

    await userEvent.type(await screen.findByLabelText('Senha'), 'Senha12345')
    await userEvent.type(screen.getByLabelText('Confirme a senha'), 'Senha99999')
    await userEvent.click(screen.getByRole('button', { name: 'Criar administrador e entrar' }))

    expect(await screen.findByText('As senhas não conferem.')).toBeInTheDocument()
    expect(auth.criarPrimeiroAdmin).not.toHaveBeenCalled()
  })

  it('com usuários já criados, /primeiro-acesso vai para o login', async () => {
    vi.mocked(auth.estado).mockResolvedValue({ primeiroAcesso: false, usuario: null })

    renderizar('/primeiro-acesso')

    expect(await screen.findByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
  })

  it('senha errada mostra a mensagem da API e continua no login', async () => {
    vi.mocked(auth.estado).mockResolvedValue({ primeiroAcesso: false, usuario: null })
    vi.mocked(auth.entrar).mockRejectedValue(erroDaApi(401, 'CREDENCIAIS_INVALIDAS', 'e-mail ou senha inválidos'))
    renderizar('/login')

    await userEvent.type(await screen.findByLabelText('E-mail'), 'diego@academia.local')
    await userEvent.type(screen.getByLabelText('Senha'), 'Errada12345')
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('e-mail ou senha inválidos')
    expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
  })

  it('login com 429 mostra "Muitas tentativas. Tente de novo em 15 minutos."', async () => {
    vi.mocked(auth.estado).mockResolvedValue({ primeiroAcesso: false, usuario: null })
    vi.mocked(auth.entrar).mockRejectedValue(erroDaApi(429, 'MUITAS_TENTATIVAS', 'muitas tentativas de login'))
    renderizar('/login')

    await userEvent.type(await screen.findByLabelText('E-mail'), 'diego@academia.local')
    await userEvent.type(screen.getByLabelText('Senha'), 'Senha12345')
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(MUITAS_TENTATIVAS)
  })
})
