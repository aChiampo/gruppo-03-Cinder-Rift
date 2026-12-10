import { useState } from 'react'
import { useAuth } from '../context/AuthContext.jsx'
import { User, Mail, Lock, Eye, EyeOff, LogIn, ChevronRight, UserRound } from 'lucide-react'

/** Accesso e registrazione: POST /api/auth/login e POST /api/auth/signin (con token CSRF). L'accesso è solo con email e password. */
export default function LoginScreen({ mode = 'login', onMode, onRegistered }) {
  const { login, register, sessionError, restore } = useAuth()
  const signingUp = mode === 'register'
  const [values, setValues] = useState({ nickname: '', email: '', password: '', confirmation: '' })
  const [showPwd, setShowPwd] = useState(false)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const field = (key) => ({ value: values[key], onChange: (e) => setValues((v) => ({ ...v, [key]: e.target.value })) })

  const submit = async (e) => {
    e.preventDefault()
    if (!values.email.trim() || !values.password) return setError('Inserisci email e password.')
    if (new TextEncoder().encode(values.password).length > 72) return setError('La password non può superare 72 byte UTF-8.')
    if (signingUp && !values.nickname.trim()) return setError('Inserisci un nome profilo.')
    if (signingUp && values.password !== values.confirmation) return setError('Le password non coincidono.')
    setError('')
    setLoading(true)
    try {
      await (signingUp ? register : login)(values)
      if (signingUp) onRegistered?.()
    } catch (err) {
      setError(err.message || 'Accesso non riuscito. Riprova.')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="login">
      <img className="login-logo" src="/img/logo-cinder-rift-bianco.png" alt="Cinder-Rift — The Cobalt Addiction" />

      <div className="login-wrap">
        <div className="login-card">
          <form className="login-inner" onSubmit={submit} noValidate>
            <h1 className="login-title"><UserRound size={44} strokeWidth={1.6} /> {signingUp ? 'REGISTRATI' : 'ACCEDI'}</h1>
            <div className="login-divider"><i /></div>

            <p className="login-sub">
              {signingUp ? 'Hai già un profilo?' : 'Non hai un profilo?'}{' '}
              <button type="button" className="login-link" disabled={loading} onClick={() => onMode(signingUp ? 'login' : 'register')}>
                {signingUp ? 'Accedi' : 'Registrati'}
              </button>
            </p>

            {signingUp && (
              <label className="field">
                <User size={22} fill="currentColor" />
                <input type="text" placeholder="Nome profilo" autoComplete="nickname" maxLength={50} aria-label="Nome profilo" {...field('nickname')} />
              </label>
            )}

            <label className="field">
              <Mail size={22} />
              <input type="email" placeholder="Email" autoComplete="email" maxLength={254} aria-label="Email" {...field('email')} />
            </label>

            <label className="field">
              <Lock size={22} fill="currentColor" />
              <input type={showPwd ? 'text' : 'password'} placeholder="Password" autoComplete={signingUp ? 'new-password' : 'current-password'} aria-label="Password" {...field('password')} />
              <button type="button" className="eye" onClick={() => setShowPwd((v) => !v)} aria-label={showPwd ? 'Nascondi password' : 'Mostra password'}>
                {showPwd ? <Eye size={22} /> : <EyeOff size={22} />}
              </button>
            </label>

            {signingUp && (
              <label className="field">
                <Lock size={22} fill="currentColor" />
                <input type={showPwd ? 'text' : 'password'} placeholder="Conferma password" autoComplete="new-password" aria-label="Conferma password" {...field('confirmation')} />
              </label>
            )}

            {error && <p className="login-error" role="alert">{error}</p>}
            {sessionError && (
              <div className="login-error" role="alert">
                <p>{sessionError.message}</p>
                <button type="button" className="login-link" onClick={restore} disabled={loading}>Riprova connessione</button>
              </div>
            )}

            <button type="submit" className="btn-primary login-btn" disabled={loading}>
              <LogIn size={22} /> <span>{loading ? 'ATTENDI…' : signingUp ? 'REGISTRATI' : 'ACCEDI'}</span> <ChevronRight size={22} />
            </button>
          </form>
        </div>
      </div>
    </div>
  )
}
