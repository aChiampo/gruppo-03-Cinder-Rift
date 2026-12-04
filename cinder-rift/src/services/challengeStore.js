// Archivio delle sfide (ricevute, inviate, storico) con persistenza in localStorage.
// Non esiste ancora un backend per le sfide: quando ci sarà, basterà sostituire le funzioni di questo file
// (stessa interfaccia: getState / subscribe / sendChallenge / acceptChallenge / declineChallenge / ...).
//
// Una sfida = { id, direction: 'received'|'sent', mode: 'ranked'|'friendly', opponent: {name, avatar, faction},
//               status: 'pending'|'completed'|'declined'|'cancelled', createdAt, respondAt?, resolvedAt?,
//               seed, myDeckId, myDeck, oppDeck, result? }
// Il resoconto completo non si salva: si ricalcola da myDeck/oppDeck con resolveMatch() (deterministico).
import { resolveMatch, outcomeOf, rewardsFor, isPlayable } from '../models/battle.js'
import { packDeck, unpackDeck, opponentDeckFor, playerByName, players } from '../data/playableDecks.js'

const KEY = 'cinder-rift.sfide.v1'
const HOUR = 3600 * 1000

const seedState = () => {
  const now = Date.now()
  const mk = (id, name, mode, hoursAgo) => {
    const p = playerByName(name)
    return { id, direction: 'received', mode, opponent: { name: p.name, avatar: p.avatar, faction: p.faction }, status: 'pending', createdAt: now - hoursAgo * HOUR, seed: 1000 + id * 17 }
  }
  return {
    seq: 4,
    earned: { credits: 0, points: 0 },
    challenges: [mk(1, 'Luca_Storm', 'ranked', 2), mk(2, 'ShadowPlayer', 'friendly', 5), mk(3, 'ZeroMind', 'ranked', 26)],
  }
}

function load() {
  try {
    const raw = JSON.parse(localStorage.getItem(KEY))
    if (raw && Array.isArray(raw.challenges)) return raw
  } catch { /* storage non disponibile o dati corrotti */ }
  return seedState()
}

let state = load()
const listeners = new Set()
const persist = () => { try { localStorage.setItem(KEY, JSON.stringify(state)) } catch { /* ignora */ } }
const commit = (next) => { state = next; persist(); listeners.forEach((l) => l()) }

export const getState = () => state
export const subscribe = (fn) => { listeners.add(fn); return () => listeners.delete(fn) }

export const getChallenge = (id) => state.challenges.find((c) => c.id === id) ?? null

/** Ricostruisce il resoconto completo di una sfida chiusa. `a` = io, `b` = avversario. */
export function matchOf(challenge) {
  if (!challenge?.myDeck || !challenge?.oppDeck) return null
  return resolveMatch(unpackDeck(challenge.myDeck), unpackDeck(challenge.oppDeck))
}

/** Gioca la sfida: genera il mazzo avversario, calcola il risultato, assegna i premi. */
function play(draft, challenge, myDeckObj) {
  const player = playerByName(challenge.opponent.name) ?? players[0]
  const oppDeck = opponentDeckFor(player, challenge.seed)
  const match = resolveMatch(myDeckObj, oppDeck)
  const outcome = outcomeOf(match.winner)
  const rewards = rewardsFor(outcome, challenge.mode)
  const closed = {
    ...challenge,
    status: 'completed',
    resolvedAt: Date.now(),
    myDeckId: myDeckObj.id,
    myDeckName: myDeckObj.name,
    myDeck: packDeck(myDeckObj),
    oppDeck: packDeck(oppDeck),
    result: { outcome, wins: match.wins, life: match.life, rounds: match.playedRounds, rewards },
  }
  draft.earned = { credits: draft.earned.credits + rewards.credits, points: draft.earned.points + rewards.points }
  draft.challenges = draft.challenges.map((c) => (c.id === challenge.id ? closed : c))
  return closed
}

/** Accetta una sfida ricevuta con il mazzo scelto e la gioca subito. */
export function acceptChallenge(id, deck) {
  const c = getChallenge(id)
  if (!c || c.status !== 'pending' || c.direction !== 'received') return null
  if (!deck || !Number.isInteger(deck.id) || !isPlayable(deck)) throw new Error('Seleziona un mazzo reale e sfidabile.')
  const draft = { ...state }
  const closed = play(draft, c, deck)
  commit(draft)
  return closed
}

