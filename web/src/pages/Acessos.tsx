import { useEffect, useState } from 'react'
import { Button } from '../components/ui/Button'
import { Input } from '../components/ui/Input'
import { PageHeader } from '../components/ui/PageHeader'
import { Table, type Coluna } from '../components/ui/Table'
import { useToast } from '../hooks/useContextos'
import { listarAcessos } from '../services/acessos'
import type { Acesso, MotivoAcesso } from '../types/acesso'
import { extractApiError } from '../utils/apiError'
import { formatHora, hojeEmSaoPaulo } from '../utils/format'

/** Os mesmos textos da janela da catraca (seção 7). */
const TEXTO_DO_MOTIVO: Record<MotivoAcesso, string> = {
  OK: 'liberado',
  DESCONHECIDO: 'desconhecido',
  FRAUDE: 'foto ou tela detectada',
  INADIMPLENTE: 'mensalidade em atraso',
  INATIVO: 'aluno inativo',
  EXCLUIDO: 'aluno excluído',
  SEM_CONSENTIMENTO: 'sem consentimento',
  SEM_BIOMETRIA: 'biometria não cadastrada',
}

const COLUNAS: Coluna<Acesso>[] = [
  { titulo: 'Hora', valor: (a) => <span className="tabular-nums">{formatHora(a.ocorridoEm)}</span> },
  { titulo: 'Aluno', valor: (a) => a.primeiroNome ?? '—' },
  {
    titulo: 'Resultado',
    valor: (a) => (
      <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${a.resultado === 'LIBERADO'
        ? 'bg-emerald-50 text-emerald-800' : 'bg-red-50 text-red-800'}`}>
        {a.resultado === 'LIBERADO' ? 'Liberado' : 'Negado'}
      </span>
    ),
  },
  { titulo: 'Motivo', valor: (a) => TEXTO_DO_MOTIVO[a.motivo] ?? a.motivo },
]

/** Passagens na catraca do dia escolhido (REQ-12). */
export default function Acessos() {
  const { mostrar } = useToast()
  const [dia, setDia] = useState(hojeEmSaoPaulo)
  const [recarga, setRecarga] = useState(0)
  const [lista, setLista] = useState<Acesso[]>([])
  const [carregando, setCarregando] = useState(true)

  useEffect(() => {
    let ativo = true
    listarAcessos(dia)
      .then((l) => ativo && setLista(l))
      .catch((e) => ativo && mostrar(extractApiError(e).mensagem))
      .finally(() => ativo && setCarregando(false))
    return () => {
      ativo = false
    }
  }, [dia, recarga, mostrar])

  function atualizar() {
    setCarregando(true)
    setRecarga((r) => r + 1)
  }

  return (
    <>
      <PageHeader titulo="Acessos" descricao="Passagens na catraca, das mais recentes para as mais antigas."
        acoes={<Button variante="secundario" onClick={atualizar}>Atualizar</Button>} />
      <div className="mb-4 max-w-xs">
        <Input rotulo="Dia" type="date" value={dia} required
          onChange={(e) => {
            if (!e.target.value) return // campo limpo: fica o dia anterior
            setCarregando(true)
            setDia(e.target.value)
          }} />
      </div>
      <Table colunas={COLUNAS} linhas={lista} chave={(a) => a.id} vazio="Nenhuma passagem neste dia" carregando={carregando} />
    </>
  )
}
