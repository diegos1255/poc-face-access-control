import type { Dashboard } from '../../types/dashboard'
import { textoDoMotivo } from '../../utils/dashboard'
import { Card } from '../ui/Card'
import { MensagemVazia } from '../ui/MensagemVazia'
import { COR } from './cores'

/** Barras horizontais em HTML: o texto do motivo fica legível ao lado de cada barra (REQ-19). */
export function BarrasDeMotivos({ motivos, resumo }: { motivos: Dashboard['negadosHojePorMotivo']; resumo: string }) {
  const maior = Math.max(1, ...motivos.map((m) => m.quantidade))
  return (
    <Card titulo="Motivos de negação hoje">
      {motivos.length === 0 ? (
        <MensagemVazia>Nenhuma passagem negada hoje</MensagemVazia>
      ) : (
        <ul aria-label={resumo} className="space-y-3">
          {motivos.map((m) => (
            <li key={m.motivo} className="text-sm">
              <div className="mb-1 flex justify-between gap-2">
                <span className="text-zinc-800">{textoDoMotivo(m.motivo)}</span>
                <span className="font-semibold tabular-nums text-zinc-900">{m.quantidade}</span>
              </div>
              <div aria-hidden="true" className="h-2 rounded bg-zinc-100">
                <div className="h-2 rounded" style={{ width: `${(m.quantidade * 100) / maior}%`, backgroundColor: COR.vermelho }} />
              </div>
            </li>
          ))}
        </ul>
      )}
    </Card>
  )
}
