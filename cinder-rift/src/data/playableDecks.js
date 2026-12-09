// Mazzi giocabili (5 round x 5 creature + 5 equipaggiamenti) costruiti dalle carte di esempio.
// I mazzi dell'avversario vengono generati con un seme, così ogni sfida ha un avversario diverso ma riproducibile.
import { mockCards } from './mockCards.js'
import { rng, ROUNDS, CREATURES_PER_ROUND, EQUIPMENT_PER_DECK, isPlayable } from '../models/battle.js'
import { decks as deckSummaries } from './decks.js'

export const allCreatures = mockCards.creatures
export const allEquipment = mockCards.equipments
const byId = Object.fromEntries([...allCreatures, ...allEquipment].map((c) => [c.id, c]))
export const cardById = (id) => byId[id] ?? null

// id fazione del progetto -> nome usato nelle carte di esempio
export const FACTION_NAME = { cyborg: 'Cyborg', radioattivi: 'Mutante', sapiens: 'Sapiens', cultisti: 'Cultista', alieni: 'Alieno' }

/** Costruisce un mazzo: nei round alti entrano le creature più forti, la fazione preferita ha un bonus. */
export function buildDeck({ faction = null, seed = 1, jitter = 2, factionBonus = 4 }) {
  const rand = rng(seed)
  const preferred = FACTION_NAME[faction]
  const rounds = {}
  for (let r = 1; r <= ROUNDS; r++) {
    rounds[r] = allCreatures
      .filter((c) => c.energy <= r)
      .map((c) => ({ c, score: c.attack + c.defense + (c.faction === preferred ? factionBonus : 0) + rand() * jitter }))
      .sort((x, y) => y.score - x.score)
      .slice(0, CREATURES_PER_ROUND)
      .map((x) => x.c)
      // dentro il round: le creature più deboli aprono, le più forti chiudono (ordine di schieramento)
      .sort((x, y) => x.attack + x.defense - (y.attack + y.defense))
  }
  const equipment = allEquipment
    .map((e) => ({ e, k: rand() }))
    .sort((x, y) => x.k - y.k)
    .slice(0, EQUIPMENT_PER_DECK)
    .map((x) => x.e)
  return { rounds, equipment }
}

export const deckPower = (deck) =>
  [...Object.values(deck.rounds).flat(), ...deck.equipment].reduce((s, c) => s + (Number(c.power) || 0), 0)

// ---- Mazzi del giocatore: gli stessi 5 della Home + (se salvato) quello creato nel deck builder ----
export const presetDecks = deckSummaries.map((d, i) => ({
  id: d.id, name: d.name, img: d.img, faction: d.faction, custom: false,
  ...buildDeck({ faction: d.faction === 'mixed' ? null : d.faction, seed: 100 + i * 7, jitter: 0.5, factionBonus: 3 }),
}))

const CUSTOM_KEY = 'cinder-rift.mazzi-personalizzati.v2'
const LEGACY_CUSTOM_KEY = 'cinder-rift.mazzo-personalizzato.v1'

function readCustomDeckRecords() {
  const raw = localStorage.getItem(CUSTOM_KEY)
  if (raw !== null) {
    const records = JSON.parse(raw)
    if (!Array.isArray(records)) throw new Error('Archivio dei mazzi personalizzati non valido.')
    return records
  }

  const legacyRaw = localStorage.getItem(LEGACY_CUSTOM_KEY)
  if (!legacyRaw) return []
  const legacy = JSON.parse(legacyRaw)
  return [{
    id: 'personalizzato',
    name: 'Mazzo Personalizzato',
    rounds: legacy.rounds ?? {},
    equipment: legacy.equipment ?? [],
  }]
}

function hydrateCustomDeck(record) {
  return {
    id: record.id,
    name: record.name,
    img: '/img/deck-cyborg.jpg',
    faction: 'mixed',
    custom: true,
    rounds: Object.fromEntries(Array.from({ length: ROUNDS }, (_, i) => [
      i + 1,
      (record.rounds?.[i + 1] ?? []).map(cardById).filter(Boolean),
    ])),
    equipment: (record.equipment ?? []).map(cardById).filter(Boolean),
  }
}

