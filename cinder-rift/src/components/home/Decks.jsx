import { BookCopy, ChevronRight, Hexagon, ArrowRight, Pencil } from 'lucide-react'
import Panel from '../ui/Panel.jsx'
import RequestState from '../ui/RequestState.jsx'
import { useDecks } from '../../hooks/useDecks.js'
import { factionColors } from '../../data/factions.js'

/** "I tuoi mazzi": elenco dei mazzi salvati sul server (GET /api/users/me/decks). Il server non assegna un nome ai mazzi. */
export default function Decks({ onManage, onEdit }) {
  const decks = useDecks()
  const list = decks.data ?? []
  return (
    <Panel icon={BookCopy} title="I TUOI MAZZI" link="TUTTI I MAZZI" onLink={onManage}>
      <RequestState status={decks.status} error={decks.error} retry={decks.retry} empty={decks.status === 'ready' && list.length === 0} emptyMessage="Non hai ancora nessun mazzo: creane uno nel Deck builder." />
      {decks.status === 'ready' && list.length > 0 && (
        <ul className="decks">
          {list.map((d) => (
            <li className="deck-row" key={d.id}>
              <button className="deck" onClick={() => onEdit(d.id)} title="Apri il mazzo nel Deck builder">
                <img className="deck-img" src="/img/symbol.png" alt="" />
                <Hexagon size={26} color={factionColors.mixed} />
                <span className="grow"><strong>Mazzo #{d.id}</strong><small>{d.cardCount} carte</small></span>
                {d.isChallengeable ? <span className="in-use">SFIDABILE</span> : <ChevronRight size={18} className="chev" />}
              </button>
              <button type="button" className="deck-edit" onClick={() => onEdit(d.id)} aria-label={`Modifica Mazzo #${d.id}`} title={`Modifica Mazzo #${d.id}`}>
                <Pencil size={16} />
              </button>
            </li>
          ))}
        </ul>
      )}
      <button className="btn-ghost" onClick={onManage}>GESTISCI I MAZZI <ArrowRight size={16} /></button>
    </Panel>
  )
}
