import { useMemo, useState } from 'react'
import { Search, Send, ArrowLeft, UserX, Flame, Handshake } from 'lucide-react'
import DeckPicker from './DeckPicker.jsx'
import { players, playerByName, getMyDecks, isPlayable } from '../../data/playableDecks.js'
import { factionById } from '../../data/factions.js'

export default function NewChallenge({ activeDeckId, onSend, onBack, onEditDeck }) {
  const decks = useMemo(getMyDecks, [])
  const [query, setQuery] = useState('')
  const [target, setTarget] = useState(null)
  const [mode, setMode] = useState('friendly')
  const [deckId, setDeckId] = useState(() => (isPlayable(decks.find((d) => d.id === activeDeckId) ?? {}) ? activeDeckId : decks.find(isPlayable)?.id))
  const [error, setError] = useState('')

  const q = query.trim().toLowerCase()
  const results = q ? players.filter((p) => p.name.toLowerCase().includes(q)) : players
  const exact = playerByName(query)

  const send = () => {
    try { onSend({ name: target.name, mode, deckId }) } catch (e) { setError(e.message) }
  }

  return (
    <section className="gp-panel">
      <button className="gp-back" onClick={onBack}><ArrowLeft size={16} /> TORNA ALLE SFIDE</button>
      <h2 className="gp-h">Nuova sfida</h2>
      <p className="gp-sub">Cerca un giocatore per nome profilo (è univoco), scegli la modalità e il mazzo con cui giocare.</p>

      <div className="gp-new-grid">
        <div>
          <h3 className="gp-h3">1 · Avversario</h3>
          <label className="gp-search">
            <Search size={18} />
            <input value={query} onChange={(e) => { setQuery(e.target.value); setError('') }} placeholder="Nome profilo (es. ZeroMind)" aria-label="Nome profilo" />
          </label>
          <ul className="gp-players">
            {results.map((p) => (
              <li key={p.name}>
                <button className={`gp-player ${target?.name === p.name ? 'on' : ''}`} onClick={() => { setTarget(p); setError('') }}>
                  <img className="avatar" src={p.avatar} alt="" />
                  <span className="grow"><strong>{p.name}</strong><small>Livello {p.level} • {factionById[p.faction].label}</small></span>
                </button>
              </li>
            ))}
            {results.length === 0 && (
              <li className="gp-nores"><UserX size={20} /> Nessun giocatore con il nome «{query.trim()}».</li>
            )}
          </ul>
          {q && !exact && results.length > 0 && <small className="gp-hint">Seleziona un giocatore dall’elenco.</small>}
        </div>

        <div>
          <h3 className="gp-h3">2 · Modalità</h3>
          <div className="gp-modes">
            <button className={mode === 'friendly' ? 'on' : ''} onClick={() => setMode('friendly')}>
              <Handshake size={22} /><span><strong>Amichevole</strong><small>Nessun punto classifica</small></span>
            </button>
            <button className={mode === 'ranked' ? 'on' : ''} onClick={() => setMode('ranked')}>
              <Flame size={22} /><span><strong>Classificata</strong><small>+20 punti se vinci</small></span>
            </button>
          </div>

          <h3 className="gp-h3">3 · Il tuo mazzo</h3>
          <DeckPicker decks={decks} value={deckId} onChange={setDeckId} onEdit={onEditDeck} />
        </div>
      </div>

      {error && <p className="gp-error" role="alert">{error}</p>}
      <div className="gp-actions">
        <button className="btn-primary" disabled={!target || !deckId} onClick={send}>
          <Send size={20} /> {target ? `INVIA SFIDA A ${target.name.toUpperCase()}` : 'SCEGLI UN AVVERSARIO'}
        </button>
      </div>
    </section>
  )
}
