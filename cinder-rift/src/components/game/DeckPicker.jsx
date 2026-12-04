import RequestState from '../ui/RequestState.jsx'

/** Elenco dei mazzi personali che l'API dichiara sfidabili. */
export default function DeckPicker({ decks, status, error, retry, value, onChange }) {
  return (
    <>
      <RequestState
        status={status}
        error={error}
        retry={retry}
        empty={status === 'ready' && decks.length === 0}
        emptyMessage="Non hai mazzi sfidabili. Crea e valida un mazzo nel Deck builder."
      />
      {status === 'ready' && decks.length > 0 && (
        <ul className="gp-decks" role="radiogroup" aria-label="Scegli il mazzo">
          {decks.map((d) => (
            <li key={d.id}>
              <button
                type="button" role="radio" aria-checked={value === d.id}
                className={`gp-deck ${value === d.id ? 'on' : ''}`} onClick={() => onChange(d.id)}
              >
                <span className="grow"><strong>{d.name}</strong><small>{d.cardCount} carte</small></span>
                <span className="gp-tag ok">SFIDABILE</span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </>
  )
}
