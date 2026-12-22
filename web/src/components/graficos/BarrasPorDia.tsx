import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { useReduzirMovimento } from '../../hooks/useReduzirMovimento'
import type { Dashboard } from '../../types/dashboard'
import { formatDiaMes } from '../../utils/format'
import { Card } from '../ui/Card'
import { MensagemVazia } from '../ui/MensagemVazia'
import { COR } from './cores'

const TITULO = 'Acessos nos últimos 7 dias'

/** Liberados e negados lado a lado por dia (REQ-19). */
export function BarrasPorDia({ dias, resumo }: { dias: Dashboard['acessosUltimos7Dias']; resumo: string }) {
  const semMovimento = useReduzirMovimento()
  const linhas = dias.map((d) => ({ ...d, dia: formatDiaMes(d.data) }))
  const vazio = dias.every((d) => d.liberados === 0 && d.negados === 0)
  return (
    <Card titulo={TITULO} className="lg:col-span-2">
      {vazio ? (
        <MensagemVazia>Nenhuma passagem nos últimos 7 dias</MensagemVazia>
      ) : (
        <>
          <div aria-hidden="true" className="mb-3 flex gap-4 text-sm text-zinc-700">
            <span className="flex items-center gap-2"><span className="h-3 w-3 rounded-sm" style={{ backgroundColor: COR.verde }} />Liberados</span>
            <span className="flex items-center gap-2"><span className="h-3 w-3 rounded-sm" style={{ backgroundColor: COR.vermelho }} />Negados</span>
          </div>
          <div role="img" aria-label={resumo} className="h-64">
            <ResponsiveContainer width="100%" height="100%" initialDimension={{ width: 600, height: 256 }}>
              <BarChart data={linhas} barGap={2} margin={{ top: 4, right: 8, bottom: 0, left: -16 }}>
                <CartesianGrid vertical={false} stroke={COR.grade} />
                <XAxis dataKey="dia" tickLine={false} axisLine={{ stroke: COR.eixo }} tick={{ fill: COR.textoDoEixo, fontSize: 12 }} />
                <YAxis allowDecimals={false} tickLine={false} axisLine={false} tick={{ fill: COR.textoDoEixo, fontSize: 12 }} />
                <Tooltip cursor={{ fill: COR.cursor }} />
                <Bar dataKey="liberados" name="Liberados" fill={COR.verde} radius={[4, 4, 0, 0]} maxBarSize={28}
                  isAnimationActive={!semMovimento} />
                <Bar dataKey="negados" name="Negados" fill={COR.vermelho} radius={[4, 4, 0, 0]} maxBarSize={28}
                  isAnimationActive={!semMovimento} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </>
      )}
    </Card>
  )
}
