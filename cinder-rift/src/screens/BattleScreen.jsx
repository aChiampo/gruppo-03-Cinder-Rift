import { useRef, useState } from 'react'
import { Swords, ScrollText } from 'lucide-react'
import Panel from '../components/ui/Panel.jsx'
import RequestState from '../components/ui/RequestState.jsx'
import { useDecks } from '../hooks/useDecks.js'
import { useAuth } from '../context/AuthContext.jsx'
import { playPve } from '../services/battleService.js'
import { CAMPAIGN_INTRO, CAMPAIGN_STAGES } from '../models/campaign.js'

const deckLabel = (deck) => deck.name === `Mazzo #${deck.id}` ? 'Mazzo senza nome' : deck.name

/** Starts the selected PvE stage and opens its report in BattleResultScreen. */
export default function BattleScreen({ result, onResult, go }) {
  const decks = useDecks()
  const { token } = useAuth()
  const [deckId, setDeckId] = useState('')
  const [stage, setStage] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)
  const lock = useRef(false)
  const selectedStage = CAMPAIGN_STAGES.find((item) => item.id === stage)
  const canBattle = !!selectedStage && !!deckId && decks.status === 'ready' && !busy
  const submit = async (event) => {
    event.preventDefault()
    if (lock.current || !canBattle) return
    lock.current = true
    setBusy(true); setError(null)
    try { onResult(await playPve(stage, deckId, token)) }
    catch (err) { setError(err) }
    finally { setBusy(false); lock.current = false }
  }
  return <main className="page-stack">
    <div className="page-heading"><h1><Swords /> CAMPAGNA</h1><p>Interrompi la rete di raccolta del Cobalt-137 e affronta il Sovereign.</p></div>
    <div className="campaign-layout">
      <Panel icon={ScrollText} title="THE COBALT SOVEREIGN" className="campaign-intro">
        {CAMPAIGN_INTRO.map((paragraph) => <p key={paragraph}>{paragraph}</p>)}
      </Panel>
      <Panel icon={Swords} title="NUOVA BATTAGLIA PvE">
        <RequestState status={decks.status} error={decks.error} retry={decks.retry} empty={decks.status === 'ready' && !decks.data?.length} emptyMessage="Crea un mazzo prima di iniziare una battaglia." />
        <form id="campaign-battle-form" className="form-grid campaign-form" onSubmit={submit}>
          <label>Stage<select required value={stage} onChange={(e) => { setStage(e.target.value); setError(null) }} disabled={busy} aria-controls="campaign-stage-details"><option value="">Seleziona uno stage</option>{CAMPAIGN_STAGES.map((campaignStage) => <option key={campaignStage.id} value={campaignStage.id}>{campaignStage.id} - {campaignStage.name}{campaignStage.finalBoss ? ' (Boss finale)' : ''}</option>)}</select></label>
          {decks.status === 'ready' && !!decks.data?.length && <label>Mazzo<select required value={deckId} onChange={(e) => setDeckId(e.target.value)} disabled={busy}><option value="">Seleziona un mazzo</option>{decks.data.map((deck) => <option key={deck.id} value={deck.id}>{deckLabel(deck)} - {deck.cardCount} {deck.cardCount === 1 ? 'carta' : 'carte'}</option>)}</select></label>}
          <div id="campaign-stage-details" className="campaign-stage" aria-live="polite" aria-atomic="true">
            {selectedStage && <section aria-labelledby="campaign-stage-title">
              <div className="campaign-stage__heading"><h3 id="campaign-stage-title">{selectedStage.name}</h3>{selectedStage.finalBoss && <span className="campaign-stage__badge">BOSS FINALE</span>}</div>
              <dl className="campaign-stage__meta"><div><dt>Area</dt><dd>{selectedStage.area}</dd></div><div><dt>Fazione</dt><dd>{selectedStage.faction}</dd></div><div><dt>Ruolo</dt><dd>{selectedStage.role}</dd></div></dl>
              <div className="campaign-stage__copy"><h4>Lore</h4><p>{selectedStage.lore}</p></div>
            </section>}
          </div>
          <button className="btn-ghost" type="button" onClick={() => go('deck')}>GESTISCI I MAZZI</button>
        </form>
        {error && <RequestState status="error" error={error} />}
        {error && <p className="hint">Controlla lo stato e il mazzo prima di avviare una nuova battaglia. Le richieste non vengono ripetute automaticamente dopo errori di rete.</p>}
        {selectedStage && <button className="btn-primary campaign-battle-submit" form="campaign-battle-form" type="submit" disabled={!canBattle}><Swords size={18} />{busy ? 'SIMULAZIONE IN CORSO…' : 'BATTAGLIA'}</button>}
      </Panel>
    </div>
    {result && <section className="panel battle-latest"><h2><ScrollText size={22} /> Ultimo risultato della sessione</h2><p>{result.stageTitle}</p><button className="btn-ghost" onClick={() => go('risultato-battaglia')}>VEDI RISULTATO E ROUND</button></section>}
  </main>
}
