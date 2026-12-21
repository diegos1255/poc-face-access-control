import { Button } from './Button'
import { Modal } from './Modal'

interface Props {
  titulo: string
  mensagem: string
  confirmar: string
  aoConfirmar: () => void
  aoCancelar: () => void
}

/** Confirmação sobre o Modal (Esc fecha, foco preso); quem usa só monta o componente quando abre (RT-05). */
export function ConfirmModal({ titulo, mensagem, confirmar, aoConfirmar, aoCancelar }: Props) {
  return (
    <Modal titulo={titulo} aoFechar={aoCancelar}>
      <p className="text-sm text-zinc-600">{mensagem}</p>
      <div className="mt-6 flex justify-end gap-2">
        <Button variante="secundario" onClick={aoCancelar}>Cancelar</Button>
        <Button variante="perigo" onClick={aoConfirmar}>{confirmar}</Button>
      </div>
    </Modal>
  )
}
