import { BrowserRouter, Navigate, Route, Routes } from 'react-router'
import { Layout } from './components/Layout'
import { AuthProvider } from './contexts/AuthProvider'
import { ToastProvider } from './contexts/ToastProvider'
import { Inicio, RotaDeEntrada, RotaDoMenu, RotaProtegida } from './guards/Rotas'
import Acessos from './pages/Acessos'
import Alunos from './pages/Alunos'
import Dashboard from './pages/Dashboard'
import DetalheAluno from './pages/DetalheAluno'
import Login from './pages/Login'
import NovoAluno from './pages/NovoAluno'
import PrimeiroAcesso from './pages/PrimeiroAcesso'
import UsuariosPainel from './pages/UsuariosPainel'
import { TELAS } from './utils/menus'

export function Rotas() {
  return (
    <Routes>
      <Route element={<RotaDeEntrada />}>
        <Route path="/login" element={<Login />} />
        <Route path="/primeiro-acesso" element={<PrimeiroAcesso />} />
      </Route>
      <Route element={<RotaProtegida />}>
        <Route element={<Layout />}>
          <Route path="/" element={<Inicio />} />
          {/* as telas abrem pelos menus do perfil (REQ-17); nenhuma URL leva id (REQ-18) */}
          <Route element={<RotaDoMenu />}>
            <Route path={TELAS.dashboard} element={<Dashboard />} />
            <Route path={TELAS.alunos} element={<Alunos />} />
            <Route path={TELAS.novoAluno} element={<NovoAluno />} />
            <Route path={TELAS.detalheAluno} element={<DetalheAluno />} />
            <Route path={TELAS.acessos} element={<Acessos />} />
            <Route path={TELAS.usuarios} element={<UsuariosPainel />} />
          </Route>
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}

export default function App() {
  return (
    <ToastProvider>
      <AuthProvider>
        <BrowserRouter>
          <Rotas />
        </BrowserRouter>
      </AuthProvider>
    </ToastProvider>
  )
}
