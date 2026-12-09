import { apiFetch, ApiError } from './api.js'
import { ENDPOINTS } from './endpoints.js'
import { positiveId } from './deckService.js'

function requireToken(token) {
  if (typeof token !== 'string' || !token) throw new ApiError('Sessione non disponibile.', 401)
}

function validateQueueResponse(data) {
  if (!Number.isInteger(data?.ticketId) || data.ticketId < 1
    || !['WAITING', 'MATCHED', 'CANCELLED'].includes(data.status)
    || (data.status === 'MATCHED' && !data.battle)
    || (data.status !== 'MATCHED' && data.battle != null)) {
    throw new ApiError('Risposta matchmaking non valida.', 502)
  }
  return data
}

function validateChallenge(data) {
  if (!Number.isInteger(data?.id) || data.id < 1
    || !Number.isInteger(data?.challengerId) || data.challengerId < 1
    || !Number.isInteger(data?.opponentId) || data.opponentId < 1
    || typeof data.challengerNickname !== 'string'
    || typeof data.opponentNickname !== 'string'
    || !['PENDING', 'COMPLETED', 'DECLINED', 'CANCELLED'].includes(data.status)) {
    throw new ApiError('Risposta sfida non valida.', 502)
  }
  return data
}

export async function enqueuePvp(deckId, token, signal) {
  requireToken(token)
  return validateQueueResponse(await apiFetch(ENDPOINTS.pvpQueue, {
    method: 'POST', token, signal, body: { deckId: positiveId(deckId) },
  }))
}

export async function getPvpTicket(ticketId, token, signal) {
  requireToken(token)
  return validateQueueResponse(await apiFetch(ENDPOINTS.pvpTicket(ticketId), { token, signal }))
}

export async function cancelPvpTicket(ticketId, token, signal) {
  requireToken(token)
  return validateQueueResponse(await apiFetch(ENDPOINTS.pvpTicket(ticketId), {
    method: 'DELETE', token, signal,
  }))
}

export async function listPvpChallenges(token, signal) {
  requireToken(token)
  const data = await apiFetch(ENDPOINTS.pvpChallenges, { token, signal })
  if (!Array.isArray(data?.incoming) || !Array.isArray(data?.outgoing)) {
    throw new ApiError('Elenco sfide non valido.', 502)
  }
  return { incoming: data.incoming.map(validateChallenge), outgoing: data.outgoing.map(validateChallenge) }
}

export async function createFriendlyChallenge(opponentUserId, deckId, token) {
  requireToken(token)
  return validateChallenge(await apiFetch(ENDPOINTS.pvpChallenges, {
    method: 'POST', token, body: { opponentUserId: positiveId(opponentUserId), deckId: positiveId(deckId) },
  }))
}

export async function acceptFriendlyChallenge(challengeId, deckId, token) {
  requireToken(token)
  return validateChallenge(await apiFetch(ENDPOINTS.pvpChallengeAccept(challengeId), {
    method: 'POST', token, body: { deckId: positiveId(deckId) },
  }))
}

export async function declineFriendlyChallenge(challengeId, token) {
  requireToken(token)
  return validateChallenge(await apiFetch(ENDPOINTS.pvpChallengeDecline(challengeId), {
    method: 'POST', token,
  }))
}

export async function getBattleHistory(token, signal) {
  requireToken(token)
  const data = await apiFetch(ENDPOINTS.battleHistory, { token, signal })
  if (!Array.isArray(data)) throw new ApiError('Storico partite non valido.', 502)
  return data
}

export function toBattleResult(record, user, opponentName, opponentAvatar = null) {
  if (!record || typeof record !== 'object') throw new ApiError('Resoconto battaglia non valido.', 502)
  if (!Array.isArray(record.battleLog)) throw new ApiError('Resoconto battaglia non valido.', 502)

  let outcome = 'DRAW'
  if (record.mode === 'PVE') {
    outcome = record.outcome === 'VICTORY' ? 'VICTORY'
      : record.outcome === 'DEFEAT' ? 'DEFEAT'
      : record.outcome === 'DRAW' ? 'DRAW' : 'UNKNOWN'
  } else if (record.outcome === 'DRAW') {
    outcome = 'DRAW'
  } else {
    const isPlayerA = record.playerAId === user.id
    const won = (isPlayerA && record.outcome === 'PLAYER_A_WIN')
      || (!isPlayerA && record.outcome === 'PLAYER_B_WIN')
    const lost = (isPlayerA && record.outcome === 'PLAYER_B_WIN')
      || (!isPlayerA && record.outcome === 'PLAYER_A_WIN')
    outcome = won ? 'VICTORY' : lost ? 'DEFEAT' : 'UNKNOWN'
  }

  return {
    outcome,
    battleLog: record.battleLog,
    challenger: { displayName: user.nickname || user.name },
    enemyName: opponentName || (record.mode === 'PVE' ? 'Avversario PvE' : 'Avversario'),
    enemyAvatar: opponentAvatar,
    stageTitle: record.mode === 'RANKED' ? 'Match PVP' : record.mode === 'FRIENDLY' ? 'Sfida amichevole' : 'Campagna PvE',
    scoreReversed: Number.isInteger(record.playerAId) && Number.isInteger(user?.id) && record.playerAId !== user.id,
  }
}
