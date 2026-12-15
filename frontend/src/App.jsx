import { Route, Routes } from 'react-router-dom'
import Layout from './components/Layout'
import Login from './pages/Login'
import Dashboard from './pages/Dashboard'
import Videojuegos from './pages/Videojuegos'
import VideojuegoDetalle from './pages/VideojuegoDetalle'
import VideojuegoForm from './pages/VideojuegoForm'
import Jugadores from './pages/Jugadores'
import JugadorPerfil from './pages/JugadorPerfil'
import Equipos from './pages/Equipos'
import EquipoDetalle from './pages/EquipoDetalle'
import EquipoForm from './pages/EquipoForm'
import Torneos from './pages/Torneos'
import TorneoDetalle from './pages/TorneoDetalle'
import TorneoForm from './pages/TorneoForm'
import Partidas from './pages/Partidas'
import Logros from './pages/Logros'
import Rankings from './pages/Rankings'
import Reportes from './pages/Reportes'
import Temporadas from './pages/Temporadas'
import PartidasEnCurso from './pages/PartidasEnCurso'
import Emparejamiento from './pages/Emparejamiento'

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<Login />} />
      <Route element={<Layout />}>
        <Route index element={<Dashboard />} />
        <Route path="videojuegos" element={<Videojuegos />} />
        <Route path="videojuegos/nuevo" element={<VideojuegoForm />} />
        <Route path="videojuegos/:id" element={<VideojuegoDetalle />} />
        <Route path="videojuegos/:id/editar" element={<VideojuegoForm />} />
        <Route path="jugadores" element={<Jugadores />} />
        <Route path="jugadores/:id" element={<JugadorPerfil />} />
        <Route path="equipos" element={<Equipos />} />
        <Route path="equipos/nuevo" element={<EquipoForm />} />
        <Route path="equipos/:id" element={<EquipoDetalle />} />
        <Route path="torneos" element={<Torneos />} />
        <Route path="torneos/nuevo" element={<TorneoForm />} />
        <Route path="torneos/:id" element={<TorneoDetalle />} />
        <Route path="partidas" element={<Partidas />} />
        <Route path="en-curso" element={<PartidasEnCurso />} />
        <Route path="emparejamiento" element={<Emparejamiento />} />
        <Route path="temporadas" element={<Temporadas />} />
        <Route path="rankings" element={<Rankings />} />
        <Route path="reportes" element={<Reportes />} />
        <Route path="logros" element={<Logros />} />
      </Route>
    </Routes>
  )
}
