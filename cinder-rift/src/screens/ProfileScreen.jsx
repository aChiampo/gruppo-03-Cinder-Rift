import { useEffect, useMemo, useState } from 'react'
import {
  ArrowLeft, Bell, ChevronRight, Coins, Globe2, LogOut, Medal,
  Music2, Pencil, Settings, Shield, Swords, Trash2, Trophy, UserRound, Volume2,
} from 'lucide-react'
import { useAuth } from '../context/AuthContext.jsx'
import { getPublicProfile, updateProfile } from '../services/authService.js'
import { getBattleHistory, toBattleResult } from '../services/pvpService.js'
import Panel from '../components/ui/Panel.jsx'
import RequestState from '../components/ui/RequestState.jsx'
import '../styles/profile.css'

const SETTINGS_KEY = 'cinder-rift.preferences.v1'
const DEFAULT_SETTINGS = {
  masterVolume: 100,
  musicVolume: 70,
  gameNotifications: true,
  challengeNotifications: true,
  friendNotifications: true,
  language: 'it',
}
const RESULT_LABELS = { win: 'Vittoria', loss: 'Sconfitta', draw: 'Pareggio' }

function normalizePreferences(parsed) {
  if (!parsed || typeof parsed !== 'object') return DEFAULT_SETTINGS
  const volume = (value, fallback) => Number.isFinite(value) ? Math.min(100, Math.max(0, value)) : fallback
  const toggle = (value, fallback) => typeof value === 'boolean' ? value : fallback
  return {
    masterVolume: volume(parsed.masterVolume, DEFAULT_SETTINGS.masterVolume),
    musicVolume: volume(parsed.musicVolume, DEFAULT_SETTINGS.musicVolume),
    gameNotifications: toggle(parsed.gameNotifications, DEFAULT_SETTINGS.gameNotifications),
    challengeNotifications: toggle(parsed.challengeNotifications, DEFAULT_SETTINGS.challengeNotifications),
    friendNotifications: toggle(parsed.friendNotifications, DEFAULT_SETTINGS.friendNotifications),
    language: 'it',
  }
}

function useLocalPreferences() {
  const [values, setValues] = useState(DEFAULT_SETTINGS)
  const [message, setMessage] = useState('')

  useEffect(() => {
    try {
      const saved = localStorage.getItem(SETTINGS_KEY)
      if (saved) setValues(normalizePreferences(JSON.parse(saved)))
    } catch {
      setMessage('Impossibile leggere le preferenze salvate in questo browser.')
    }
  }, [])

  const save = () => {
    try {
      localStorage.setItem(SETTINGS_KEY, JSON.stringify(values))
      setMessage('Preferenze salvate in questo browser; notifiche e audio non sono collegate ai rispettivi servizi.')
    } catch {
      setMessage('Impossibile salvare le preferenze in questo browser.')
    }
  }

  return { values, setValues, message, setMessage, save }
}

function ProfileOverview({ user, stats, onSelect, onLogout }) {
  const accountItems = [
    { id: 'edit', icon: Pencil, title: 'Modifica profilo', description: 'Aggiorna avatar, nickname e dati del profilo.' },
    { id: 'stats', icon: Swords, title: 'Statistiche', description: 'Risultati dettagliati delle partite concluse.' },
    { id: 'achievements', icon: Trophy, title: 'Obiettivi', description: 'Traguardi raggiunti e progressi disponibili.' },
    { id: 'credits', icon: Coins, title: 'Crediti', description: 'Saldo disponibile e ricompense registrate.' },
    { id: 'settings', icon: Settings, title: 'Impostazioni', description: 'Preferenze audio, notifiche, lingua e account.' },
    { id: 'privacy', icon: Shield, title: 'Privacy e sicurezza', description: 'Informazioni account e funzioni di sicurezza.' },
  ]

  return (
    <>
      <Panel icon={UserRound} title="IL TUO PROFILO" className="profile-hero-panel">
        <div className="player-overview">
          <img className="player-avatar" src={user.avatar || '/img/avatar-cyborg.jpg'} alt={`Avatar di ${user.nickname}`} />
          <div className="player-details">
            <p className="eyebrow">GIOCATORE</p>
            <h1>{user.nickname}</h1>
            <p className="player-meta">
              ID giocatore: <strong>{user.id}</strong>
              {user.registrationDate && <span> · Registrato il {formatRegistrationDate(user.registrationDate)}</span>}
            </p>
          </div>
          <button className="btn-outline edit-profile-button" onClick={() => onSelect('edit')}>
            <Pencil size={17} /> Modifica profilo
          </button>
        </div>
      </Panel>

      <Panel icon={Trophy} title="STATISTICHE DI GIOCO">
        <div className="profile-stats">
          <Stat value={stats.wins} label="Vittorie" />
          <Stat value={stats.losses} label="Sconfitte" />
          <Stat value={stats.draws} label="Pareggi" />
          <Stat value={stats.total} label="Partite totali" />
          <Stat value={stats.total ? `${Math.round(stats.wins / stats.total * 100)}%` : '—'} label="Percentuale vittorie" />
        </div>
        <p className="profile-footnote">Statistiche calcolate dallo storico reale delle partite dell’account.</p>
      </Panel>

      <Panel icon={UserRound} title="GESTIONE ACCOUNT">
        <div className="account-actions">
          {accountItems.map(({ id, icon: Icon, title, description }) => (
            <button key={id} className="account-action" onClick={() => onSelect(id)}>
              <span className="account-action-icon"><Icon size={21} /></span>
              <span className="account-action-copy"><strong>{title}</strong><small>{description}</small></span>
              <ChevronRight className="account-action-chevron" size={20} />
            </button>
          ))}
        </div>
      </Panel>

      <button className="btn-logout" onClick={onLogout}><LogOut size={18} /> ESCI DALL'ACCOUNT</button>
    </>
  )
}

