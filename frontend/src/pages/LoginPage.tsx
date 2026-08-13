import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api } from '../api'
import { useAuth } from '../auth'

export function LoginPage() {
  const { setAuth } = useAuth()
  const navigate = useNavigate()
  const [email, setEmail] = useState('ada@quire.dev')
  const [password, setPassword] = useState('password123')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setLoading(true)
    setError('')
    try {
      const res = await api.login({ email, password })
      setAuth(res)
      navigate('/app')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Login failed')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="auth-layout">
      <div className="auth-panel">
        <p className="brand">Quire</p>
        <h1>Sign in</h1>
        <p className="lede">Open a live workspace with CRDT-backed editing.</p>
        <form onSubmit={onSubmit} className="auth-form">
          <label>
            Email
            <input value={email} onChange={(e) => setEmail(e.target.value)} type="email" required />
          </label>
          <label>
            Password
            <input value={password} onChange={(e) => setPassword(e.target.value)} type="password" required />
          </label>
          {error && <p className="error">{error}</p>}
          <button type="submit" disabled={loading}>{loading ? 'Signing in…' : 'Continue'}</button>
        </form>
        <p className="auth-foot">
          No account? <Link to="/register">Create one</Link>
        </p>
        <p className="hint">Demo: ada@quire.dev / alan@quire.dev — password123</p>
      </div>
      <div className="auth-visual" aria-hidden="true">
        <div className="visual-grid" />
        <p>Nested pages. Live cursors. One workspace.</p>
      </div>
    </div>
  )
}
