import { useMemo } from 'react'
import { useAuth } from '../context/AuthContext.jsx'
import { useDeckCollection } from './useDeckCollection.js'
import { useDecks } from './useDecks.js'
import { getDeck } from '../services/deckService.js'
import { ApiError } from '../services/api.js'
import { cardKey } from '../models/cards.js'
import { toBuilderCard } from '../models/cardApi.js'
import { isPlayable } from '../models/battle.js'

export function useChallengeableDecks() {
  const { token } = useAuth()
  const decksState = useDecks()
  const collection = useDeckCollection()
  const decks = useMemo(
    () => (decksState.data ?? []).filter((deck) => deck.isChallengeable),
    [decksState.data],
  )

  const status = decksState.status === 'error' || collection.status === 'error'
    ? 'error'
    : decksState.status === 'loading' || collection.status === 'loading'
      ? 'loading'
      : 'ready'
  const error = decksState.error ?? collection.error

  const getPlayableDeck = async (id) => {
    const summary = decks.find((deck) => deck.id === id)
    if (!summary) throw new ApiError('Il mazzo selezionato non è sfidabile.', 400)
    if (collection.status !== 'ready') throw new ApiError('La collezione non è ancora disponibile.', 503)

    const detail = await getDeck(summary.id, token)
    if (!detail.isChallengeable) throw new ApiError('Il mazzo non risulta più sfidabile.', 409)

    const ownedCards = new Map(collection.data.map((row) => [cardKey(row), toBuilderCard(row)]))
    const rounds = Object.fromEntries(Array.from({ length: 5 }, (_, index) => [index + 1, []]))
    const equipment = []

    for (const entry of detail.entries) {
      const card = ownedCards.get(cardKey(entry))
      if (!card) throw new ApiError(`La carta #${entry.cardId} del mazzo non è più nella tua collezione.`, 409)
      if (typeof entry.destination !== 'string') throw new ApiError('Il mazzo contiene una destinazione non valida.', 502)
      if (entry.destination === 'EQUIPMENT') equipment.push(card)
      else {
        const round = Number(entry.destination.replace('ROUND', ''))
        if (!Number.isInteger(round) || !rounds[round]) throw new ApiError('Il mazzo contiene una destinazione non valida.', 502)
        rounds[round].push(card)
      }
    }

    const playableDeck = {
      id: detail.id,
      name: detail.name,
      rounds,
      equipment,
    }
    const problems = isPlayable(playableDeck) ? [] : ['Il mazzo non soddisfa la struttura richiesta per una sfida.']
    if (problems.length) throw new ApiError(problems.join(' '), 409)
    return playableDeck
  }

  return {
    decks,
    status,
    error,
    retry: () => {
      decksState.retry()
      collection.retry()
    },
    getPlayableDeck,
  }
}
