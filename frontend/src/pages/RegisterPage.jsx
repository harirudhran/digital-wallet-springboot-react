import { useState } from 'react'
import { Link, Navigate } from 'react-router'
import { useAuth } from '../context/useAuth'

export default function RegisterPage() {
  const { register, isAuthenticated } = useAuth()

  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  if (isAuthenticated) {
    return <Navigate to="/" replace />
  }

  const handleSubmit = async (event) => {
    event.preventDefault()
    setError('')

    if (password.length < 8) {
      setError('Password must be at least 8 characters')
      return
    }
    if (password !== confirm) {
      setError('Passwords do not match')
      return
    }

    setLoading(true)
    try {
      await register(fullName.trim(), email.trim(), password)
    } catch (err) {
      setError(err.message)
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="auth-page">
      <form className="auth-card" onSubmit={handleSubmit}>
        <h1>Create account</h1>
        <p className="muted">Your wallet is created automatically</p>

        <label htmlFor="fullName">Full name</label>
        <input id="fullName" required maxLength={100} autoComplete="name"
               value={fullName} onChange={(e) => setFullName(e.target.value)} />

        <label htmlFor="email">Email</label>
        <input id="email" type="email" required autoComplete="email"
               value={email} onChange={(e) => setEmail(e.target.value)} />

        <label htmlFor="password">Password</label>
        <input id="password" type="password" required maxLength={72} autoComplete="new-password"
               value={password} onChange={(e) => setPassword(e.target.value)} />

        <label htmlFor="confirm">Confirm password</label>
        <input id="confirm" type="password" required maxLength={72} autoComplete="new-password"
               value={confirm} onChange={(e) => setConfirm(e.target.value)} />

        {error && <p className="alert alert-error">{error}</p>}

        <button className="btn btn-block" disabled={loading}>
          {loading ? 'Creating account…' : 'Create account'}
        </button>
        <p className="auth-footer">
          Already registered? <Link to="/login">Log in</Link>
        </p>
      </form>
    </div>
  )
}
