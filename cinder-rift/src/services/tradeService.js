import { apiFetch, ApiError } from './api.js'
import { ENDPOINTS } from './endpoints.js'
import { getCatalog } from './cardService.js'

const PAGE_SIZE = 20
const MAX_PAGE_SIZE = 100
const STATUSES = new Set(['PUBLISHED', 'PENDING', 'EXPIRED', 'COMPLETED', 'CANCELLED'])
const positiveId = (value) => Number.isInteger(value) && value > 0
const nonNegativeInt = (value) => Number.isInteger(value) && value >= 0
const validDate = (value) => typeof value === 'string' && value.endsWith('Z') && Number.isFinite(Date.parse(value))

function validOffer(offer) {
  if (!offer || !Array.isArray(offer.cards) || offer.cards.length > 30 ||
    typeof offer.scaglie !== 'string' || !/^(0|[1-9]\d*)$/.test(offer.scaglie) ||
    Number(offer.scaglie) > 2147483647) return false
  const keys = new Set()
  return offer.cards.every((card) => {
    if (!positiveId(card?.cardId) || !positiveId(card?.cardArtId) ||
      !Number.isInteger(card.quantity) || card.quantity < 1 || card.quantity > 99) return false
    const key = `${card.cardId}:${card.cardArtId}`
    if (keys.has(key)) return false
    keys.add(key)
    return true
  })
}

function validAnnouncement(item) {
  return item && positiveId(item.id) && positiveId(item.publisherId) &&
    validDate(item.createdAt) && validDate(item.expiresAt) && STATUSES.has(item.status) &&
    typeof item.isPrivate === 'boolean' && typeof item.isNegotiable === 'boolean' &&
    validOffer(item.originalPublisherOffer) && validOffer(item.originalResponderOffer) &&
    (item.negotiationId === null || positiveId(item.negotiationId))
}

function validNegotiation(item) {
  return item && positiveId(item.id) && positiveId(item.announcementId) &&
    positiveId(item.publisherId) && positiveId(item.responderId) &&
    item.publisherId !== item.responderId &&
    typeof item.isPrivate === 'boolean' && typeof item.isNegotiable === 'boolean' &&
    validDate(item.expiresAt) && STATUSES.has(item.announcementStatus) &&
    typeof item.offerVersion === 'string' && /^[1-9]\d*$/.test(item.offerVersion) &&
    validOffer(item.publisherOffer) && validOffer(item.responderOffer) &&
    typeof item.publisherAccepted === 'boolean' && typeof item.responderAccepted === 'boolean'
}

function validCompletedTrade(item) {
  return item && positiveId(item.id) && positiveId(item.announcementId) &&
    positiveId(item.publisherId) && positiveId(item.responderId) &&
    item.publisherId !== item.responderId &&
    typeof item.isPrivate === 'boolean' && validDate(item.completedAt) &&
    validOffer(item.publisherOffer) && validOffer(item.responderOffer)
}

function validatePage(data, validItem) {
  if (!data || !Array.isArray(data.items) || !nonNegativeInt(data.page) ||
    !Number.isInteger(data.size) || data.size < 1 || data.size > MAX_PAGE_SIZE ||
    !nonNegativeInt(data.totalElements) || !nonNegativeInt(data.totalPages) ||
    data.totalPages !== Math.ceil(data.totalElements / data.size) ||
    data.items.length > data.size || data.items.length > data.totalElements ||
    !data.items.every(validItem)) {
    throw new ApiError('Risposta del servizio scambi non valida.', 502)
  }
  return data
}

function pageQuery(page, size = PAGE_SIZE) {
  return new URLSearchParams({
    page: String(page),
    size: String(size),
  })
}

export async function getMarketplaceAnnouncements(token, page = 0, signal) {
  const query = pageQuery(page)
  query.set('scope', 'marketplace')
  query.set('sort', 'createdAt')
  query.set('direction', 'desc')
  const data = await apiFetch(`${ENDPOINTS.announcements}?${query}`, { token, signal })
  return validatePage(data, validAnnouncement)
}

export async function getMyAnnouncements(token, page = 0, signal) {
  const query = pageQuery(page)
  query.set('scope', 'mine')
  query.set('sort', 'createdAt')
  query.set('direction', 'desc')
  const data = await apiFetch(`${ENDPOINTS.announcements}?${query}`, { token, signal })
  return validatePage(data, validAnnouncement)
}

export async function getMyNegotiations(token, { page = 0, role, isPrivate, awaitingMyAcceptance, signal } = {}) {
  const query = pageQuery(page)
  query.set('scope', 'mine')
  query.set('sort', 'expiresAt')
  query.set('direction', 'asc')
  if (role === 'publisher' || role === 'responder') query.set('role', role)
  if (typeof isPrivate === 'boolean') query.set('isPrivate', String(isPrivate))
  if (typeof awaitingMyAcceptance === 'boolean') query.set('awaitingMyAcceptance', String(awaitingMyAcceptance))
  const data = await apiFetch(`${ENDPOINTS.negotiations}?${query}`, { token, signal })
  return validatePage(data, validNegotiation)
}

export async function getFullCardCatalog(token, signal) {
  const cards = []
  let page = 0
  let totalPages = 1
  while (page < totalPages) {
    const result = await getCatalog(
      { page, size: MAX_PAGE_SIZE, sort: 'name', direction: 'asc' },
      { token, signal },
    )
    cards.push(...result.items)
    totalPages = result.totalPages
    page++
  }
  return cards
}

