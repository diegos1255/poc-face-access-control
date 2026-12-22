import { useEffect, useState } from 'react'
import { BarrasDeMotivos } from '../components/graficos/BarrasDeMotivos'
import { BarrasPorDia } from '../components/graficos/BarrasPorDia'
import { COR } from '../components/graficos/cores'
import { Rosca } from '../components/graficos/Rosca'
import { Button } from '../components/ui/Button'
import { Card } from '../components/ui/Card'
import { CartaoIndicador } from '../components/ui/CartaoIndicador'
import { PageHeader } from '../components/ui/PageHeader'
import { useToast } from '../hooks/useContextos'
import { obterDashboard } from '../services/dashboard'
import type { Dashboard as Dados } from '../types/dashboard'
import { extractApiError } from '../utils/apiError'
import { resumoDaBiometria, resumoDaSituacao, resumoDosDias, resumoDosMotivos } from '../utils/dashboard'

const BLOCO = 'rounded-2xl bg-purple-50 motion-safe:animate-pulse'

/** Primeira carga: o lugar dos cartões e dos gráficos, sem números (REQ-19). */
function Esqueleto() {
  return (
    <div role="status" aria-busy="true" aria-label="Carregando o dashboard" className="space-y-6">
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        {[0, 1, 2, 3].map((i) => <div key={i} className={`h-24 ${BLOCO}`} />)}
      </div>
      <div className="grid gap-6 md:grid-cols-2">
        {[0, 1].map((i) => <div key={i} className={`h-64 ${BLOCO}`} />)}
      </div>
      <div className="grid gap-6 lg:grid-cols-3">
        <div className={`h-72 lg:col-span-2 ${BLOCO}`} />
        <div className={`h-72 ${BLOCO}`} />
      </div>
    </div>
  )
}

/** Erro sem números anteriores: nunca mostra 0 no lugar do que não carregou. */
function ErroDoDashboard({ tentarDeNovo }: { tentarDeNovo: () => void }) {
  return (
    <Card className="text-center">
      <p className="mb-4 text-zinc-700">Não foi possível carregar o dashboard.</p>
      <Button onClick={tentarDeNovo}>Tentar de novo</Button>
    </Card>
  )
}

function PainelComDados({ dados }: { dados: Dados }) {
  const { alunosPorSituacao: s, biometria: b, acessosHoje, acessosUltimos7Dias, negadosHojePorMotivo } = dados
  return (
    <div className="space-y-6">
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        <CartaoIndicador titulo="Alunos" valor={s.ATIVO + s.INADIMPLENTE + s.INATIVO} destaque="text-purple-800" />
        <CartaoIndicador titulo="Ativos" valor={s.ATIVO} />
        <CartaoIndicador titulo="Liberados hoje" valor={acessosHoje.liberados} destaque="text-emerald-700" />
        <CartaoIndicador titulo="Negados hoje" valor={acessosHoje.negados} destaque="text-red-700" />
      </div>
      <div className="grid gap-6 md:grid-cols-2">
        <Rosca titulo="Alunos por situação" resumo={resumoDaSituacao(s)} vazio="Nenhum aluno cadastrado" fatias={[
          { rotulo: 'Ativos', valor: s.ATIVO, cor: COR.verde },
          { rotulo: 'Inadimplentes', valor: s.INADIMPLENTE, cor: COR.ambar },
          { rotulo: 'Inativos', valor: s.INATIVO, cor: COR.roxo },
        ]} />
        <Rosca titulo="Biometria" resumo={resumoDaBiometria(b)} vazio="Nenhum aluno cadastrado" fatias={[
          { rotulo: 'Cadastradas', valor: b.CADASTRADA, cor: COR.roxo },
          { rotulo: 'Pendentes', valor: b.PENDENTE, cor: COR.ambar },
        ]} />
      </div>
      <div className="grid gap-6 lg:grid-cols-3">
        <BarrasPorDia dias={acessosUltimos7Dias} resumo={resumoDosDias(acessosUltimos7Dias)} />
        <BarrasDeMotivos motivos={negadosHojePorMotivo} resumo={resumoDosMotivos(negadosHojePorMotivo)} />
      </div>
    </div>
  )
}

/** Tela inicial: só contagens, sem dado pessoal (REQ-19). */
export default function Dashboard() {
  const { mostrar } = useToast()
  const [dados, setDados] = useState<Dados | null>(null)
  const [carregando, setCarregando] = useState(true)
  const [recarga, setRecarga] = useState(0)

  useEffect(() => {
    let ativo = true
    obterDashboard()
      .then((d) => ativo && setDados(d))
      .catch((e) => ativo && mostrar(extractApiError(e).mensagem)) // os números anteriores continuam
      .finally(() => ativo && setCarregando(false))
    return () => {
      ativo = false
    }
  }, [recarga, mostrar])

  function atualizar() {
    setCarregando(true)
    setRecarga((r) => r + 1)
  }

  let conteudo = <ErroDoDashboard tentarDeNovo={atualizar} />
  if (dados) conteudo = <PainelComDados dados={dados} />
  else if (carregando) conteudo = <Esqueleto />

  return (
    <>
      <PageHeader titulo="Dashboard" descricao="Resumo dos alunos e das passagens na catraca."
        acoes={dados && <Button variante="secundario" carregando={carregando} onClick={atualizar}>Atualizar</Button>} />
      {conteudo}
    </>
  )
}
