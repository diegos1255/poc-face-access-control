/** Texto de "nada para mostrar" dentro de um cartão. */
export function MensagemVazia({ children }: { children: string }) {
  return <p className="py-10 text-center text-sm text-zinc-600">{children}</p>
}
