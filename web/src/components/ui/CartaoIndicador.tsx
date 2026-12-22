/** Um indicador: número grande com o título (KPI, REQ-19). */
export function CartaoIndicador({ titulo, valor, destaque = 'text-zinc-900' }: { titulo: string; valor: number; destaque?: string }) {
  return (
    <div role="group" aria-label={titulo} className="rounded-2xl border border-zinc-100 bg-white p-5 shadow-sm">
      <p className="text-sm font-medium text-zinc-600">{titulo}</p>
      <p className={`mt-1 text-3xl font-bold tabular-nums ${destaque}`}>{valor}</p>
    </div>
  )
}
