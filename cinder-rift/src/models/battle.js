// Motore di combattimento delle sfide (funzioni pure, nessuna dipendenza da React).
//
// Il regolamento allegato (PDF) fissa la struttura: 5 round, 5 creature per round (energia <= numero del round),
// 5 equipaggiamenti, mazzo da 30 carte. NON descrive però il calcolo del combattimento: le regole qui sotto sono
// quelle del mockup della schermata (Attacco / Difesa / PV / "Vittoria -2 PV") e vanno validate dal game design.
// Per cambiarle basta toccare le costanti e resolveDuel(): l'interfaccia legge solo il risultato.
//
// REGOLE
//  - Ogni giocatore parte con START_LIFE punti vita (PV).
//  - Round N: le 5 creature del round dei due mazzi si affrontano in ordine (slot 1 contro slot 1, ecc.).
//  - Scontro: danno al rivale = max(0, ATK mia - DIF rivale). I danni sono simultanei e tolgono PV.
//    Vince lo scontro chi infligge più danni (pari = pareggio). Esempio del mockup: ATK 4 vs DIF 2 => -2 PV.
//  - Equipaggiamento: il numero i del mazzo si usa nel round i (effetti in EQUIP_EFFECTS).
//  - Vince il round chi vince più scontri; a parità chi ha perso meno PV nel round; altrimenti pareggio.
//  - La sfida finisce quando un giocatore vince 3 round o resta a 0 PV; dopo 5 round vince chi ha più round, poi più PV.

export const START_LIFE = 40
export const ROUNDS = 5
export const CREATURES_PER_ROUND = 5
export const EQUIPMENT_PER_DECK = 5
export const ROUNDS_TO_WIN = 3

/** Effetti degli equipaggiamenti (bozze: il regolamento li lascia da definire). */
export const EQUIP_EFFECTS = {
  'equipment-001': { label: '+2 ATK alla prima creatura', first: { atk: 2 } },
  'equipment-002': { label: '+1 DIF a tutte le creature del round', all: { def: 1 } },
  'equipment-003': { label: 'Cura 4 PV a inizio round', heal: 4 },
  'equipment-004': { label: '+1 ATK a tutte le creature del round', all: { atk: 1 } },
  'equipment-005': { label: 'Infligge 4 PV all’avversario a inizio round', bomb: 4 },
}
export const effectOf = (card) => EQUIP_EFFECTS[card?.id] ?? null