function Stat({ value, label }) {
  return <div className="profile-stat"><strong>{value}</strong><span>{label}</span></div>
}

function ProfileSection({ section, user, token, stats, credits, history, historyError, historyLoading, go, onDelete, onResult }) {
  const [values, setValues] = useState({ nickname: user.nickname, email: user.email, iconUrl: user.iconUrl ?? '' })
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)
  const [saved, setSaved] = useState(false)
  const { updateUser } = useAuth()
  const [deleteBusy, setDeleteBusy] = useState(false)
  const completed = useMemo(() => history.map((record) => ({
    ...record,
    id: record.id,
    opponentName: record.opponentName,
    mode: record.mode,
    resolvedAt: record.createdAt,
    result: { outcome: historyOutcome(record, user.id), rewards: record.rewards?.find((reward) => reward.resourceType === 'COBALT_SHARDS') },
  })), [history, user.id])

  const submit = async (event) => {
    event.preventDefault()
    setBusy(true)
    setError(null)
    setSaved(false)
    try {
      const updated = await updateProfile(values, token)
      updateUser(updated)
      setSaved(true)
    } catch (err) {
      setError(err)
    } finally {
      setBusy(false)
    }
  }

  const removeAccount = async () => {
    if (!window.confirm('Vuoi eliminare il tuo account? L’operazione è irreversibile e terminerà la sessione.')) return
    setDeleteBusy(true)
    setError(null)
    try {
      await onDelete()
    } catch (err) {
      setError(err)
      setDeleteBusy(false)
    }
  }

  const title = {
    edit: 'MODIFICA PROFILO', stats: 'STATISTICHE DETTAGLIATE', achievements: 'OBIETTIVI',
    credits: 'CREDITI', privacy: 'PRIVACY E SICUREZZA',
  }[section]

  return (
    <Panel icon={section === 'stats' ? Trophy : section === 'achievements' ? Medal : section === 'credits' ? Coins : section === 'privacy' ? Shield : Pencil} title={title}>
      <button type="button" className="profile-back" onClick={() => go('overview')}><ArrowLeft size={17} /> Torna al profilo</button>
      {section === 'edit' && (
        <>
          <div className="profile-edit-preview">
            <img className="player-avatar" src={values.iconUrl || '/img/avatar-cyborg.jpg'} alt="Anteprima avatar" />
            <div><strong>{values.nickname || user.nickname}</strong><small>ID giocatore: {user.id}</small></div>
          </div>
          <form className="form-grid profile-edit-form" onSubmit={submit}>
            <label>Nickname<input type="text" required maxLength={50} value={values.nickname} onChange={(event) => { setSaved(false); setValues((current) => ({ ...current, nickname: event.target.value })) }} disabled={busy} /></label>
            <label>Email<input type="email" required maxLength={254} value={values.email} onChange={(event) => { setSaved(false); setValues((current) => ({ ...current, email: event.target.value })) }} disabled={busy} /></label>
            <label className="profile-full-field">URL avatar<input type="url" value={values.iconUrl} onChange={(event) => { setSaved(false); setValues((current) => ({ ...current, iconUrl: event.target.value })) }} disabled={busy} placeholder="https://…" /></label>
            <button className="btn-primary" disabled={busy}>{busy ? 'SALVATAGGIO…' : 'SALVA PROFILO'}</button>
          </form>
          {error && <RequestState status="error" error={error} />}
          {saved && <p role="status" className="success-message">Profilo aggiornato.</p>}
        </>
      )}
      {section === 'stats' && (
        <>
          <div className="profile-stats detail-stats">
            <Stat value={stats.wins} label="Vittorie" /><Stat value={stats.losses} label="Sconfitte" />
            <Stat value={stats.draws} label="Pareggi" /><Stat value={stats.total} label="Partite totali" />
            <Stat value={stats.total ? `${Math.round(stats.wins / stats.total * 100)}%` : '—'} label="Percentuale vittorie" />
          </div>
          <p className="profile-footnote">
            {historyLoading ? 'Caricamento dello storico real…' : historyError ? `Storico non disponibile: ${historyError.message}` : 'Statistiche calcolate dallo storico reale delle partite dell’account.'}
          </p>
          {completed.length ? (
            <div className="match-history">
              {completed.map((challenge) => (
                <div className="match-history-row" key={challenge.id}>
                  <span className={`result-dot result-${challenge.result.outcome}`} />
                  <span className="match-history-copy">
                    <strong>{RESULT_LABELS[challenge.result.outcome]}</strong>
                    <small>Contro {challenge.opponentName} · {challenge.mode === 'RANKED' ? 'PVP' : challenge.mode === 'FRIENDLY' ? 'Amichevole' : 'Campagna'}</small>
                  </span>
                  <time>{formatRegistrationDate(challenge.resolvedAt || challenge.createdAt)}</time>
                  {onResult && <button className="btn-outline" onClick={() => onResult(toBattleResult(challenge, user, challenge.opponentName, challenge.opponentAvatar))}>DETTAGLI</button>}
                </div>
              ))}
            </div>
          ) : <p className="empty profile-empty">Non hai ancora completato nessuna sfida.</p>}
        </>
      )}
      {section === 'achievements' && <StatusNotice icon={Trophy} title="Obiettivi non collegati" text="Il progetto non dispone ancora di un catalogo o di progressi degli obiettivi da mostrare." />}
      {section === 'credits' && (
        <>
          <div className="credit-balance"><Coins size={27} /><span><small>Saldo mostrato dall’interfaccia attuale</small><strong>{Number.isFinite(credits) ? credits.toLocaleString('it-IT') : 'Non disponibile'}</strong></span></div>
          <p className="profile-footnote">Il saldo attuale deriva dai dati esposti dall’interfaccia e dalle ricompense locali delle partite; non è disponibile un saldo/registro crediti backend dedicato.</p>
          {completed.some((challenge) => Number.isFinite(challenge.result?.rewards?.amount)) ? (
            <div className="match-history">
              {completed.filter((challenge) => Number.isFinite(challenge.result?.rewards?.amount)).map((challenge) => (
                <div className="match-history-row" key={challenge.id}>
                  <Coins size={17} className="credit-row-icon" /><span className="match-history-copy"><strong>Ricompensa partita</strong><small>{challenge.opponentName}</small></span>
                  <b>+{challenge.result.rewards.amount.toLocaleString('it-IT')}</b>
                </div>
              ))}
            </div>
          ) : <p className="empty profile-empty">Nessuna ricompensa registrata nello storico reale. Lo storico delle spese non è disponibile.</p>}
        </>
      )}
      {section === 'privacy' && (
        <div className="privacy-details">
          <div><strong>ID giocatore</strong><span>{user.id}</span></div>
          <div><strong>Email account</strong><span>{user.email}</span></div>
          <div><strong>Ruolo account</strong><span>{user.role}</span></div>
          <div><strong>Data di registrazione</strong><span>{user.registrationDate ? formatRegistrationDate(user.registrationDate) : 'Non disponibile'}</span></div>
          <StatusNotice icon={Shield} title="Funzioni non disponibili" text="La modifica della password e le preferenze di privacy non sono ancora collegate a funzioni backend." />
          <button className="btn-logout account-delete-button" disabled={deleteBusy} onClick={removeAccount}><Trash2 size={18} /> {deleteBusy ? 'ELIMINAZIONE…' : 'ELIMINA ACCOUNT'}</button>
          {error && <RequestState status="error" error={error} />}
        </div>
      )}
    </Panel>
  )
}

