import { Button } from './Button'
import { Modal } from './Modal'

interface Props {
  titulo: string
  mensagem: string
  confirmar: string
  aoConfirmar: () => void
  aoCancelar: () => void
  /** Durante o envio: botões travados (sem duplo clique) e Esc não fecha. */
  carregando?: boolean
}

/** Confirmação sobre o Modal (Esc fecha, foco preso); quem usa só monta o componente quando abre (RT-05). */
export function ConfirmModal({ titulo, mensagem, confirmar, aoConfirmar, aoCancelar, carregando = false }: Props) {
  const cancelar = () => !carregando && aoCancelar()
  return (
    <Modal titulo={titulo} aoFechar={cancelar}>
      <p className="text-sm text-zinc-600">{mensagem}</p>
      <div className="mt-6 flex justify-end gap-2">
        <Button variante="secundario" disabled={carregando} onClick={cancelar}>Cancelar</Button>
        <Button variante="perigo" carregando={carregando} onClick={aoConfirmar}>{confirmar}</Button>
      </div>
    </Modal>
  )
}
