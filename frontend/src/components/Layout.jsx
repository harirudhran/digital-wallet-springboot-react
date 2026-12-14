import { NavLink, Outlet, useNavigate } from 'react-router'
import { useAuth } from '../context/useAuth'

export default function Layout() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()

  const handleLogout = () => {
    logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className="app">
      <header className="navbar">
        <span className="brand">PayVault</span>
        <nav className="nav-links">
          <NavLink to="/" end>Dashboard</NavLink>
          <NavLink to="/send">Send money</NavLink>
          <NavLink to="/history">History</NavLink>
        </nav>
        <div className="nav-user">
          <span className="muted">{user?.fullName}</span>
          <button className="btn btn-outline" onClick={handleLogout}>Log out</button>
        </div>
      </header>
      <main className="container">
        <Outlet />
      </main>
    </div>
  )
}