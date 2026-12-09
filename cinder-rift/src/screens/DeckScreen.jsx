import { useEffect, useMemo, useRef, useState } from 'react'
import { Plus, Trash2 } from 'lucide-react'
import CardFilters from '../components/deck-builder/CardFilters.jsx'
import CardCollection from '../components/deck-builder/CardCollection.jsx'
import RoundSelector from '../components/deck-builder/RoundSelector.jsx'
import RoundPanel from '../components/deck-builder/RoundPanel.jsx'
import SelectedEquipment from '../components/deck-builder/SelectedEquipment.jsx'
import AvailableEquipment from '../components/deck-builder/AvailableEquipment.jsx'
import DeckSummary from '../components/deck-builder/DeckSummary.jsx'
import DeckValidation from '../components/deck-builder/DeckValidation.jsx'
import RequestState from '../components/ui/RequestState.jsx'
import { useAuth } from '../context/AuthContext.jsx'
import { useDecks } from '../hooks/useDecks.js'
import { useDeckCollection } from '../hooks/useDeckCollection.js'
import { cardKey } from '../models/cards.js'
import { toBuilderCard, FACTION_LABEL, RARITY_LABEL } from '../models/cardApi.js'
import { cardFitsDestination, availableCopies, SLOTS_PER_GROUP } from '../models/deckBuilder.js'
import { createDeck, getDeck, saveDeck, renameDeck, deleteDeck } from '../services/deckService.js'

const ROUNDS = [1, 2, 3, 4, 5]
const factionOptions = ['Tutte', ...Object.values(FACTION_LABEL)]
const rarityOptions = ['Tutte', ...Object.values(RARITY_LABEL)]
const energyOptions = ['Tutte', '1', '2', '3', '4', '5']
const asDeckId = (value) => (Number.isInteger(Number(value)) && Number(value) > 0 ? Number(value) : null)
const entryOf = ({ cardId, cardArtId, destination }) => ({ cardId, cardArtId, destination })

/**
 * Deck builder collegato al backend (F05): mazzi e carte arrivano dal server.
 * `initial = { editDeckId }` (da Home) apre il mazzo indicato; senza parametri parte da un mazzo nuovo.
 * Il server salva solo carta + illustrazione + destinazione (ROUND1…ROUND5 / EQUIPMENT) e valida il mazzo a ogni salvataggio.
 */
