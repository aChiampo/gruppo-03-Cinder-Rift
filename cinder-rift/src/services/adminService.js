import { apiFetch, ApiError } from './api.js'
import { ENDPOINTS } from './endpoints.js'
import { getCatalog } from './cardService.js'

export const ALLOWED_ART_CODES = ['STANDARD', 'EXTENDED_ART', 'FULL_ART', 'ALTERNATE_ART']

const positiveId = (value) => Number.isInteger(value) && value > 0

/**
 * Fetches the complete active catalog lookups from the administrative endpoint.
 */
export async function fetchCardCatalogLookups(token, signal) {
  const data = await apiFetch(ENDPOINTS.adminCatalogLookups, { token, signal })
  const keys = ['factions', 'types', 'rarities', 'expansions']
  if (!data || keys.some((key) => !Array.isArray(data[key]))) {
    throw new ApiError('Risposta dei riferimenti di catalogo non valida.', 502)
  }
  return {
    lookups: {
      factions: data.factions,
      types: data.types,
      rarities: data.rarities,
      expansions: data.expansions,
    },
  }
}

/** GET /api/admin/expansions. */
export async function getAdminExpansions(token, signal) {
  const data = await apiFetch(ENDPOINTS.adminExpansions, { token, signal })
  if (!Array.isArray(data)) throw new ApiError('Risposta espansioni del server non valida.', 502)
  return data
}

/** POST /api/admin/expansions. */
export async function createAdminExpansion(payload, token, signal) {
  return apiFetch(ENDPOINTS.adminExpansions, { method: 'POST', body: payload, token, signal })
}

/** GET /api/admin/rarities. */
export async function getAdminRarities(token, signal) {
  const data = await apiFetch(ENDPOINTS.adminRarities, { token, signal })
  if (!Array.isArray(data)) throw new ApiError('Risposta rarità del server non valida.', 502)
  return data
}

/** POST /api/admin/rarities. */
export async function createAdminRarity(payload, token, signal) {
  return apiFetch(ENDPOINTS.adminRarities, { method: 'POST', body: payload, token, signal })
}

/** GET /api/admin/slot-pull-types. */
export async function getAdminSlotPullTypes(token, signal) {
  const data = await apiFetch(ENDPOINTS.adminSlotPullTypes, { token, signal })
  if (!Array.isArray(data)) throw new ApiError('Risposta profili slot del server non valida.', 502)
  return data
}

/** POST /api/admin/slot-pull-types. */
export async function createAdminSlotPullType(payload, token, signal) {
  return apiFetch(ENDPOINTS.adminSlotPullTypes, { method: 'POST', body: payload, token, signal })
}

/** GET /api/admin/effects. */
export async function getAdminEffects(token, signal) {
  const data = await apiFetch(ENDPOINTS.adminEffects, { token, signal })
  if (!Array.isArray(data)) throw new ApiError('Risposta effetti del server non valida.', 502)
  return data
}

/**
 * Lists catalog cards with pagination and filters via GET /api/cards.
 */
export async function getAdminCards({ page = 0, size = 15, name = '', faction = '', rarity = '', type = '', sort = 'name', direction = 'asc' } = {}, token, signal) {
  const params = { page, size, sort, direction }
  if (name.trim()) params.name = name.trim()
  if (faction) params.faction = faction
  if (rarity) params.rarity = rarity
  if (type) params.type = type
  return getCatalog(params, { token, signal })
}

/**
 * Fetches a single active card definition via GET /api/cards/{cardId}.
 */
export async function getCardById(cardId, token, signal) {
  if (!positiveId(cardId)) throw new ApiError('ID carta non valido.', 400)
  return apiFetch(ENDPOINTS.card(cardId), { token, signal })
}

/**
 * POST /api/admin/cards (201, returns CardCatalogItem).
 */
export async function createCard(payload, token, signal) {
  return apiFetch(ENDPOINTS.adminCards, {
    method: 'POST',
    body: { ...payload, effects: Array.isArray(payload.effects) ? payload.effects : [] },
    token,
    signal,
  })
}

/**
 * PUT /api/admin/cards/{cardId} (200, returns CardCatalogItem).
 */
export async function updateCard(cardId, payload, token, signal) {
  if (!positiveId(cardId)) throw new ApiError('ID carta non valido.', 400)
  return apiFetch(ENDPOINTS.adminCard(cardId), {
    method: 'PUT',
    body: { ...payload, effects: Array.isArray(payload.effects) ? payload.effects : [] },
    token,
    signal,
  })
}

/**
 * DELETE /api/admin/cards/{cardId} (204).
 */