function StatusNotice({ icon: Icon, title, text }) {
  return <div className="profile-notice"><Icon size={22} /><div><strong>{title}</strong><p>{text}</p></div></div>
}

function SettingsSection({ preferences, onManageAccount, onDelete }) {
  const { values, setValues, message, setMessage, save } = preferences
  const [deleteBusy, setDeleteBusy] = useState(false)
  const [deleteError, setDeleteError] = useState(null)
  const notificationItems = [
    ['gameNotifications', 'Notifiche di gioco'],
    ['challengeNotifications', 'Notifiche delle sfide'],
    ['friendNotifications', 'Notifiche di amicizia'],
  ]

  const removeAccount = async () => {
    if (!window.confirm('Vuoi eliminare il tuo account? L’operazione è irreversibile e terminerà la sessione.')) return
    setDeleteBusy(true)
    setDeleteError(null)
    try {
      await onDelete()
    } catch (error) {
      setDeleteError(error)
      setDeleteBusy(false)
    }
  }

  return (
    <Panel icon={Settings} title="IMPOSTAZIONI">
      <div className="settings-sections">
        <section className="settings-card">
          <div className="settings-card-title"><Volume2 size={21} /><div><h3>AUDIO</h3><p>Controlli pronti, non ancora collegati al sistema audio.</p></div></div>
          <VolumeSlider icon={Volume2} label="Volume generale" value={values.masterVolume} onChange={(value) => { setMessage(''); setValues((current) => ({ ...current, masterVolume: value })) }} />
          <VolumeSlider icon={Music2} label="Musica di sottofondo" value={values.musicVolume} onChange={(value) => { setMessage(''); setValues((current) => ({ ...current, musicVolume: value })) }} />
        </section>

        <section className="settings-card">
          <div className="settings-card-title"><Bell size={21} /><div><h3>NOTIFICHE</h3><p>Non collegate al servizio notifiche; preferenze salvate solo in questo browser.</p></div></div>
          <div className="settings-options">
            {notificationItems.map(([key, label]) => (
              <div className="settings-option" key={key}>
                <span>{label}</span>
                <button className={`toggle ${values[key] ? 'is-on' : ''}`} role="switch" aria-checked={values[key]} aria-label={label} onClick={() => { setMessage(''); setValues((current) => ({ ...current, [key]: !current[key] })) }}>
                  <span />
                </button>
              </div>
            ))}
          </div>
        </section>

        <section className="settings-card">
          <div className="settings-card-title"><Globe2 size={21} /><div><h3>LINGUA</h3><p>Le traduzioni aggiuntive non sono ancora disponibili.</p></div></div>
          <label className="language-select">Lingua dell’interfaccia
            <select value={values.language} onChange={(event) => { setMessage(''); setValues((current) => ({ ...current, language: event.target.value })) }}>
              <option value="it">Italiano</option>
            </select>
          </label>
        </section>

        <section className="settings-card settings-account-card">
          <div className="settings-card-title"><Shield size={21} /><div><h3>ALTRO</h3><p>Gestione dell’account e azioni importanti.</p></div></div>
          <button className="settings-option settings-account-row settings-account-action" onClick={onManageAccount}><span><strong>Gestione account</strong><small>Modifica nickname, email e avatar dalla sezione Profilo.</small></span><UserRound size={20} /><ChevronRight size={18} /></button>
          <button className="settings-option settings-account-row settings-account-action settings-delete-action" onClick={removeAccount} disabled={deleteBusy}><span><strong>{deleteBusy ? 'Eliminazione account…' : 'Eliminazione account'}</strong><small>La cancellazione è logica e richiede conferma esplicita.</small></span><Trash2 size={20} /><ChevronRight size={18} /></button>
        </section>
      </div>
      {message && <p className="settings-status" role="status">{message}</p>}
      {deleteError && <div className="settings-delete-error"><RequestState status="error" error={deleteError} /></div>}
      <button className="btn-primary settings-save-button" onClick={save}>SALVA MODIFICHE</button>
    </Panel>
  )
}