export function loadCustomDecks() {
  try {
    return readCustomDeckRecords().filter((deck) => deck?.id && deck?.name).map(hydrateCustomDeck)
  } catch (error) {
    console.error('Impossibile caricare i mazzi salvati.', error)
    return []
  }
}

/** Salva o aggiorna un mazzo del deck builder usando solo gli id delle carte. */
export function saveCustomDeck({ id, name, roundCreatures, selectedEquipment }) {
  const deckId = id ?? `custom-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
  const trimmedName = String(name ?? '').trim()
  if (!trimmedName) throw new Error('Inserisci un nome per il mazzo.')

  const records = readCustomDeckRecords()
  const saved = {
    id: deckId,
    name: trimmedName,
    rounds: Object.fromEntries(Array.from({ length: ROUNDS }, (_, i) => [
      i + 1,
      (roundCreatures[i + 1] ?? []).map((card) => card.id),
    ])),
    equipment: selectedEquipment.map((card) => card.id),
  }
  const existingIndex = records.findIndex((deck) => deck.id === deckId)
  if (existingIndex < 0) records.push(saved)
  else records[existingIndex] = saved
  localStorage.setItem(CUSTOM_KEY, JSON.stringify(records))
  return hydrateCustomDeck(saved)
}

export const getMyDecks = () => {
  const customDecks = loadCustomDecks()
  const customById = new Map(customDecks.map((deck) => [deck.id, deck]))
  const presetIds = new Set(presetDecks.map((deck) => deck.id))
  return [
    ...presetDecks.map((deck) => customById.get(deck.id) ?? deck),
    ...customDecks.filter((deck) => !presetIds.has(deck.id)),
  ]
}
/** Serializza/ricostruisce un mazzo (per salvarlo dentro la sfida). */
export const packDeck = (d) => ({
  rounds: Object.fromEntries(Object.entries(d.rounds).map(([r, cards]) => [r, cards.map((card) => ({ ...card }))])),
  equipment: d.equipment.map((card) => ({ ...card })),
})
const unpackCard = (card) => (typeof card === 'string' ? cardById(card) : card)
export const unpackDeck = (p) => ({
  rounds: Object.fromEntries(Object.entries(p.rounds).map(([r, cards]) => [r, cards.map(unpackCard).filter(Boolean)])),
  equipment: p.equipment.map(unpackCard).filter(Boolean),
})

// ---- Giocatori che si possono sfidare (nome profilo univoco) ----
export const players = [
  { name: 'Luca_Storm', avatar: '/img/avatar-cyborg.jpg', faction: 'cyborg', level: 7 },
  { name: 'ShadowPlayer', avatar: '/img/avatar-cultisti.jpg', faction: 'cultisti', level: 5 },
  { name: 'ZeroMind', avatar: '/img/avatar-alieni.jpg', faction: 'alieni', level: 9 },
  { name: 'NovaKnight', avatar: '/img/avatar-sapiens.jpg', faction: 'sapiens', level: 4 },
  { name: 'Ash_Walker', avatar: '/img/avatar-radioattivi.jpg', faction: 'radioattivi', level: 6 },
  { name: 'VexHalcyon', avatar: '/img/avatar-cultisti.jpg', faction: 'cultisti', level: 11 },
  { name: 'Orion_Kid', avatar: '/img/avatar-alieni.jpg', faction: 'alieni', level: 2 },
  { name: 'Mira.77', avatar: '/img/avatar-sapiens.jpg', faction: 'sapiens', level: 8 },
]
export const playerByName = (name) => players.find((p) => p.name.toLowerCase() === String(name).trim().toLowerCase()) ?? null

export const opponentDeckFor = (player, seed) =>
  buildDeck({ faction: player.faction, seed, jitter: 2 + (player.level % 3), factionBonus: 3 })

export { isPlayable }
