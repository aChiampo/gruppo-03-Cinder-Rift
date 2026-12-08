import { Eye, ArrowRight, CalendarClock, Clock, Trophy } from 'lucide-react'
import Panel from '../ui/Panel.jsx'

export default function LastMatch({ match: m, error, onDetails }) {
  if (error) {
    return (
      <Panel icon={Trophy} title="ULTIMA SFIDA">
        <p className="empty">Impossibile caricare lo storico: {error.message}</p>
      </Panel>
    )
  }
  if (m === undefined) {
    return (
      <Panel icon={Trophy} title="ULTIMA SFIDA">
        <p className="empty">Caricamento dello storico…</p>
      </Panel>
    )
  }
  if (m === null) {
    return (
      <Panel icon={Trophy} title="ULTIMA SFIDA">
        <p className="empty">Non hai ancora completato nessuna sfida</p>
      </Panel>
    )
  }
  return (
    <Panel icon={Trophy} title="ULTIMA SFIDA">
      <div className="match">
        <div className="player">
          <img className="avatar lg cyan" src={m.me.avatar} alt="" />
          <div><strong>{m.me.name}</strong><span className={`win ${m.result === "SCONFITTA" ? "lose" : ""}`}>{m.result}</span></div>
        </div>
        <div className="score"><b>VS</b>{m.score && <em>{m.score}</em>}<small>{m.rounds ? `(${m.rounds} round)` : 'Risultato completato'}</small></div>
        <div className="player right">
          <div><strong>{m.opponent.name}</strong></div>
          <img className="avatar lg red" src={m.opponent.avatar} alt="" />
        </div>
      </div>
      <button className="btn-ghost" onClick={onDetails}><Eye size={18} /> VEDI DETTAGLI <ArrowRight size={16} /></button>
      <div className="meta">
        <div><CalendarClock size={20} /><span><small>Data</small>{m.date}</span></div>
        <div><Clock size={20} /><span><small>Durata</small>{m.duration}</span></div>
        <div><Trophy size={20} /><span><small>Modalità</small>{m.mode}</span></div>
      </div>
    </Panel>
  )
}
