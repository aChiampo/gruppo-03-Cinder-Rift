import { useMemo, useState } from 'react'
import { Inbox, Send, History, Swords, Clock, ChevronRight, X, Trophy } from 'lucide-react'
import { timeAgo, formatDate, modeLabel } from '../../services/challengeStore.js'
import RequestState from '../ui/RequestState.jsx'

const TABS = [
  { id: 'received', label: 'Ricevute', icon: Inbox },
  { id: 'sent', label: 'Inviate', icon: Send },
  { id: 'history', label: 'Storico', icon: History },
]
const OUTCOME = {
  win: ['VITTORIA', 'win'],
  loss: ['SCONFITTA', 'loss'],
  draw: ['PAREGGIO', 'draw'],
  unknown: ['ESITO NON DISPONIBILE', 'muted'],
}
const historyModeLabel = (mode) => ({ RANKED: 'PVP', FRIENDLY: 'Amichevole', PVE: 'Campagna' }[mode] ?? 'Partita')

export default function ChallengeList({ challenges, history = [], historyStatus = 'ready', historyError, onRetryHistory, onOpen, onNew, onCancel }) {
  const [tab, setTab] = useState('received')

  const lists = useMemo(() => {
    const byDate = (a, b) => (b.resolvedAt ?? b.createdAt) - (a.resolvedAt ?? a.createdAt)
    return {
      received: challenges.filter((c) => c.direction === 'received' && c.status === 'pending').sort(byDate),
      sent: challenges.filter((c) => c.direction === 'sent' && c.status === 'pending').sort(byDate),
      history: [...history].sort(byDate),
    }
  }, [challenges, history])
  const items = lists[tab]

  return (
    <section className="gp-panel">
      <div className="gp-toolbar">
        <div className="gp-tabs" role="tablist">
          {TABS.map(({ id, label, icon: Icon }) => (
            <button key={id} role="tab" aria-selected={tab === id} className={tab === id ? 'on' : ''} onClick={() => setTab(id)}>
              <Icon size={18} /> {label}
              {id !== 'history' && lists[id].length > 0 && <b className="gp-count">{lists[id].length}</b>}
            </button>
          ))}
        </div>
        <button className="btn-primary gp-new" onClick={onNew}><Swords size={20} /> NUOVA SFIDA</button>
      </div>

      {tab === 'history' && historyStatus !== 'ready' && (
        <RequestState status={historyStatus} error={historyError} retry={onRetryHistory} />
      )}

      {items.length === 0 && (tab !== 'history' || historyStatus === 'ready') && (
        <div className="gp-empty">
          <Swords size={38} />
          <p>{tab === 'received' ? 'Nessuna sfida in attesa di risposta.' : tab === 'sent' ? 'Non hai sfide inviate in attesa.' : 'Non hai ancora giocato nessuna sfida.'}</p>
          <button className="btn-outline" onClick={onNew}>SFIDA UN GIOCATORE</button>
        </div>
      )}

      <ul className="gp-rows">
        {items.map((c) => {
          const done = tab === 'history' || c.status === 'completed'
          const [label, cls] = done
            ? OUTCOME[tab === 'history' ? c.outcome : c.result?.outcome] ?? OUTCOME.unknown
            : [{ declined: 'RIFIUTATA', cancelled: 'ANNULLATA' }[c.status], 'muted']
          return (
            <li key={c.id} className="gp-row">
              <img className="avatar" src={c.opponent.avatar} alt="" />
              <div className="grow">
                <strong>{c.opponent.name}</strong>
                <small>
                  {tab === 'history'
                    ? `Contro ${c.opponent.name} • ${historyModeLabel(c.mode)} • ${Number.isFinite(c.createdAt) ? formatDate(c.createdAt) : 'Data non disponibile'}`
                    : <>{c.direction === 'sent' ? 'Inviata a' : 'Ricevuta da'} {c.opponent.name} • {modeLabel(c.mode)} •{' '}
                      {c.status === 'pending' ? timeAgo(c.createdAt) : formatDate(c.resolvedAt ?? c.createdAt)}</>}
                </small>
              </div>

              {tab === 'history' && <span className={`gp-badge ${cls}`}>{label}</span>}
              {tab === 'history' && c.score && <span className="gp-score"><Trophy size={15} /> {c.score[0]} - {c.score[1]}</span>}

              {tab === 'received' && <button className="btn-outline" onClick={() => onOpen(c)}>RISPONDI <ChevronRight size={14} /></button>}
              {tab === 'sent' && (
                <>
                  <span className="gp-wait"><Clock size={15} /> In attesa di risposta…</span>
                  <button className="btn-outline danger" onClick={() => onCancel(c)} aria-label="Annulla sfida"><X size={14} /> ANNULLA</button>
                </>
              )}
              {tab === 'history' && done && <button className="btn-outline" onClick={() => onOpen(c)}>RESOCONTO <ChevronRight size={14} /></button>}
            </li>
          )
        })}
      </ul>

    </section>
  )
}