function validTradableCard(item) {
  return item && positiveId(item.cardId) && positiveId(item.cardArtId) &&
    typeof item.artCode === 'string' &&
    (item.imageUrl === null || typeof item.imageUrl === 'string') &&
    typeof item.name === 'string' &&
    Number.isInteger(item.availableQuantity) && item.availableQuantity > 0
}

export async function getOwnTradableCards(userId, token, signal) {
  if (!positiveId(userId)) throw new ApiError('Profilo utente non valido.', 400)
  const cards = []
  let page = 0
  let totalPages = 1
  while (page < totalPages) {
    const query = pageQuery(page, MAX_PAGE_SIZE)
    query.set('sort', 'name')
    query.set('direction', 'asc')
    const data = await apiFetch(`${ENDPOINTS.tradableCards(userId)}?${query}`, { token, signal })
    const result = validatePage(data, validTradableCard)
    cards.push(...result.items)
    totalPages = result.totalPages
    page++
  }
  return cards
}

function validActionResult(data) {
  if (!data || !validAnnouncement(data.announcement) ||
    !(data.negotiation === null || validNegotiation(data.negotiation)) ||
    !(data.trade === null || validCompletedTrade(data.trade)) ||
    (data.negotiation !== null && data.trade !== null)) {
    throw new ApiError('Risposta dell’operazione scambi non valida.', 502)
  }
  return data
}

export async function publishPublicAnnouncement({ publisherOffer, responderOffer, isNegotiable }, token) {
  if (typeof isNegotiable !== 'boolean' || !validOffer(publisherOffer) || !validOffer(responderOffer)) {
    throw new ApiError('Offerte di scambio non valide.', 400)
  }
  const data = await apiFetch(ENDPOINTS.announcements, {
    method: 'POST',
    token,
    body: {
      isPrivate: false,
      isNegotiable,
      recipientId: null,
      publisherOffer,
      responderOffer,
    },
  })
  const result = validActionResult(data)
  if (result.negotiation || result.trade) throw new ApiError('Risposta di pubblicazione non valida.', 502)
  return result
}

export async function startPublicNegotiation(announcementId, token) {
  if (!positiveId(announcementId)) throw new ApiError('Annuncio non valido.', 400)
  const data = await apiFetch(ENDPOINTS.announcementNegotiations(announcementId), {
    method: 'POST',
    token,
    body: { mode: 'START', proposal: null },
  })
  const result = validActionResult(data)
  if (!result.negotiation || result.trade) throw new ApiError('Risposta di avvio scambio non valida.', 502)
  return result
}

export async function cancelAnnouncement(announcementId, token) {
  if (!positiveId(announcementId)) throw new ApiError('Annuncio non valido.', 400)
  const data = await apiFetch(ENDPOINTS.announcementCancellations(announcementId), {
    method: 'POST',
    token,
  })
  const result = validActionResult(data)
  if (result.announcement.id !== announcementId || result.negotiation || result.trade ||
    !['CANCELLED', 'EXPIRED'].includes(result.announcement.status)) {
    throw new ApiError('Risposta di annullamento annuncio non valida.', 502)
  }
  return result
}

export async function getNegotiation(negotiationId, token, signal) {
  if (!positiveId(negotiationId)) throw new ApiError('Trattativa non valida.', 400)
  const data = await apiFetch(ENDPOINTS.negotiation(negotiationId), { token, signal })
  if (!validNegotiation(data)) throw new ApiError('Risposta della trattativa non valida.', 502)
  return data
}

export async function acceptNegotiation(negotiationId, expectedOfferVersion, token) {
  if (!positiveId(negotiationId) || typeof expectedOfferVersion !== 'string' ||
    !/^[1-9]\d*$/.test(expectedOfferVersion)) {
    throw new ApiError('Versione della proposta non valida.', 400)
  }
  const data = await apiFetch(ENDPOINTS.negotiationAcceptances(negotiationId), {
    method: 'POST',
    token,
    body: { expectedOfferVersion },
  })
  const result = validActionResult(data)
  if (!result.negotiation && !result.trade) {
    throw new ApiError('Risposta di accettazione non valida.', 502)
  }
  return result
}

export async function rejectNegotiation(negotiationId, expectedOfferVersion, token) {
  if (!positiveId(negotiationId) || typeof expectedOfferVersion !== 'string' ||
    !/^[1-9]\d*$/.test(expectedOfferVersion)) {
    throw new ApiError('Versione della proposta non valida.', 400)
  }
  const data = await apiFetch(ENDPOINTS.negotiationRejections(negotiationId), {
    method: 'POST',
    token,
    body: { expectedOfferVersion },
  })
  const result = validActionResult(data)
  if (result.negotiation || result.trade) {
    throw new ApiError('Risposta di rifiuto non valida.', 502)
  }
  return result
}

export async function replaceNegotiationOffer(
  negotiationId,
  { expectedOfferVersion, publisherOffer, responderOffer },
  token,
) {
  if (!positiveId(negotiationId) || typeof expectedOfferVersion !== 'string' ||
    !/^[1-9]\d*$/.test(expectedOfferVersion) ||
    !validOffer(publisherOffer) || !validOffer(responderOffer)) {
    throw new ApiError('Proposta di scambio non valida.', 400)
  }
  const data = await apiFetch(ENDPOINTS.negotiationCurrentOffer(negotiationId), {
    method: 'PUT',
    token,
    body: { expectedOfferVersion, publisherOffer, responderOffer },
  })
  const result = validActionResult(data)
  if (!result.negotiation || result.trade) {
    throw new ApiError('Risposta di modifica proposta non valida.', 502)
  }
  return result
}
