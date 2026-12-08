import { useEffect, useState } from 'react'
import { ArrowLeft, X, Swords } from 'lucide-react'
import DeckPicker from './DeckPicker.jsx'
import { timeAgo, modeLabel } from '../../services/challengeStore.js'
import { rewardsFor } from '../../models/battle.js'
import { factionById } from '../../data/factions.js'
import { useChallengeableDecks } from '../../hooks/useChallengeableDecks.js'

/** Dettaglio di una sfida ricevuta: accetta con un mazzo oppure rifiuta. */
export default function ChallengeDetail({ challenge: c, user, onAccept, onDecline, onBack }) {
  const deckOptions = useChallengeableDecks()
  const [deckId, setDeckId] = useState(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const win = rewardsFor('win', c.mode)

  useEffect(() => {
    if (deckOptions.status !== 'ready') return
    setDeckId((current) => deckOptions.decks.some((deck) => deck.id === current)
      ? current
      : deckOptions.decks[0]?.id ?? null)
  }, [deckOptions.status, deckOptions.decks])

  const accept = async () => {
    if (!deckId || busy) return
    setBusy(true)
    setError('')
    try {
      const deck = await deckOptions.getPlayableDeck(deckId)
      onAccept(c, deck)
    } catch (cause) {
      setError(cause.message || 'Impossibile caricare il mazzo selezionato.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="gp-panel">
      <button className="gp-back" onClick={onBack}><ArrowLeft size={16} /> TORNA ALLE SFIDE</button>
      <h2 className="gp-h">Dettaglio sfida</h2>

      <div className="gp-versus">
        <div className="gp-who"><img className="avatar lg cyan" src={user.avatar} alt="" /><strong>{user.name}</strong><small>{user.rankingPoints ?? 0} punti</small></div>
        <div className="gp-vs">VS</div>
        <div className="gp-who"><img className="avatar lg red" src={c.opponent.avatar} alt="" /><strong>{c.opponent.name}</strong><small>{c.opponent.faction && factionById[c.opponent.faction] ? factionById[c.opponent.faction].label : 'Amico'} • {timeAgo(c.createdAt)}</small></div>
      </div>

      <ul className="gp-facts">
        <li><small>Modalità</small><b>{modeLabel(c.mode)}</b></li>
        <li><small>Formato</small><b>5 round · 3 vittorie</b></li>
        <li><small>Se vinci</small><b>+{win.points} punti · +{win.credits} crediti</b></li>
      </ul>

      <h3 className="gp-h3">Scegli il mazzo con cui accettare</h3>
      <DeckPicker
        decks={deckOptions.decks}
        status={deckOptions.status}
        error={deckOptions.error}
        retry={deckOptions.retry}
        value={deckId}
        onChange={setDeckId}
      />

      {error && <p className="gp-error" role="alert">{error}</p>}
      <div className="gp-actions two">
        <button className="btn-outline danger big" onClick={() => onDecline(c)}><X size={18} /> RIFIUTA</button>
        <button className="btn-primary" disabled={!deckId || busy || deckOptions.status !== 'ready'} onClick={accept}><Swords size={20} /> {busy ? 'CARICAMENTO…' : 'ACCETTA E GIOCA'}</button>
      </div>
    </section>
  )
}
