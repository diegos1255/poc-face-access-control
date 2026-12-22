import { Cell, Pie, PieChart } from 'recharts'
import { useReduzirMovimento } from '../../hooks/useReduzirMovimento'
import { percentual } from '../../utils/dashboard'
import { Card } from '../ui/Card'
import { MensagemVazia } from '../ui/MensagemVazia'
import { COR } from './cores'

export interface Fatia {
  rotulo: string
  valor: number
  cor: string
}

/**
 * Rosca com o total no centro e a legenda com número e percentual; com total 0, só a mensagem (REQ-19). Fatia com 0
 * fica só na legenda, e com uma fatia só não há espaçamento nem contorno: no desenho sobraria uma fresta. Sem tooltip:
 * a legenda ao lado já dá nome, número e percentual de cada fatia, e o tooltip cobriria o total do centro.
 */
export function Rosca({ titulo, fatias, resumo, vazio }: { titulo: string; fatias: Fatia[]; resumo: string; vazio: string }) {
  const semMovimento = useReduzirMovimento()
  const total = fatias.reduce((soma, f) => soma + f.valor, 0)
  const desenhadas = fatias.filter((f) => f.valor > 0)
  return (
    <Card titulo={titulo}>
      {total === 0 ? (
        <MensagemVazia>{vazio}</MensagemVazia>
      ) : (
        <div className="flex flex-col items-center gap-6 sm:flex-row">
          <div role="img" aria-label={resumo} className="relative h-44 w-44 shrink-0">
            <PieChart width={176} height={176}>
              <Pie data={desenhadas} dataKey="valor" nameKey="rotulo" innerRadius={56} outerRadius={84} paddingAngle={desenhadas.length > 1 ? 2 : 0}
                stroke={desenhadas.length > 1 ? COR.fundo : 'none'} strokeWidth={2} isAnimationActive={!semMovimento}>
                {desenhadas.map((f) => <Cell key={f.rotulo} fill={f.cor} />)}
              </Pie>
            </PieChart>
            <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center">
              <span data-testid="total-da-rosca" className="text-2xl font-bold tabular-nums text-zinc-900">{total}</span>
              <span className="text-xs text-zinc-600">total</span>
            </div>
          </div>
          <ul className="w-full space-y-2 text-sm">
            {fatias.map((f) => (
              <li key={f.rotulo} className="flex items-center gap-2">
                <span aria-hidden="true" className="h-3 w-3 shrink-0 rounded-sm" style={{ backgroundColor: f.cor }} />
                <span className="text-zinc-800">
                  {`${f.rotulo} ${f.valor} (${percentual(f.valor, total)}%)`}
                </span>
              </li>
            ))}
          </ul>
        </div>
      )}
    </Card>
  )
}
