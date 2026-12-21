import { useLocation, useNavigate } from 'react-router'

/** A barra do navegador no teste: o caminho atual (nenhuma URL leva id, REQ-18) e o botão de voltar. */
export function Endereco() {
  const navegar = useNavigate()
  return (
    <>
      <span data-testid="endereco">{useLocation().pathname}</span>
      <button type="button" data-testid="voltar-no-navegador" onClick={() => void navegar(-1)} />
    </>
  )
}
