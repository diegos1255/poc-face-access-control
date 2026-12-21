import { BrowserRouter, Navigate, Route, Routes } from 'react-router'
import { Layout } from './components/Layout'
import { AuthProvider } from './contexts/AuthProvider'
import { ToastProvider } from './contexts/ToastProvider'
import { RotaDeEntrada, RotaDoPapel, RotaProtegida } from './guards/Rotas'
import Acessos from './pages/Acessos'
import Alunos from './pages/Alunos'
import DetalheAluno from './pages/DetalheAluno'
import Login from './pages/Login'
import NovoAluno from './pages/NovoAluno'
import PrimeiroAcesso from './pages/PrimeiroAcesso'
import UsuariosPainel from './pages/UsuariosPainel'

export function Rotas() {
  return (
    <Routes>
      <Route element={<RotaDeEntrada />}>
        <Route path="/login" element={<Login />} />
        <Route path="/primeiro-acesso" element={<PrimeiroAcesso />} />
      </Route>
      <Route element={<RotaProtegida />}>
        <Route element={<Layout />}>
          <Route path="/alunos" element={<Alunos />} />
          <Route path="/alunos/novo" element={<NovoAluno />} />
          <Route path="/alunos/:id" element={<DetalheAluno />} />
          <Route path="/acessos" element={<Acessos />} />
          <Route element={<RotaDoPapel papel="ADMIN" />}>
            <Route path="/usuarios" element={<UsuariosPainel />} />
          </Route>
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/alunos" replace />} />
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
