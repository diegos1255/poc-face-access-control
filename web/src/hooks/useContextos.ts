import { useContext } from 'react'
import { AuthContexto, ToastContexto } from '../contexts/contextos'

function exigir<T>(valor: T | null, nome: string): T {
  if (!valor) throw new Error(`${nome} usado fora do provider`)
  return valor
}

export const useAuth = () => exigir(useContext(AuthContexto), 'useAuth')
export const useToast = () => exigir(useContext(ToastContexto), 'useToast')
