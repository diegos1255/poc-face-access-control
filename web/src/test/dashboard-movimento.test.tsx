import { screen } from '@testing-library/react'
import { cloneElement, type ReactElement } from 'react'
import * as dashboard from '../services/dashboard'
import { ADMIN, logadoComo, MENU_DASHBOARD, renderizar } from './apoio'

vi.mock('../services/auth')
vi.mock('../services/dashboard')

/** A animação de cada gráfico do Recharts, como a tela pediu. */
const animacoes: unknown[] = []

vi.mock('recharts', async (original) => {
  const real = await original<typeof import('recharts')>()
  return {
    ...real,
    Pie: (props: { isAnimationActive?: boolean }) => { animacoes.push(props.isAnimationActive); return null },
    Bar: (props: { isAnimationActive?: boolean }) => { animacoes.push(props.isAnimationActive); return null },
    // o jsdom não mede o contêiner: o gráfico de barras recebe um tamanho fixo
    ResponsiveContainer: ({ children }: { children: ReactElement<{ width?: number; height?: number }> }) =>
      cloneElement(children, { width: 600, height: 256 }),
  }
})

function reduzirMovimento(ligado: boolean) {
  vi.stubGlobal('matchMedia', (consulta: string) => ({
    matches: ligado && consulta === '(prefers-reduced-motion: reduce)',
    media: consulta, addEventListener: () => {}, removeEventListener: () => {},
  }))
}

describe('REQ-19 dashboard e "reduzir movimento" (RT-11)', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    animacoes.length = 0
    logadoComo(ADMIN, [MENU_DASHBOARD])
    vi.mocked(dashboard.obterDashboard).mockResolvedValue({
      alunosPorSituacao: { ATIVO: 3, INADIMPLENTE: 1, INATIVO: 1 },
      biometria: { CADASTRADA: 2, PENDENTE: 3 },
      acessosHoje: { liberados: 1, negados: 0 },
      negadosHojePorMotivo: [],
      acessosUltimos7Dias: [{ data: '2026-12-21', liberados: 1, negados: 0 }],
    })
  })

  afterEach(() => vi.unstubAllGlobals())

  it('com "reduzir movimento" os gráficos ficam sem animação', async () => {
    reduzirMovimento(true)
    renderizar('/dashboard')
    await screen.findByRole('group', { name: 'Alunos' })
    expect(animacoes.length).toBeGreaterThanOrEqual(4)
    expect(animacoes.every((a) => a === false)).toBe(true)
  })

  it('sem a preferência, os gráficos animam', async () => {
    reduzirMovimento(false)
    renderizar('/dashboard')
    await screen.findByRole('group', { name: 'Alunos' })
    expect(animacoes.length).toBeGreaterThanOrEqual(4)
    expect(animacoes.every((a) => a === true)).toBe(true)
  })
})