export async function deleteCard(cardId, token, signal) {
  if (!positiveId(cardId)) throw new ApiError('ID carta non valido.', 400)
  return apiFetch(ENDPOINTS.adminCard(cardId), {
    method: 'DELETE',
    token,
    signal,
  })
}

/**
 * GET /api/packs (for ADMIN returns all packs, including is_acquirable: false).
 */
export async function getAdminPacks(token, signal) {
  const data = await apiFetch(ENDPOINTS.packs, { token, signal })
  if (!Array.isArray(data)) throw new ApiError('Risposta pacchetti del server non valida.', 502)
  return data
}

/**
 * GET /api/packs/{packId}.
 */
export async function getAdminPackById(packId, token, signal) {
  if (!positiveId(packId)) throw new ApiError('ID pacchetto non valido.', 400)
  return apiFetch(ENDPOINTS.pack(packId), { token, signal })
}

/**
 * POST /api/admin/packs (201, returns PackView).
 */
export async function createPack(payload, token, signal) {
  return apiFetch(ENDPOINTS.adminPacks, {
    method: 'POST',
    body: payload,
    token,
    signal,
  })
}

/**
 * PUT /api/admin/packs/{packId} (200, returns PackView).
 */
export async function updatePack(packId, payload, token, signal) {
  if (!positiveId(packId)) throw new ApiError('ID pacchetto non valido.', 400)
  return apiFetch(ENDPOINTS.adminPack(packId), {
    method: 'PUT',
    body: payload,
    token,
    signal,
  })
}

/**
 * DELETE /api/admin/packs/{packId} (204).
 */
export async function deletePack(packId, token, signal) {
  if (!positiveId(packId)) throw new ApiError('ID pacchetto non valido.', 400)
  return apiFetch(ENDPOINTS.adminPack(packId), {
    method: 'DELETE',
    token,
    signal,
  })
}

/**
 * Extracts deduplicated artwork_pull_rates from PackView[].
 */
export function extractPackLookups(packs = []) {
  const artworkRates = new Map()

  for (const pack of packs) {
    const art = pack?.artwork_pull_rates
    if (art && positiveId(art.id) && !artworkRates.has(art.id)) {
      artworkRates.set(art.id, art)
    }
  }

  return {
    artworkPullRates: [...artworkRates.values()].sort((a, b) => a.id - b.id),
  }
}

/**
 * Formats ApiError / ProblemDetail responses for clear display in the backoffice UI.
 */
export function formatAdminError(error) {
  if (!error) return { title: 'Errore sconosciuto.', detail: null, status: 0, code: null }

  const status = error.status ?? 0
  const data = error.data ?? null
  const code = data?.code ?? null
  const rawDetail = data?.detail || data?.message || error.message || ''

  if (status === 403) {
    return {
      title: 'Operazione non autorizzata (HTTP 403): è richiesto un account con ruolo ADMIN reale.',
      detail: rawDetail || null,
      status,
      code,
    }
  }

  if (status === 409) {
    if (code === 'CATALOG_IN_USE_BY_TRADE') {
      return {
        title: 'Conflitto catalogo (HTTP 409 · CATALOG_IN_USE_BY_TRADE): la carta è coinvolta in annunci o trattative di scambio attivi (anche se solo richiesta).',
        detail: rawDetail || null,
        status,
        code,
      }
    }
    if (/artwork image urls must be unique/i.test(rawDetail)) {
      return {
        title: 'Conflitto URL artwork (HTTP 409): l’URL immagine indicato è già usato da un’altra carta o variante.',
        detail: rawDetail,
        status,
        code,
      }
    }
    if (/collection or deck/i.test(rawDetail)) {
      return {
        title: 'Conflitto utilizzo carta (HTTP 409): la carta è già presente nella collezione o nel mazzo di almeno un giocatore.',
        detail: rawDetail,
        status,
        code,
      }
    }
    return {
      title: 'Operazione rifiutata per conflitto (HTTP 409).',
      detail: rawDetail || null,
      status,
      code,
    }
  }

  if (status === 404) {
    return {
      title: 'Risorsa non trovata o già eliminata (HTTP 404).',
      detail: rawDetail || null,
      status,
      code,
    }
  }

  if (status === 400) {
    return {
      title: 'Dati non validi o rifiutati dal server (HTTP 400).',
      detail: rawDetail || null,
      status,
      code,
    }
  }

  if (status === 503) {
    return {
      title: 'Catalogo temporaneamente occupato (HTTP 503). Riprova tra qualche istante.',
      detail: rawDetail || null,
      status,
      code,
    }
  }

  return {
    title: rawDetail || 'Richiesta non riuscita.',
    detail: null,
    status,
    code,
  }
}
