import { Check, AlertTriangle, Pencil } from 'lucide-react'
import { deckProblems, isPlayable } from '../../models/battle.js'
import { deckPower } from '../../data/playableDecks.js'

/** Elenco dei propri mazzi: solo quelli completi si possono scegliere. */
export default function DeckPicker({ decks, value, onChange, onEdit }) {
  return (
    <ul className="gp-decks" role="radiogroup" aria-label="Scegli il mazzo">
      {decks.map((d) => {
        const ok = isPlayable(d)
        const problems = deckProblems(d)
        return (
          <li key={d.id}>
            <div className="gp-deck-row">
              <button
                type="button" role="radio" aria-checked={value === d.id} disabled={!ok}
                className={`gp-deck ${value === d.id ? 'on' : ''}`} onClick={() => onChange(d.id)}
                title={ok ? '' : problems.join(' ')}
              >
                <img src={d.img} alt="" />
                <span className="grow"><strong>{d.name}</strong><small>30 carte • {deckPower(d)} PT</small></span>
                {ok ? (value === d.id ? <Check size={18} /> : <span className="gp-tag ok">VALIDO</span>) : <span className="gp-tag bad"><AlertTriangle size={13} /> INCOMPLETO</span>}
              </button>
              {onEdit && (
                <button
                  type="button"
                  className="gp-deck-edit"
                  onClick={() => onEdit(d.id)}
                  aria-label={`Modifica ${d.name}`}
                  title={`Modifica ${d.name}`}
                >
                  <Pencil size={16} />
                </button>
              )}
            </div>
          </li>
        )
      })}
    </ul>
  )
}
