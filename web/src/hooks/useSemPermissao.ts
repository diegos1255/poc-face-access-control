import { useEffect } from 'react'
import { useNavigate } from 'react-router'
import { EVENTO_SEM_PERMISSAO } from '../services/api'
import { SEM_PERMISSAO } from '../utils/apiError'
import { rotaPadrao } from '../utils/menus'
import { useAuth, useToast } from './useContextos'

/** Um 403 SEM_PERMISSAO de qualquer chamada: o perfil perdeu um menu; recarrega os menus e volta para a rota padrão. */
export function useSemPermissao() {
  const { recarregarMenus } = useAuth()
  const { mostrar } = useToast()
  const navegar = useNavigate()
  useEffect(() => {
    const aoNegar = async () => {
      const doPerfil = await recarregarMenus()
      mostrar(SEM_PERMISSAO)
      void navegar((doPerfil && rotaPadrao(doPerfil)) ?? '/', { replace: true })
    }
    const ouvir = () => void aoNegar()
    window.addEventListener(EVENTO_SEM_PERMISSAO, ouvir)
    return () => window.removeEventListener(EVENTO_SEM_PERMISSAO, ouvir)
  }, [recarregarMenus, mostrar, navegar])
}