/** Generatore pseudo-casuale con seme: stessa sfida => stesso mazzo avversario e stesso replay. */
export function rng(seed) {
  let a = seed >>> 0
  return () => {
    a = (a + 0x6d2b79f5) >>> 0
    let t = a
    t = Math.imul(t ^ (t >>> 15), t | 1)
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61)
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

/** Un mazzo è giocabile se ha 5 creature in ognuno dei 5 round (energia <= round) e 5 equipaggiamenti. */
export function deckProblems(deck) {
  const problems = []
  for (let r = 1; r <= ROUNDS; r++) {
    const cards = deck?.rounds?.[r] ?? []
    if (cards.length < CREATURES_PER_ROUND) problems.push(`Round ${r}: servono ${CREATURES_PER_ROUND} creature (ne hai ${cards.length}).`)
    if (cards.some((c) => Number(c.energy) > r)) problems.push(`Round ${r}: contiene creature con energia superiore al round.`)
  }
  const eq = deck?.equipment?.length ?? 0
  if (eq < EQUIPMENT_PER_DECK) problems.push(`Servono ${EQUIPMENT_PER_DECK} equipaggiamenti (ne hai ${eq}).`)
  return problems
}
export const isPlayable = (deck) => deckProblems(deck).length === 0

/** Statistiche di una creatura in un round dopo gli effetti dell'equipaggiamento. */
function statsFor(card, index, fx) {
  const atkBonus = (fx?.all?.atk ?? 0) + (index === 0 ? fx?.first?.atk ?? 0 : 0)
  const defBonus = (fx?.all?.def ?? 0) + (index === 0 ? fx?.first?.def ?? 0 : 0)
  return { atk: card.attack + atkBonus, def: card.defense + defBonus, atkBonus, defBonus }
}

export function resolveDuel(a, b) {
  const dmgToB = Math.max(0, a.atk - b.def)
  const dmgToA = Math.max(0, b.atk - a.def)
  const winner = dmgToB > dmgToA ? 'a' : dmgToA > dmgToB ? 'b' : 'draw'
  return { dmgToA, dmgToB, winner }
}

/** Gioca l'intera sfida. `a` = chi guarda (di solito il giocatore), `b` = avversario. */
export function resolveMatch(deckA, deckB) {
  const life = { a: START_LIFE, b: START_LIFE }
  const wins = { a: 0, b: 0 }
  const rounds = []
  const steps = [] // tutti gli scontri in ordine, per il replay
  let over = false

  for (let r = 1; r <= ROUNDS && !over; r++) {
    const eqA = deckA.equipment?.[r - 1] ?? null
    const eqB = deckB.equipment?.[r - 1] ?? null
    const fxA = effectOf(eqA) ?? {}
    const fxB = effectOf(eqB) ?? {}

    // Effetti a inizio round (cura e bomba)
    if (fxA.heal) life.a = Math.min(START_LIFE, life.a + fxA.heal)
    if (fxB.heal) life.b = Math.min(START_LIFE, life.b + fxB.heal)
    if (fxA.bomb) life.b = Math.max(0, life.b - fxA.bomb)
    if (fxB.bomb) life.a = Math.max(0, life.a - fxB.bomb)
    const lifeStart = { ...life }

    const duels = []
    const cardsA = deckA.rounds[r] ?? []
    const cardsB = deckB.rounds[r] ?? []
    for (let i = 0; i < CREATURES_PER_ROUND; i++) {
      if (life.a <= 0 || life.b <= 0) break
      const ca = cardsA[i]
      const cb = cardsB[i]
      if (!ca || !cb) break
      const sa = statsFor(ca, i, fxA)
      const sb = statsFor(cb, i, fxB)
      const res = resolveDuel(sa, sb)
      life.a = Math.max(0, life.a - res.dmgToA)
      life.b = Math.max(0, life.b - res.dmgToB)
      const duel = { round: r, index: i, a: { card: ca, ...sa }, b: { card: cb, ...sb }, ...res, lifeAfter: { ...life }, winsAfter: { ...wins }, lifeStart }
      duels.push(duel)
      steps.push(duel)
    }

    // Esito del round
    const duelWins = { a: duels.filter((d) => d.winner === 'a').length, b: duels.filter((d) => d.winner === 'b').length }
    let winner
    if (life.a <= 0 && life.b <= 0) winner = 'draw'
    else if (life.a <= 0) winner = 'b'
    else if (life.b <= 0) winner = 'a'
    else if (duelWins.a !== duelWins.b) winner = duelWins.a > duelWins.b ? 'a' : 'b'
    else {
      const lostA = lifeStart.a - life.a
      const lostB = lifeStart.b - life.b
      winner = lostA === lostB ? 'draw' : lostA < lostB ? 'a' : 'b'
    }
    if (winner === 'a') wins.a++
    if (winner === 'b') wins.b++
    if (duels.length) duels[duels.length - 1].winsAfter = { ...wins }
    else steps.length && (steps[steps.length - 1].winsAfter = { ...wins })

    rounds.push({
      n: r, winner, duels, duelWins, equipment: { a: eqA, b: eqB }, lifeStart, lifeEnd: { ...life },
      winsAfter: { ...wins }, damageToB: lifeStart.b - life.b, damageToA: lifeStart.a - life.a,
    })
    if (wins.a >= ROUNDS_TO_WIN || wins.b >= ROUNDS_TO_WIN || life.a <= 0 || life.b <= 0) over = true
  }

  let winner
  if (life.a <= 0 && life.b <= 0) winner = 'draw'
  else if (life.a <= 0) winner = 'b'
  else if (life.b <= 0) winner = 'a'
  else if (wins.a !== wins.b) winner = wins.a > wins.b ? 'a' : 'b'
  else winner = life.a === life.b ? 'draw' : life.a > life.b ? 'a' : 'b'

  return { winner, wins, life, rounds, steps, playedRounds: rounds.length }
}

/** Premi della sfida dal punto di vista del giocatore (`outcome`: 'win' | 'loss' | 'draw'). */
export function rewardsFor(outcome, mode) {
  const table = {
    ranked: { win: { points: 20, credits: 500 }, draw: { points: 5, credits: 200 }, loss: { points: 0, credits: 100 } },
    friendly: { win: { points: 0, credits: 150 }, draw: { points: 0, credits: 100 }, loss: { points: 0, credits: 50 } },
  }
  return table[mode]?.[outcome] ?? { points: 0, credits: 0 }
}

export const outcomeOf = (winner) => (winner === 'a' ? 'win' : winner === 'b' ? 'loss' : 'draw')
