import { apiFetch, ApiError } from './api.js'
import { ENDPOINTS } from './endpoints.js'

const positiveId = (value) => Number.isInteger(value) && value > 0

function validateInventory(data) {
  if (!data || !Number.isInteger(data.cobaltShards) || !Number.isInteger(data.riftCores) || !Number.isInteger(data.scraps)) {
    throw new ApiError('Risposta inventario del server non valida.', 502)
  }
  return data
}

export async function getShopData(token, signal) {
  const [packs, inventory, owned] = await Promise.all([
    apiFetch(ENDPOINTS.packs, { token, signal }),
    apiFetch(ENDPOINTS.packInventory, { token, signal }),
    apiFetch(ENDPOINTS.ownedPacks, { token, signal }),
  ])
  if (!Array.isArray(packs) || !Array.isArray(owned)) throw new ApiError('Risposta negozio del server non valida.', 502)
  if (packs.some((pack) => !positiveId(pack.id) || typeof pack.pack_name !== 'string')) {
    throw new ApiError('Catalogo pacchetti del server non valido.', 502)
  }
  if (owned.some((item) => !positiveId(item.packId) || !Number.isInteger(item.quantity) || item.quantity < 1)) {
    throw new ApiError('Inventario pacchetti del server non valido.', 502)
  }
  return { packs, inventory: validateInventory(inventory), owned }
}

export async function purchasePack(packId, quantity, token, signal) {
  if (!positiveId(packId) || !Number.isInteger(quantity) || quantity < 1) {
    throw new ApiError('Dati acquisto non validi.', 400)
  }
  return apiFetch(ENDPOINTS.packPurchases, {
    token, signal, method: 'POST', body: { packId, quantity },
  })
}

export async function openPacks(packId, quantity, token, signal) {
  if (!positiveId(packId) || !Number.isInteger(quantity) || quantity < 1 || quantity > 10) {
    throw new ApiError('Dati apertura non validi.', 400)
  }
  return apiFetch(ENDPOINTS.packOpenings, {
    token, signal, method: 'POST', body: { packId, quantity },
  })
}

export const getPack = (packId, token, signal) =>
  apiFetch(ENDPOINTS.pack(packId), { token, signal })

export const createPack = (body, token) =>
  apiFetch(ENDPOINTS.adminPacks, { method: 'POST', body, token })

export const replacePack = (packId, body, token) =>
  apiFetch(ENDPOINTS.adminPack(packId), { method: 'PUT', body, token })

export const deletePack = (packId, token) =>
  apiFetch(ENDPOINTS.adminPack(packId), { method: 'DELETE', token })
