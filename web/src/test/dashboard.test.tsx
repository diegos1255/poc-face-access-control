import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import * as alunos from '../services/alunos'
import * as dashboard from '../services/dashboard'
import type { Dashboard } from '../types/dashboard'
import { ADMIN, erroDaApi, logadoComo, MENU_ACESSOS, MENU_ALUNOS, MENU_DASHBOARD, MENU_USUARIOS, RECEPCAO, renderizar } from './apoio'

vi.mock('../services/auth')
vi.mock('../services/dashboard')
vi.mock('../services/alunos')

const SETE_DIAS_VAZIOS = ['15', '16', '17', '18', '19', '20', '21']
  .map((d) => ({ data: `2026-12-${d}`, liberados: 0, negados: 0 }))

function dados(parcial: Partial<Dashboard> = {}): Dashboard {
  return {
    alunosPorSituacao: { ATIVO: 3, INADIMPLENTE: 1, INATIVO: 1 },
    biometria: { CADASTRADA: 2, PENDENTE: 3 },
    acessosHoje: { liberados: 10, negados: 4 },
    negadosHojePorMotivo: [{ motivo: 'DESCONHECIDO', quantidade: 3 }, { motivo: 'INADIMPLENTE', quantidade: 1 }],
    acessosUltimos7Dias: SETE_DIAS_VAZIOS.map((d, i) => (i === 6 ? { ...d, liberados: 10, negados: 4 } : d)),
    ...parcial,
  }
}

const VAZIO = dados({
  alunosPorSituacao: { ATIVO: 0, INADIMPLENTE: 0, INATIVO: 0 },
  biometria: { CADASTRADA: 0, PENDENTE: 0 },
  acessosHoje: { liberados: 0, negados: 0 },
  negadosHojePorMotivo: [],
  acessosUltimos7Dias: SETE_DIAS_VAZIOS,
})

function cartao(titulo: string) {
  return screen.getByRole('group', { name: titulo })
}

/** O texto exato do cartão: o título e o número, nada mais. */
function numeroDo(titulo: string) {
  return cartao(titulo).textContent?.replace(titulo, '')
}

