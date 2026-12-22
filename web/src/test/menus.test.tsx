import { act, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import * as acessos from '../services/acessos'
import * as alunos from '../services/alunos'
import { EVENTO_SEM_PERMISSAO } from '../services/api'
import * as auth from '../services/auth'
import * as usuarios from '../services/usuarios'
import { rotaPermitida } from '../utils/menus'
import { ADMIN, erroDaApi, logadoComo, MENU_ACESSOS, MENU_ALUNOS, MENU_USUARIOS, RECEPCAO, renderizar } from './apoio'

vi.mock('../services/auth')
vi.mock('../services/alunos')
vi.mock('../services/acessos')
vi.mock('../services/usuarios')

const VAZIA = { itens: [], pagina: 0, tamanho: 20, totalItens: 0, totalPaginas: 0 }
const MENU_RELATORIOS = { codigo: 'RELATORIOS', rotulo: 'Relatórios', rota: '/relatorios' }

function telas() {
  return within(screen.getByRole('list', { name: 'Telas' })).queryAllByRole('link').map((l) => l.textContent)
}

describe('REQ-17 menus do perfil vindos da API', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    vi.mocked(alunos.listarAlunos).mockResolvedValue(VAZIA)
    vi.mocked(acessos.listarAcessos).mockResolvedValue([])
    vi.mocked(usuarios.listarUsuarios).mockResolvedValue([])
  })

  it('o menu lateral mostra os menus na ordem da API', async () => {
    logadoComo(ADMIN, [MENU_ALUNOS, MENU_ACESSOS, MENU_USUARIOS])
    renderizar('/alunos')

    await screen.findByText('Nenhum aluno cadastrado')
    expect(telas()).toEqual(['Alunos', 'Acessos', 'Usuários'])
  })

  it('as telas ficam no menu lateral; o topo só tem quem está conectado e o Sair', async () => {
    logadoComo(ADMIN, [MENU_ALUNOS, MENU_ACESSOS, MENU_USUARIOS])
    renderizar('/alunos')

    await screen.findByText('Nenhum aluno cadastrado')
    const lateral = screen.getByRole('complementary')
    expect(within(lateral).getByRole('list', { name: 'Telas' })).toBeInTheDocument()
    const topo = screen.getByRole('group', { name: 'Conta' })
    expect(within(topo).queryByRole('link')).not.toBeInTheDocument()
    expect(within(topo).getByText('Conectado como')).toBeInTheDocument()
    expect(within(topo).getByRole('button', { name: 'Sair' })).toBeInTheDocument()
  })

  it('sem o menu Usuários: o menu lateral não tem "Usuários" e /usuarios volta para a rota padrão com "Sem permissão"', async () => {
    logadoComo(RECEPCAO, [MENU_ALUNOS, MENU_ACESSOS])
    renderizar('/usuarios')

    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão')
    expect(telas()).toEqual(['Alunos', 'Acessos'])
    expect(usuarios.listarUsuarios).not.toHaveBeenCalled()
  })

  it('só com Alunos, /acessos pela barra de endereço volta para /alunos com "Sem permissão"', async () => {
    logadoComo(RECEPCAO, [MENU_ALUNOS])
    renderizar('/acessos')

    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão')
    expect(screen.getByTestId('endereco')).toHaveTextContent(/^\/alunos$/)
    expect(telas()).toEqual(['Alunos'])
  })

  it('sem Alunos, o painel abre /acessos (primeiro menu) e /alunos volta para lá', async () => {
    logadoComo(ADMIN, [MENU_ACESSOS, MENU_USUARIOS])
    renderizar('/')

    expect(await screen.findByRole('heading', { name: 'Acessos' })).toBeInTheDocument()
    expect(screen.getByTestId('endereco')).toHaveTextContent(/^\/acessos$/)
  })

  it('sem Alunos, abrir /alunos volta para /acessos com "Sem permissão"', async () => {
    logadoComo(ADMIN, [MENU_ACESSOS, MENU_USUARIOS])
    renderizar('/alunos')

    expect(await screen.findByRole('heading', { name: 'Acessos' })).toBeInTheDocument()
    expect(screen.getByTestId('endereco')).toHaveTextContent(/^\/acessos$/)
    expect(screen.getByRole('alert')).toHaveTextContent('Sem permissão')
    expect(alunos.listarAlunos).not.toHaveBeenCalled()
  })

  it('o topo e a rota padrão seguem a ordem da API, não a das telas', async () => {
    logadoComo(ADMIN, [MENU_USUARIOS, MENU_ACESSOS, MENU_ALUNOS])
    renderizar('/')

    expect(await screen.findByRole('heading', { name: 'Usuários do painel' })).toBeInTheDocument()
    expect(screen.getByTestId('endereco')).toHaveTextContent(/^\/usuarios$/)
    expect(telas()).toEqual(['Usuários', 'Acessos', 'Alunos'])
  })

  it('rota permitida é a do menu ou uma subrota, nunca outro nome com o mesmo começo', () => {
    expect(rotaPermitida([MENU_ALUNOS], '/alunos')).toBe(true)
    expect(rotaPermitida([MENU_ALUNOS], '/alunos/detalhe')).toBe(true)
    expect(rotaPermitida([MENU_ALUNOS], '/alunosx')).toBe(false)
  })

  it('subrotas seguem o menu: /alunos/novo abre com o menu Alunos', async () => {
    vi.mocked(alunos.termoVigente).mockResolvedValue({ versao: 'v1', texto: 'Termo.' })
    logadoComo(RECEPCAO, [MENU_ALUNOS])
    renderizar('/alunos/novo')

    expect(await screen.findByRole('heading', { name: 'Novo aluno' })).toBeInTheDocument()
  })

  it('menu sem tela no painel não aparece no topo e, mesmo na ordem 0, não vira a rota padrão', async () => {
    logadoComo(ADMIN, [MENU_RELATORIOS, MENU_ALUNOS, MENU_ACESSOS])
    renderizar('/')

    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(telas()).toEqual(['Alunos', 'Acessos'])
  })

  it('sem nenhum menu com tela: "Seu perfil não tem acesso a nenhuma tela." com Sair, sem laço', async () => {
    logadoComo(RECEPCAO, [MENU_RELATORIOS])
    renderizar('/alunos')

    expect(await screen.findByText('Seu perfil não tem acesso a nenhuma tela.')).toBeInTheDocument()
    expect(screen.getByTestId('endereco')).toHaveTextContent(/^\/$/)
    const aviso = screen.getByText('Seu perfil não tem acesso a nenhuma tela.').closest('[role="status"]') as HTMLElement
    await userEvent.click(within(aviso).getByRole('button', { name: 'Sair' }))
    expect(await screen.findByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
    expect(auth.sair).toHaveBeenCalledOnce()
  })

  it('lista vazia de menus depois do login também cai na tela sem acesso', async () => {
    vi.mocked(auth.estado).mockResolvedValue({ primeiroAcesso: false, usuario: null })
    vi.mocked(auth.entrar).mockResolvedValue(RECEPCAO)
    vi.mocked(auth.menus).mockResolvedValue([])
    renderizar('/login')

    await userEvent.type(await screen.findByLabelText('E-mail'), 'ana@academia.local')
    await userEvent.type(screen.getByLabelText('Senha'), 'Recepcao123')
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(await screen.findByText('Seu perfil não tem acesso a nenhuma tela.')).toBeInTheDocument()
  })

  it('403 SEM_PERMISSAO numa chamada recarrega os menus, tira "Alunos" do topo e vai para /acessos', async () => {
    logadoComo(RECEPCAO, [MENU_ALUNOS, MENU_ACESSOS])
    renderizar('/alunos')
    await screen.findByText('Nenhum aluno cadastrado')
    vi.mocked(auth.menus).mockResolvedValue([MENU_ACESSOS])
    // o interceptor do axios (services/api.ts) avisa o painel; aqui o service está mockado e faz o mesmo
    vi.mocked(alunos.listarAlunos).mockImplementation(async () => {
      window.dispatchEvent(new Event(EVENTO_SEM_PERMISSAO))
      throw erroDaApi(403, 'SEM_PERMISSAO', 'seu perfil não tem permissão para isso')
    })

    await userEvent.click(screen.getByRole('button', { name: 'Buscar' }))

    expect(await screen.findByRole('heading', { name: 'Acessos' })).toBeInTheDocument()
    expect(telas()).toEqual(['Acessos'])
    expect(screen.getAllByRole('alert').map((a) => a.textContent)).toEqual(['Sem permissão×'])
    expect(auth.menus).toHaveBeenCalledTimes(2)
  })

  it('403 com GET /api/menus fora: avisa o erro e mostra a tela sem acesso, sem ir e voltar', async () => {
    logadoComo(RECEPCAO, [MENU_ALUNOS, MENU_ACESSOS])
    renderizar('/alunos')
    await screen.findByText('Nenhum aluno cadastrado')
    vi.mocked(auth.menus).mockRejectedValue(erroDaApi(500, 'ERRO_INTERNO', 'erro interno'))
    vi.mocked(alunos.listarAlunos).mockImplementation(async () => {
      window.dispatchEvent(new Event(EVENTO_SEM_PERMISSAO))
      throw erroDaApi(403, 'SEM_PERMISSAO', 'seu perfil não tem permissão para isso')
    })

    await userEvent.click(screen.getByRole('button', { name: 'Buscar' }))

    expect(await screen.findByText('Seu perfil não tem acesso a nenhuma tela.')).toBeInTheDocument()
    expect(screen.getByText('erro interno')).toBeInTheDocument()
    expect(alunos.listarAlunos).toHaveBeenCalledTimes(2)
  })

  it('login aceito mas GET /api/menus falhando: encerra a sessão criada e mostra o erro', async () => {
    vi.mocked(auth.estado).mockResolvedValue({ primeiroAcesso: false, usuario: null })
    vi.mocked(auth.entrar).mockResolvedValue(RECEPCAO)
    vi.mocked(auth.sair).mockResolvedValue()
    vi.mocked(auth.menus).mockRejectedValue(erroDaApi(500, 'ERRO_INTERNO', 'erro interno'))
    renderizar('/login')

    await userEvent.type(await screen.findByLabelText('E-mail'), 'ana@academia.local')
    await userEvent.type(screen.getByLabelText('Senha'), 'Recepcao123')
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(await screen.findByText('erro interno')).toBeInTheDocument()
    expect(auth.sair).toHaveBeenCalledOnce()
    expect(screen.getByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
  })

  it('outro 403 (CSRF) aparece como erro da tela e não recarrega os menus', async () => {
    logadoComo(ADMIN)
    renderizar('/alunos')
    await screen.findByText('Nenhum aluno cadastrado')
    vi.mocked(alunos.listarAlunos).mockRejectedValue(erroDaApi(403, 'CSRF_INVALIDO', 'sessão do formulário vencida'))

    await act(async () => {
      await userEvent.click(screen.getByRole('button', { name: 'Buscar' }))
    })

    expect(await screen.findByRole('alert')).toHaveTextContent('sessão do formulário vencida')
    expect(auth.menus).toHaveBeenCalledTimes(1)
  })

  it('o código do painel não tem perfil fixo (palavra ADMIN ou RECEPCAO fora dos testes)', () => {
    const fontes = import.meta.glob(['../**/*.{ts,tsx}', '!../test/**', '!../**/*.test.{ts,tsx}'],
      { query: '?raw', import: 'default', eager: true }) as Record<string, string>

    const comPerfilFixo = Object.entries(fontes).filter(([, texto]) => /\b(ADMIN|RECEPCAO)\b/.test(texto)).map(([nome]) => nome)

    expect(Object.keys(fontes).length).toBeGreaterThan(20)
    expect(comPerfilFixo).toEqual([])
  })
})
