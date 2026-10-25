import { useRef, useState } from 'react'
import { login, register } from '../api/authApi.js'

export default function AuthForm({ onAuthenticated, notice }) {
  const [creating, setCreating] = useState(false)
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)
  const [message, setMessage] = useState(null)
  const working = useRef(false)

  async function submit(event) {
    event.preventDefault()
    if (working.current) return
    working.current = true
    setBusy(true)
    setError(null)
    setMessage(null)
    try {
      if (creating) {
        await register(username, password)
        setPassword('')
        setCreating(false)
        setMessage('Account created with read-only access. Sign in to view policies.')
      } else {
        const user = await login(username, password)
        setPassword('')
        onAuthenticated(user)
      }
    } catch (err) {
      setPassword('')
      setError([err.message, ...(Array.isArray(err.details) ? err.details : [])].join(' '))
    } finally {
      working.current = false
      setBusy(false)
    }
  }

  function switchMode() {
    setCreating(!creating)
    setPassword('')
    setError(null)
    setMessage(null)
  }

  return (
    <main className="auth-page">
      <section className="auth-card" aria-labelledby="auth-title" aria-busy={busy}>
        <p className="eyebrow">PolicyFlow</p>
        <h1 id="auth-title">{creating ? 'Create an account' : 'Sign in'}</h1>
        <p>{creating ? 'New accounts can view policies. Administrator access is assigned separately.' : 'Sign in to access your policy workspace.'}</p>
        {notice && <p role="status">{notice}</p>}
        {message && <p role="status">{message}</p>}
        {error && <p className="form-errors" role="alert">{error}</p>}
        <form onSubmit={submit}>
          <fieldset disabled={busy} className="auth-fields">
            <div className="field">
              <label htmlFor="auth-username">Username</label>
              <input id="auth-username" autoComplete="username" required
                minLength={creating ? 3 : undefined} maxLength={creating ? 64 : undefined}
                pattern={creating ? '[A-Za-z0-9._\\-]+' : undefined}
                value={username} onChange={(event) => setUsername(event.target.value)} />
            </div>
            <div className="field">
              <label htmlFor="auth-password">Password</label>
              <input id="auth-password" type="password" required
                autoComplete={creating ? 'new-password' : 'current-password'}
                minLength={creating ? 12 : undefined} maxLength={creating ? 72 : undefined}
                value={password} onChange={(event) => setPassword(event.target.value)}
                aria-describedby={creating ? 'password-help' : undefined} />
              {creating && <p id="password-help">12–72 characters, at most 72 UTF-8 bytes.</p>}
            </div>
            <button className="btn btn-primary btn-block" type="submit">
              {busy ? 'Please wait…' : creating ? 'Create account' : 'Sign in'}
            </button>
          </fieldset>
        </form>
        <button className="btn btn-block" type="button" onClick={switchMode} disabled={busy}>
          {creating ? 'Back to sign in' : 'Create an account'}
        </button>
      </section>
    </main>
  )
}