describe('REQ-19 dashboard', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    logadoComo(ADMIN, [MENU_DASHBOARD, MENU_ALUNOS, MENU_ACESSOS, MENU_USUARIOS])
  })

  it('depois de entrar abre /dashboard, primeiro item do topo', async () => {
    vi.mocked(dashboard.obterDashboard).mockResolvedValue(dados())

    renderizar('/')

    await screen.findByRole('heading', { name: 'Dashboard' })
    expect(screen.getByTestId('endereco')).toHaveTextContent('/dashboard')
    const telas = within(screen.getByRole('list', { name: 'Telas' })).getAllByRole('link').map((l) => l.textContent)
    expect(telas).toEqual(['Dashboard', 'Alunos', 'Acessos', 'Usuários'])
  })

  it('recepção sem o menu Dashboard abre /alunos, o primeiro menu dela', async () => {
    logadoComo(RECEPCAO, [MENU_ALUNOS, MENU_ACESSOS])
    vi.mocked(alunos.listarAlunos).mockResolvedValue({ itens: [], pagina: 0, tamanho: 20, totalItens: 0, totalPaginas: 0 })
    renderizar('/')
    expect(await screen.findByRole('heading', { name: 'Alunos' })).toBeInTheDocument()
    expect(screen.getByTestId('endereco').textContent).toBe('/alunos')
    expect(dashboard.obterDashboard).not.toHaveBeenCalled()
  })

  it('primeira carga: esqueleto, sem nenhum número', async () => {
    vi.mocked(dashboard.obterDashboard).mockImplementation(() => new Promise(() => {}))
    renderizar('/dashboard')
    expect(await screen.findByRole('status', { name: 'Carregando o dashboard' })).toHaveAttribute('aria-busy', 'true')
    expect(screen.queryByRole('group', { name: 'Alunos' })).toBeNull()
  })

  it('mostra os cartões, o total no centro da rosca e a legenda com número e percentual', async () => {
    vi.mocked(dashboard.obterDashboard).mockResolvedValue(dados())

    renderizar('/dashboard')

    await screen.findByRole('group', { name: 'Alunos' })
    expect(numeroDo('Alunos')).toBe('5')
    expect(numeroDo('Ativos')).toBe('3')
    expect(numeroDo('Liberados hoje')).toBe('10')
    expect(numeroDo('Negados hoje')).toBe('4')
    const situacao = screen.getByRole('region', { name: 'Alunos por situação' })
    expect(within(situacao).getByTestId('total-da-rosca')).toHaveTextContent('5')
    const legenda = within(situacao).getAllByRole('listitem').map((i) => i.textContent)
    expect(legenda).toEqual(['Ativos 3 (60%)', 'Inadimplentes 1 (20%)', 'Inativos 1 (20%)'])
  })

  it('percentuais inteiros arredondados: 1/1/1 dá 33% e 2 de 3 dá 67%', async () => {
    vi.mocked(dashboard.obterDashboard).mockResolvedValue(dados({
      alunosPorSituacao: { ATIVO: 1, INADIMPLENTE: 1, INATIVO: 1 },
      biometria: { CADASTRADA: 2, PENDENTE: 1 },
    }))

    renderizar('/dashboard')

    const situacao = await screen.findByRole('region', { name: 'Alunos por situação' })
    expect(within(situacao).getAllByRole('listitem').map((i) => i.textContent))
      .toEqual(['Ativos 1 (33%)', 'Inadimplentes 1 (33%)', 'Inativos 1 (33%)'])
    const biometria = screen.getByRole('region', { name: 'Biometria' })
    expect(within(biometria).getAllByRole('listitem').map((i) => i.textContent))
      .toEqual(['Cadastradas 2 (67%)', 'Pendentes 1 (33%)'])
  })

  it('meio para cima: 1 de 8 dá 13% e 7 de 8 dá 88%', async () => {
    vi.mocked(dashboard.obterDashboard).mockResolvedValue(dados({ biometria: { CADASTRADA: 1, PENDENTE: 7 } }))

    renderizar('/dashboard')

    const biometria = await screen.findByRole('region', { name: 'Biometria' })
    expect(within(biometria).getAllByRole('listitem').map((i) => i.textContent))
      .toEqual(['Cadastradas 1 (13%)', 'Pendentes 7 (88%)'])
  })

  it('sem dados: roscas sem percentual, cartões com 0 e as mensagens de vazio', async () => {
    vi.mocked(dashboard.obterDashboard).mockResolvedValue(VAZIO)

    renderizar('/dashboard')

    expect(await screen.findAllByText('Nenhum aluno cadastrado')).toHaveLength(2)
    expect(screen.queryByText(/%/)).toBeNull()
    expect(['Alunos', 'Ativos', 'Liberados hoje', 'Negados hoje'].map(numeroDo)).toEqual(['0', '0', '0', '0'])
    expect(screen.getByText('Nenhuma passagem nos últimos 7 dias')).toBeInTheDocument()
    expect(screen.getByText('Nenhuma passagem negada hoje')).toBeInTheDocument()
  })

  it('erro na primeira carga: aviso, "Tentar de novo" e nenhum número 0', async () => {
    vi.mocked(dashboard.obterDashboard)
      .mockRejectedValueOnce(erroDaApi(503, 'INDISPONIVEL', 'Serviço indisponível.'))
      .mockResolvedValueOnce(dados())

    renderizar('/dashboard')

    expect(await screen.findByText('Não foi possível carregar o dashboard.')).toBeInTheDocument()
    expect(screen.getByText('Serviço indisponível.')).toBeInTheDocument()
    expect(screen.queryByRole('group', { name: 'Alunos' })).toBeNull()

    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    await screen.findByRole('group', { name: 'Alunos' })
    expect(numeroDo('Alunos')).toBe('5')
  })

  it('"Atualizar" busca de novo; com erro mantém os números anteriores', async () => {
    let resolver: (d: Dashboard) => void = () => {}
    vi.mocked(dashboard.obterDashboard)
      .mockResolvedValueOnce(dados())
      .mockImplementationOnce(() => new Promise((r) => { resolver = r }))
      .mockRejectedValueOnce(erroDaApi(500, 'ERRO', 'Erro inesperado.'))

    renderizar('/dashboard')
    await screen.findByRole('group', { name: 'Alunos' })

    await userEvent.click(screen.getByRole('button', { name: 'Atualizar' }))
    expect(screen.getByRole('button', { name: 'Aguarde…' })).toBeDisabled()
    resolver(dados({ acessosHoje: { liberados: 11, negados: 4 } }))
    await screen.findByRole('button', { name: 'Atualizar' })
    expect(numeroDo('Liberados hoje')).toBe('11')

    await userEvent.click(await screen.findByRole('button', { name: 'Atualizar' }))
    expect(await screen.findByText('Erro inesperado.')).toBeInTheDocument()
    expect(numeroDo('Liberados hoje')).toBe('11')
    expect(dashboard.obterDashboard).toHaveBeenCalledTimes(3)
  })

  it('motivos com os mesmos textos da tela Acessos, nunca o código', async () => {
    vi.mocked(dashboard.obterDashboard).mockResolvedValue(dados({
      negadosHojePorMotivo: [
        { motivo: 'DESCONHECIDO', quantidade: 7 }, { motivo: 'EXCLUIDO', quantidade: 6 }, { motivo: 'FRAUDE', quantidade: 5 },
        { motivo: 'INADIMPLENTE', quantidade: 4 }, { motivo: 'INATIVO', quantidade: 3 },
        { motivo: 'SEM_BIOMETRIA', quantidade: 2 }, { motivo: 'SEM_CONSENTIMENTO', quantidade: 1 },
      ],
    }))

    renderizar('/dashboard')

    const motivos = await screen.findByRole('region', { name: 'Motivos de negação hoje' })
    expect(within(motivos).getAllByRole('listitem').map((i) => i.textContent)).toEqual([
      'desconhecido7', 'aluno excluído6', 'foto ou tela detectada5', 'mensalidade em atraso4', 'aluno inativo3',
      'biometria não cadastrada2', 'sem consentimento1',
    ])
  })

  it('cada gráfico tem o resumo para leitor de tela, com singular e plural', async () => {
    vi.mocked(dashboard.obterDashboard).mockResolvedValue(dados({
      negadosHojePorMotivo: [{ motivo: 'DESCONHECIDO', quantidade: 3 }, { motivo: 'FRAUDE', quantidade: 1 },
        { motivo: 'INADIMPLENTE', quantidade: 1 }],
      acessosUltimos7Dias: SETE_DIAS_VAZIOS.map((d, i) => (i === 6 ? { ...d, liberados: 1, negados: 4 } : d)),
    }))

    renderizar('/dashboard')

    expect(await screen.findByRole('img', { name: 'Alunos por situação: 3 ativos, 1 inadimplente, 1 inativo' }))
      .toBeInTheDocument()
    expect(screen.getByRole('img', { name: 'Biometria: 2 cadastradas, 3 pendentes' })).toBeInTheDocument()
    expect(screen.getByRole('img', {
      name: 'Acessos nos últimos 7 dias: 15/12, 0 liberados e 0 negados; 16/12, 0 liberados e 0 negados; '
        + '17/12, 0 liberados e 0 negados; 18/12, 0 liberados e 0 negados; 19/12, 0 liberados e 0 negados; '
        + '20/12, 0 liberados e 0 negados; 21/12, 1 liberado e 4 negados',
    })).toBeInTheDocument()
    expect(screen.getByRole('list', {
      name: 'Motivos de negação hoje: desconhecido 3, foto ou tela detectada 1, mensalidade em atraso 1',
    })).toBeInTheDocument()
  })
})
