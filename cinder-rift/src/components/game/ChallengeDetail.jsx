import { useMemo, useState } from 'react'
import { ArrowLeft, X, Swords } from 'lucide-react'
import DeckPicker from './DeckPicker.jsx'
import { getMyDecks, isPlayable } from '../../data/playableDecks.js'
import { timeAgo, modeLabel } from '../../services/challengeStore.js'
import { rewardsFor } from '../../models/battle.js'
import { factionById } from '../../data/factions.js'

/** Dettaglio di una sfida ricevuta: accetta con un mazzo oppure rifiuta. */
export default function ChallengeDetail({ challenge: c, user, activeDeckId, onAccept, onDecline, onBack, onEditDeck }) {
  const decks = useMemo(getMyDecks, [])
  const [deckId, setDeckId] = useState(() => (isPlayable(decks.find((d) => d.id === activeDeckId) ?? {}) ? activeDeckId : decks.find(isPlayable)?.id))
  const win = rewardsFor('win', c.mode)

  return (
    <section className="gp-panel">
      <button className="gp-back" onClick={onBack}><ArrowLeft size={16} /> TORNA ALLE SFIDE</button>
      <h2 className="gp-h">Dettaglio sfida</h2>

      <div className="gp-versus">
        <div className="gp-who"><img className="avatar lg cyan" src={user.avatar} alt="" /><strong>{user.name}</strong><small>{user.rankingPoints ?? 0} punti</small></div>
        <div className="gp-vs">VS</div>
        <div className="gp-who"><img className="avatar lg red" src={c.opponent.avatar} alt="" /><strong>{c.opponent.name}</strong><small>{factionById[c.opponent.faction].label} • {timeAgo(c.createdAt)}</small></div>
      </div>

      <ul className="gp-facts">
        <li><small>Modalità</small><b>{modeLabel(c.mode)}</b></li>
        <li><small>Formato</small><b>5 round · 3 vittorie</b></li>
        <li><small>Se vinci</small><b>+{win.points} punti · +{win.credits} crediti</b></li>
      </ul>

      <h3 className="gp-h3">Scegli il mazzo con cui accettare</h3>
      <DeckPicker decks={decks} value={deckId} onChange={setDeckId} onEdit={onEditDeck} />

      <div className="gp-actions two">
        <button className="btn-outline danger big" onClick={() => onDecline(c)}><X size={18} /> RIFIUTA</button>
        <button className="btn-primary" disabled={!deckId} onClick={() => onAccept(c, deckId)}><Swords size={20} /> ACCETTA E GIOCA</button>
      </div>
    </section>
  )
}