export function declineChallenge(id) {
  const c = getChallenge(id)
  if (!c || c.status !== 'pending') return
  commit({ ...state, challenges: state.challenges.map((x) => (x.id === id ? { ...x, status: c.direction === 'sent' ? 'cancelled' : 'declined', resolvedAt: Date.now() } : x)) })
}

/** Invia una sfida a un giocatore (cercato per nome profilo). L'avversario risponde dopo qualche secondo. */
export function sendChallenge({ name, mode, deck }) {
  const p = playerByName(name)
  if (!p) throw new Error('Nessun giocatore con questo nome profilo.')
  if (!deck || !Number.isInteger(deck.id) || !isPlayable(deck)) throw new Error('Seleziona un mazzo reale e sfidabile.')
  if (state.challenges.some((c) => c.direction === 'sent' && c.status === 'pending' && c.opponent.name === p.name))
    throw new Error(`Hai già una sfida in attesa con ${p.name}.`)
  const id = state.seq
  const challenge = {
    id, direction: 'sent', mode, opponent: { name: p.name, avatar: p.avatar, faction: p.faction }, status: 'pending',
    createdAt: Date.now(), respondAt: Date.now() + 5000 + Math.floor(Math.random() * 7000),
    seed: Math.floor(Math.random() * 1e6), myDeckId: deck.id, myDeckName: deck.name, myDeck: packDeck(deck), accepts: Math.random() < 0.8,
  }
  commit({ ...state, seq: id + 1, challenges: [challenge, ...state.challenges] })
  return challenge
}

/** Fa rispondere gli avversari alle sfide inviate scadute. Restituisce gli eventi da mostrare (toast). */
export function processDue(now = Date.now()) {
  const due = state.challenges.filter((c) => c.direction === 'sent' && c.status === 'pending' && c.respondAt <= now)
  if (!due.length) return []
  const draft = { ...state }
  const events = []
  for (const c of due) {
    if (c.accepts) {
      if (!c.myDeck) {
        draft.challenges = draft.challenges.map((x) => (x.id === c.id ? { ...x, status: 'cancelled', resolvedAt: now } : x))
        events.push({ id: c.id, type: 'unavailable', name: c.opponent.name })
        continue
      }
      const closed = play(draft, c, unpackDeck(c.myDeck))
      events.push({ id: c.id, type: 'accepted', name: c.opponent.name, outcome: closed.result.outcome })
    } else {
      draft.challenges = draft.challenges.map((x) => (x.id === c.id ? { ...x, status: 'declined', resolvedAt: now } : x))
      events.push({ id: c.id, type: 'declined', name: c.opponent.name })
    }
  }
  commit(draft)
  return events
}

/** Una nuova sfida in arrivo da un giocatore a caso (per provare la scheda "Ricevute"). */
export function simulateIncoming() {
  const busy = new Set(state.challenges.filter((c) => c.direction === 'received' && c.status === 'pending').map((c) => c.opponent.name))
  const free = players.filter((p) => !busy.has(p.name))
  if (!free.length) return null
  const p = free[Math.floor(Math.random() * free.length)]
  const id = state.seq
  const challenge = { id, direction: 'received', mode: Math.random() < 0.6 ? 'ranked' : 'friendly', opponent: { name: p.name, avatar: p.avatar, faction: p.faction }, status: 'pending', createdAt: Date.now(), seed: Math.floor(Math.random() * 1e6) }
  commit({ ...state, seq: id + 1, challenges: [challenge, ...state.challenges] })
  return challenge
}

export function resetDemo() { commit(seedState()) }

export const timeAgo = (ts) => {
  const m = Math.max(0, Math.round((Date.now() - ts) / 60000))
  if (m < 1) return 'adesso'
  if (m < 60) return `${m} min fa`
  const h = Math.round(m / 60)
  if (h < 24) return h === 1 ? '1 ora fa' : `${h} ore fa`
  const d = Math.round(h / 24)
  return d === 1 ? '1 giorno fa' : `${d} giorni fa`
}
export const formatDate = (ts) => new Date(ts).toLocaleDateString('it-IT', { day: 'numeric', month: 'short', year: 'numeric' })
export const modeLabel = (m) => (m === 'ranked' ? 'Classificata' : 'Amichevole')