export default function DeckScreen({ initial, toast = () => {} }) {
  const { token } = useAuth()
  const tokenRef = useRef(token)
  tokenRef.current = token
  const decks = useDecks()
  const collection = useDeckCollection()

  const [deckId, setDeckId] = useState(() => asDeckId(initial?.editDeckId)) // null = mazzo nuovo, non ancora salvato
  const [deckName, setDeckName] = useState('Mazzo')
  const [nameDirty, setNameDirty] = useState(false)
  const [entries, setEntries] = useState([]) // [{ cardId, cardArtId, destination }]
  const [challengeable, setChallengeable] = useState(false)
  const [validation, setValidation] = useState(null) // risposta del server all'ultimo caricamento/salvataggio
  const [dirty, setDirty] = useState(false)
  const [loading, setLoading] = useState(Boolean(asDeckId(initial?.editDeckId)))
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)
  const [revision, setRevision] = useState(0)
  const loadedId = useRef(null)
  const lock = useRef(false)

  const [selectedType, setSelectedType] = useState('creature')
  const [search, setSearch] = useState('')
  const [factionFilter, setFactionFilter] = useState('Tutte')
  const [rarityFilter, setRarityFilter] = useState('Tutte')
  const [energyFilter, setEnergyFilter] = useState('Tutte')
  const [activeRound, setActiveRound] = useState(1)

  useEffect(() => {
    const previousTitle = document.title
    document.title = 'Deck — Cinder-Rift'
    return () => { document.title = previousTitle }
  }, [])

  // Carica dal server il mazzo selezionato (GET /api/decks/{id})
  useEffect(() => {
    if (deckId === null || loadedId.current === deckId) return
    const controller = new AbortController()
    setLoading(true); setError(null)
    getDeck(deckId, tokenRef.current, controller.signal)
      .then((value) => { if (!controller.signal.aborted) { apply(value); setLoading(false) } })
      .catch((err) => { if (!controller.signal.aborted) { setError(err); setLoading(false) } })
    return () => controller.abort()
  }, [deckId, revision])

  const apply = (value) => {
    loadedId.current = value.id
    setDeckId(value.id)
    setDeckName(value.name)
    setNameDirty(false)
    setEntries(value.entries.map(entryOf))
    setChallengeable(value.isChallengeable)
    setValidation(value.validation)
    setDirty(false)
  }

  // ---- carte possedute (GET /api/users/me/collections, tutte le pagine) ----
  const byKey = useMemo(() => new Map(collection.data.map((row) => [cardKey(row), row])), [collection.data])
  const creatures = useMemo(() => collection.data.filter((r) => r.type?.code === 'CREATURE').map(toBuilderCard), [collection.data])
  const equipments = useMemo(() => collection.data.filter((r) => r.type?.code === 'EQUIPMENT').map(toBuilderCard), [collection.data])
  const show = (entry) => {
    const row = byKey.get(cardKey(entry))
    if (row) return toBuilderCard(row)
    const equipment = entry.destination === 'EQUIPMENT' // carta non più posseduta: resta visibile e rimovibile
    return { id: cardKey(entry), type: equipment ? 'equipment' : 'creature', name: `Carta #${entry.cardId}`, energy: 0, power: 0 }
  }

  const roundCreatures = useMemo(
    () => Object.fromEntries(ROUNDS.map((r) => [r, entries.filter((e) => e.destination === `ROUND${r}`).map(show)])),
    [entries, byKey],
  )
  const selectedEquipment = useMemo(() => entries.filter((e) => e.destination === 'EQUIPMENT').map(show), [entries, byKey])
  const availableEquipments = useMemo(
    () => equipments.filter((card) => {
      const row = byKey.get(card.id)
      return row && availableCopies(row, entries) > 0
    }),
    [equipments, byKey, entries],
  )

  const filteredCards = useMemo(() => {
    const source = selectedType === 'creature' ? creatures : equipments
    return source.filter((card) => {
      const row = byKey.get(card.id)
      return row && availableCopies(row, entries) > 0 &&
        card.name.toLowerCase().includes(search.toLowerCase()) &&
        (factionFilter === 'Tutte' || card.faction === factionFilter) &&
        (rarityFilter === 'Tutte' || card.rarity === rarityFilter) &&
        (energyFilter === 'Tutte' || String(card.energy) === energyFilter)
    })
  }, [selectedType, creatures, equipments, search, factionFilter, rarityFilter, energyFilter, byKey, entries])

  // Conteggi mostrati nel riepilogo (le regole le applica il server)
  const summary = useMemo(() => {
    const all = [...ROUNDS.flatMap((r) => roundCreatures[r]), ...selectedEquipment]
    const count = (cards) => cards.reduce((acc, c) => ({ ...acc, [c.rarity]: (acc[c.rarity] ?? 0) + 1 }), { Comune: 0, Rara: 0, Epica: 0, Leggendaria: 0 })
    return {
      creatureCount: ROUNDS.reduce((n, r) => n + roundCreatures[r].length, 0),
      equipmentCount: selectedEquipment.length,
      totalPower: all.reduce((sum, c) => sum + (c.power || 0), 0),
      rarityCounts: count(ROUNDS.flatMap((r) => roundCreatures[r])),
      equipmentRarityCounts: count(selectedEquipment),
      roundValidation: ROUNDS.map((r) => ({ round: r, creatures: roundCreatures[r].length })),
    }
  }, [roundCreatures, selectedEquipment])

  const serverResult = useMemo(() => ({
    pending: !validation,
    errors: [
      ...(validation?.errors ?? []).map((v) => v.message),
    ],
    warnings: [
      ...(validation && dirty ? ['Modifiche non salvate: la verifica si riferisce all’ultimo salvataggio.'] : []),
      ...(validation?.warnings ?? []).map((v) => v.message),
    ],
  }), [validation, dirty])

  // ---- modifica del mazzo in costruzione ----
  const addCard = (card) => {
    const row = byKey.get(card.id)
    const destination = card.type === 'equipment' ? 'EQUIPMENT' : `ROUND${activeRound}`
    if (!row) return
    if (!cardFitsDestination(row, destination)) return toast('Questa creatura richiede più energia di quella del round selezionato.')
    if (entries.filter((e) => e.destination === destination).length >= SLOTS_PER_GROUP) return toast('Questo gruppo è completo: rimuovi una carta prima di aggiungerne un’altra.')
    if (availableCopies(row, entries) < 1) return toast('Hai già assegnato tutte le copie possedute di questa carta.')
    setEntries((current) => [...current, { cardId: row.cardId, cardArtId: row.cardArtId, destination }])
    setDirty(true)
  }
  const removeAt = (destination, index) => {
    let seen = -1
    setEntries((current) => current.filter((e) => e.destination !== destination || ++seen !== index))
    setDirty(true)
  }

  // ---- operazioni sul server ----
  const run = async (operation) => {
    if (lock.current) return
    lock.current = true; setBusy(true); setError(null)
    try { await operation() } catch (err) { setError(err) } finally { lock.current = false; setBusy(false) }
  }
  const confirmDiscard = () => (!dirty && !nameDirty) || window.confirm('Scartare le modifiche non salvate?')

  const startNew = () => {
    if (!confirmDiscard()) return
    loadedId.current = null
    setDeckId(null); setDeckName('Mazzo'); setNameDirty(false); setEntries([]); setChallengeable(false); setValidation(null); setDirty(false); setError(null); setLoading(false)
  }
  const selectDeck = (value) => {
    if (!confirmDiscard()) return
    if (value === '') return startNew()
    loadedId.current = null
    setDeckId(Number(value)); setDeckName(''); setNameDirty(false); setEntries([]); setValidation(null); setDirty(false)
  }
  // Un mazzo nuovo si crea (POST /api/users/me/decks) e poi si salva (PUT /api/decks/{id}) con le sue carte
  const save = () => run(async () => {
    let id = deckId
    const creating = id === null
    const renaming = nameDirty
    if (creating) {
      const created = await createDeck(tokenRef.current, deckName)
      id = created.id
      loadedId.current = id
      setDeckId(id)
      setDeckName(created.name)
      setNameDirty(false)
      setValidation(created.validation)
      setDirty(true)
    } else if (renaming) {
      const renamed = await renameDeck(id, deckName, tokenRef.current)
      setDeckName(renamed.name)
      setNameDirty(false)
      if (!dirty) setValidation(renamed.validation)
    }
    if (creating || dirty) {
      const saved = await saveDeck(id, entries, challengeable, tokenRef.current)
      apply(saved)
      decks.retry()
      toast(saved.isChallengeable ? 'Mazzo salvato e verificato: SFIDABILE.' : 'Mazzo salvato: NON SFIDABILE.')
    } else if (renaming) {
      decks.retry()
      toast('Nome del mazzo aggiornato.')
    }
  })
  const remove = () => run(async () => {
    if (!window.confirm(`Eliminare il Mazzo #${deckId}? L’operazione non si può annullare.`)) return
    await deleteDeck(deckId, tokenRef.current)
    loadedId.current = null
    setDeckId(null); setDeckName('Mazzo'); setNameDirty(false); setEntries([]); setChallengeable(false); setValidation(null); setDirty(false)
    decks.retry()
    toast('Mazzo eliminato.')
  })

  const editingDisabled = busy || loading
  const myDecks = decks.data ?? []
  const savedChallengeable = myDecks.find((deck) => deck.id === deckId)?.isChallengeable
  const validName = deckName.trim().length > 0 && deckName.trim().length <= 60
  const saveLabel = busy
    ? 'SALVATAGGIO E VERIFICA…'
    : deckId === null
      ? 'CREA E SALVA MAZZO'
      : nameDirty && !dirty
        ? 'SALVA NOME'
        : 'Salva e verifica'

  return (
    <div className="deck-builder-page">
      <main className="deck-builder-layout">
        <section className="deck-builder-panel deck-builder-panel--left">
          <div className="panel-header">
            <h2>COLLEZIONE CARTE</h2>
          </div>

          <div className="collection-tabs">
            <button type="button" className={selectedType === 'creature' ? 'active' : ''} onClick={() => setSelectedType('creature')}>Creature</button>
            <button type="button" className={selectedType === 'equipment' ? 'active' : ''} onClick={() => setSelectedType('equipment')}>Equipaggiamenti</button>
          </div>

          <CardFilters
            search={search} onSearchChange={setSearch}
            faction={factionFilter} onFactionChange={setFactionFilter}
            rarity={rarityFilter} onRarityChange={setRarityFilter}
            energy={energyFilter} onEnergyChange={setEnergyFilter}
            factionOptions={factionOptions} rarityOptions={rarityOptions} energyOptions={energyOptions}
          />

          {collection.status !== 'ready' ? (
            <RequestState status={collection.status} error={collection.error} retry={collection.retry} />
          ) : (
            <>
              <CardCollection
                cards={filteredCards}
                selectedType={selectedType}
                onSelectCard={editingDisabled ? () => {} : addCard}
                selectedIds={entries.filter((e) => e.destination === `ROUND${activeRound}`).map(cardKey)}
              />
              <div className="collection-total">{filteredCards.length} carte disponibili</div>
            </>
          )}
        </section>

        <section className="deck-builder-panel deck-builder-panel--center">
          <div className="panel-header">
            <h2>DECK BUILDER</h2>
          </div>

          <p className="deck-builder-panel__subtitle">Componi il tuo mazzo per i cinque round di battaglia.</p>

          <div className="deck-switcher">
            <label>
              <span>I tuoi mazzi</span>
              <select value={deckId ?? ''} onChange={(e) => selectDeck(e.target.value)} disabled={busy || decks.status === 'loading'}>
                <option value="">Nuovo mazzo (non salvato)</option>
                {myDecks.map((d) => <option key={d.id} value={d.id}>{d.name} · {d.cardCount} carte{d.isChallengeable ? ' · SFIDABILE' : ' · NON SFIDABILE'}</option>)}
              </select>
            </label>
            <button type="button" className="deck-switcher__new" onClick={startNew} disabled={busy}><Plus size={15} /> Nuovo</button>
          </div>
          <label className="deck-name-field" htmlFor="deck-name">
            <span>Nome del mazzo</span>
            <input
              id="deck-name"
              type="text"
              value={deckName}
              maxLength={60}
              placeholder="Inserisci un nome"
              disabled={editingDisabled}
              onChange={(event) => { setDeckName(event.target.value); setNameDirty(true) }}
            />
            <small>Da 1 a 60 caratteri. Il nome viene salvato con il mazzo.</small>
          </label>
          {decks.status === 'error' && <RequestState status="error" error={decks.error} retry={decks.retry} />}

          {error && <RequestState status="error" error={error} retry={deckId !== null && loadedId.current !== deckId ? () => setRevision((n) => n + 1) : undefined} />}
          {loading && <RequestState status="loading" />}

          <RoundSelector activeRound={activeRound} onChange={setActiveRound} />

          <RoundPanel
            cards={roundCreatures[activeRound] ?? []}
            roundNumber={activeRound}
            active
            invalidCardIds={[]}
            onAddSlot={() => setSelectedType('creature')}
            onRemoveCard={(slotIndex) => removeAt(`ROUND${activeRound}`, slotIndex)}
          />

          <SelectedEquipment
            equipment={selectedEquipment}
            onRemove={(slotIndex) => removeAt('EQUIPMENT', slotIndex)}
            onAddSlot={() => setSelectedType('equipment')}
          />

          <AvailableEquipment
            equipment={availableEquipments}
            onSelect={(card) => { if (editingDisabled) return; setSelectedType('equipment'); addCard(card) }}
          />
        </section>

        <section className="deck-builder-panel deck-builder-panel--right">
          <DeckSummary
            validation={summary}
            onVerify={save}
            verifyLabel={saveLabel}
            verifyDisabled={busy || loading || !validName || (deckId !== null && !dirty && !nameDirty)}
          />
          <DeckValidation validation={serverResult} />
          <div className={`deck-automatic-status ${dirty || nameDirty ? 'pending' : savedChallengeable ? 'valid' : 'invalid'}`} role="status">
            {dirty ? 'STATO: DA VERIFICARE' : nameDirty ? 'NOME: DA SALVARE' : savedChallengeable ? 'STATO: SFIDABILE' : 'STATO: NON SFIDABILE'}
          </div>
          <label className="deck-challengeable">
            <input type="checkbox" checked={challengeable} disabled={editingDisabled} onChange={(e) => { setChallengeable(e.target.checked); setDirty(true) }} />
            <span>Rendi il mazzo sfidabile (richiede un mazzo completo)</span>
          </label>
          {deckId !== null && (
            <button type="button" className="deck-danger" onClick={remove} disabled={busy}><Trash2 size={16} /> Elimina mazzo</button>
          )}
        </section>
      </main>
    </div>
  )
}
