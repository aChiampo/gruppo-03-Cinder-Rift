import { useRef, useState } from 'react'
import { Swords, ScrollText } from 'lucide-react'
import Panel from '../components/ui/Panel.jsx'
import RequestState from '../components/ui/RequestState.jsx'
import { useDecks } from '../hooks/useDecks.js'
import { useAuth } from '../context/AuthContext.jsx'
import { playPve } from '../services/battleService.js'

const CAMPAIGN_STAGES = [
  { id: '1', name: 'Vance-Meridian Consortium' },
  { id: '2', name: 'SENTINEL' },
  { id: '3', name: 'Second Dawn' },
  { id: '4', name: 'Atomic Eclipse' },
  { id: '5', name: 'The Harvest' },
]
const deckLabel = (deck) => deck.name === `Mazzo #${deck.id}` ? 'Mazzo senza nome' : deck.name

/** Campagna PvE: POST /api/battle/pve/{stageId} con il mazzo scelto; il risultato si apre in BattleResultScreen. */
export default function BattleScreen({ result, onResult, go }) {
  const decks = useDecks()
  const { token } = useAuth()
  const [deckId, setDeckId] = useState('')
  const [stage, setStage] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)
  const lock = useRef(false)
  const submit = async (event) => {
    event.preventDefault()
    if (lock.current) return
    lock.current = true
    setBusy(true); setError(null)
    try { onResult(await playPve(stage, deckId, token)) }
    catch (err) { setError(err) }
    finally { setBusy(false); lock.current = false }
  }
  return <main className="page-stack">
    <div className="page-heading"><h1><Swords /> CAMPAGNA</h1><p>Scegli un mazzo e affronta la campagna.</p></div>
    <Panel icon={Swords} title="NUOVA BATTAGLIA PvE">
      <RequestState status={decks.status} error={decks.error} retry={decks.retry} empty={decks.status === 'ready' && !decks.data?.length} emptyMessage="Crea un mazzo prima di iniziare una battaglia." />
      {decks.status === 'ready' && !!decks.data?.length && <form className="form-grid" onSubmit={submit}>
        <label>Mazzo<select required value={deckId} onChange={(e) => setDeckId(e.target.value)} disabled={busy}><option value="">Seleziona un mazzo</option>{decks.data.map((deck) => <option key={deck.id} value={deck.id}>{deckLabel(deck)} - {deck.cardCount} {deck.cardCount === 1 ? 'carta' : 'carte'}</option>)}</select></label>
        <label>Stage<select required value={stage} onChange={(e) => setStage(e.target.value)} disabled={busy}><option value="">Seleziona uno stage</option>{CAMPAIGN_STAGES.map((campaignStage) => <option key={campaignStage.id} value={campaignStage.id}>{campaignStage.id}-{campaignStage.name}</option>)}</select></label>
        <button className="btn-primary" disabled={busy || !deckId}>{busy ? 'SIMULAZIONE IN CORSO…' : 'INIZIA BATTAGLIA'}</button>
      </form>}
      {error && <RequestState status="error" error={error} />}
      {error && <p className="hint">Controlla lo stato e il mazzo prima di avviare una nuova battaglia. Le richieste non vengono ripetute automaticamente dopo errori di rete.</p>}
      <button className="btn-ghost" onClick={() => go('deck')}>GESTISCI I MAZZI</button>
    </Panel>
    {result && <section className="panel battle-latest"><h2><ScrollText size={22} /> Ultimo risultato della sessione</h2><p>{result.stageTitle}</p><button className="btn-ghost" onClick={() => go('risultato-battaglia')}>VEDI RISULTATO E ROUND</button></section>}
  </main>
}
