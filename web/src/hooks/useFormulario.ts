import { useEffect, useRef, useState, type FormEvent } from 'react'
import { extractApiError } from '../utils/apiError'
import { useToast } from './useContextos'

/**
 * Envio de formulário com erro por campo e toast (RT-06): o botão fica desabilitado durante o envio
 * (evita duplo clique) e o foco vai para o primeiro campo com erro.
 */
export function useFormulario() {
  const { mostrar } = useToast()
  const [campos, setCampos] = useState<Record<string, string>>({})
  const [enviando, setEnviando] = useState(false)
  const formulario = useRef<HTMLFormElement>(null)

  useEffect(() => {
    formulario.current?.querySelector<HTMLInputElement>('[aria-invalid="true"]')?.focus()
  }, [campos])

  /** `validar` devolve os erros locais (ex.: confirmação de senha); `aoFalhar` trata erros especiais e devolve true. */
  function enviarCom(acao: () => Promise<void>, validar?: () => Record<string, string>, aoFalhar?: (erro: unknown) => boolean) {
    return async (evento: FormEvent) => {
      evento.preventDefault()
      if (enviando) return
      const locais = validar?.() ?? {}
      if (Object.keys(locais).length) {
        setCampos(locais)
        return
      }
      setCampos({})
      setEnviando(true)
      try {
        await acao()
      } catch (erro) {
        if (aoFalhar?.(erro)) return
        const { mensagem, campos: errosDosCampos } = extractApiError(erro)
        setCampos(errosDosCampos)
        mostrar(mensagem)
      } finally {
        setEnviando(false)
      }
    }
  }

  return { campos, enviando, formulario, enviarCom }
}
