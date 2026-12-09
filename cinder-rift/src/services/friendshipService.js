import { apiFetch, ApiError } from './api.js'
import { ENDPOINTS } from './endpoints.js'

const RELATIONSHIPS = new Set(['none', 'incoming', 'outgoing', 'friends'])

function requireToken(token) {
  if (typeof token !== 'string' || !token) throw new ApiError('Sessione non disponibile.', 401)
}

function userId(value) {
  const id = Number(value)
  if (!Number.isInteger(id) || id < 1 || id > 2147483647) {
    throw new ApiError('Inserisci un ID utente intero positivo valido.', 400)
  }
  return id
}

function relationship(data) {
  if (!Number.isInteger(data?.otherUserId) || data.otherUserId < 1
    || typeof data.nickname !== 'string' || !data.nickname.trim()
    || !(typeof data.iconUrl === 'string' || data.iconUrl === null)
    || !RELATIONSHIPS.has(data.relationship)
    || !(typeof data.createdAt === 'string' || data.createdAt === null)
    || !(typeof data.acceptedAt === 'string' || data.acceptedAt === null)) {
    throw new ApiError('Risposta amicizia non valida.', 502)
  }
  return data
}

async function relationshipList(path, token, signal) {
  requireToken(token)
  const data = await apiFetch(path, { token, signal })
  if (!Array.isArray(data?.items)) throw new ApiError('Elenco amicizie non valido.', 502)
  return data.items.map(relationship)
}

export const listFriends = (token, signal) => relationshipList(ENDPOINTS.friends, token, signal)

export const listFriendRequests = (direction, token, signal) => {
  if (!['incoming', 'outgoing'].includes(direction)) {
    throw new ApiError('Direzione delle richieste non valida.', 400)
  }
  return relationshipList(ENDPOINTS.friendRequests(direction), token, signal)
}

export async function sendFriendRequest(recipientNickname, token) {
  requireToken(token)
  const nickname = typeof recipientNickname === 'string' ? recipientNickname.trim() : ''
  if (!nickname || nickname.length > 50) {
    throw new ApiError('Inserisci un nickname valido da 1 a 50 caratteri.', 400)
  }
  const data = await apiFetch(ENDPOINTS.sendFriendRequest, {
    method: 'POST',
    token,
    body: { recipientNickname: nickname },
  })
  return relationship(data)
}

export async function acceptFriendRequest(otherUserId, token) {
  requireToken(token)
  const data = await apiFetch(ENDPOINTS.friendRequest(userId(otherUserId)), {
    method: 'PATCH',
    token,
    body: { status: 'accepted' },
  })
  return relationship(data)
}

export function deleteFriendRequest(otherUserId, token) {
  requireToken(token)
  return apiFetch(ENDPOINTS.friendRequest(userId(otherUserId)), { method: 'DELETE', token })
}

export function removeFriend(otherUserId, token) {
  requireToken(token)
  return apiFetch(ENDPOINTS.friend(userId(otherUserId)), { method: 'DELETE', token })
}