function VolumeSlider({ icon: Icon, label, value, onChange }) {
  return (
    <label className="volume-control">
      <span className="volume-label"><Icon size={18} />{label}<strong>{value}%</strong></span>
      <input type="range" min="0" max="100" step="1" value={value} aria-label={label} onChange={(event) => onChange(Number(event.target.value))} />
    </label>
  )
}

function formatRegistrationDate(value) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? 'Non disponibile' : date.toLocaleDateString('it-IT', { day: 'numeric', month: 'long', year: 'numeric' })
}

function historyOutcome(record, userId) {
  if (record.mode === 'PVE') {
    return record.outcome === 'VICTORY' ? 'win' : record.outcome === 'DEFEAT' ? 'loss' : record.outcome === 'DRAW' ? 'draw' : null
  }
  if (record.outcome === 'DRAW') return 'draw'
  const isPlayerA = record.playerAId === userId
  if (record.outcome === 'PLAYER_A_WIN') return isPlayerA ? 'win' : 'loss'
  if (record.outcome === 'PLAYER_B_WIN') return isPlayerA ? 'loss' : 'win'
  return null
}

export default function ProfileScreen({ settings = false, go = () => {}, credits = null, onResult }) {
  const { user, token, updateUser, logout, deleteOwnAccount } = useAuth()
  const [section, setSection] = useState('overview')
  const [publicProfile, setPublicProfile] = useState(null)
  const [history, setHistory] = useState([])
  const [historyLoading, setHistoryLoading] = useState(true)
  const [historyError, setHistoryError] = useState(null)
  const [dateError, setDateError] = useState(null)
  const [dateLoading, setDateLoading] = useState(false)
  const preferences = useLocalPreferences()
  const stats = useMemo(() => {
    const outcomes = history.map((record) => historyOutcome(record, user?.id)).filter(Boolean)
    const wins = outcomes.filter((outcome) => outcome === 'win').length
    const losses = outcomes.filter((outcome) => outcome === 'loss').length
    const draws = outcomes.filter((outcome) => outcome === 'draw').length
    return { wins, losses, draws, total: wins + losses + draws }
  }, [history, user?.id])

  useEffect(() => {
    if (!token || !user?.id) return
    const controller = new AbortController()
    setHistoryLoading(true)
    setHistoryError(null)
    getBattleHistory(token, controller.signal).then(async (records) => {
      if (controller.signal.aborted) return
      const enriched = await Promise.all(records.map(async (record) => {
        let opponentName = record.mode === 'PVE' ? 'Campagna' : 'Avversario non disponibile'
        let opponentAvatar = null
        if (record.mode !== 'PVE') {
          const opponentId = record.playerAId === user.id ? record.playerBId : record.playerAId
          if (Number.isInteger(opponentId) && opponentId > 0) {
            try {
              const profile = await getPublicProfile(opponentId, token, controller.signal)
              opponentName = profile.nickname
              opponentAvatar = profile.iconUrl
            } catch { /* keep neutral label when profile is unavailable */ }
          }
        }
        return { ...record, opponentName, opponentAvatar }
      }))
      if (!controller.signal.aborted) setHistory(enriched)
    }).catch((error) => {
      if (!controller.signal.aborted) setHistoryError(error)
    }).finally(() => {
      if (!controller.signal.aborted) setHistoryLoading(false)
    })
    return () => controller.abort()
  }, [token, user?.id])

  useEffect(() => {
    if (settings || !user?.id || !token || user.registrationDate) return
    const controller = new AbortController()
    setDateLoading(true)
    getPublicProfile(user.id, token, controller.signal)
      .then(setPublicProfile)
      .catch((error) => { if (error.name !== 'AbortError') setDateError(error) })
      .finally(() => { if (!controller.signal.aborted) setDateLoading(false) })
    return () => controller.abort()
  }, [settings, user?.id, user?.registrationDate, token])

  const profileUser = { ...user, registrationDate: user.registrationDate ?? publicProfile?.registrationDate }

  return (
    <main className="profile-page">
      {settings ? (
        <SettingsSection preferences={preferences} onManageAccount={() => go('profilo')} onDelete={deleteOwnAccount} />
      ) : section === 'overview' ? (
        <>
          <ProfileOverview user={profileUser} stats={stats} onSelect={(next) => next === 'settings' ? go('impostazioni') : setSection(next)} onLogout={logout} />
          {dateLoading && <p className="profile-footnote">Recupero data di registrazione…</p>}
          {dateError && <p className="profile-date-error">Data di registrazione non disponibile: {dateError.message}</p>}
        </>
      ) : (
        <ProfileSection
          section={section}
          user={profileUser}
          token={token}
          stats={stats}
          credits={credits}
          history={history}
          historyError={historyError}
          historyLoading={historyLoading}
          go={setSection}
          onDelete={deleteOwnAccount}
          onResult={onResult}
        />
      )}
    </main>
  )
}
