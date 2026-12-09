import { apiFetch, ApiError } from './api.js'
import { ENDPOINTS } from './endpoints.js'

export const ALLOWED_USER_ROLES = ['USER', 'ADMIN']
export const ADMIN_USERS_PAGE_SIZE = 20

const positiveId = (value) => Number.isInteger(value) && value > 0
const nonNegativeInt = (value) => Number.isSafeInteger(value) && value >= 0

function isValidAdminUserItem(item) {
  return Boolean(
    item &&
    positiveId(item.id) &&
    typeof item.nickname === 'string' &&
    typeof item.email === 'string' &&
    ALLOWED_USER_ROLES.includes(item.role) &&
    typeof item.deleted === 'boolean' &&
    (item.rankingPoints === null || item.rankingPoints === undefined || Number.isFinite(item.rankingPoints)) &&
    (item.iconUrl === null || item.iconUrl === undefined || typeof item.iconUrl === 'string') &&
    (item.registrationDate === null || item.registrationDate === undefined || typeof item.registrationDate === 'string'),
  )
}

function validateAdminUserPage(data) {
  const valid = Boolean(
    data &&
    Array.isArray(data.items) &&
    nonNegativeInt(data.page) &&
    positiveId(data.size) &&
    data.size <= 100 &&
    nonNegativeInt(data.totalElements) &&
    nonNegativeInt(data.totalPages) &&
    data.items.every(isValidAdminUserItem),
  )
  if (!valid) throw new ApiError('Risposta utenti del server non valida.', 502)
  return data
}

/**
 * Fetches paginated user accounts for the administrative backoffice via GET /api/admin/users.
 * @param {object} [filters]
 * @param {string} [filters.query] - Optional case-insensitive substring filter on nickname or email (max 100 chars).
 * @param {string} [filters.role] - Optional role filter ('USER' or 'ADMIN').
 * @param {boolean} [filters.includeDeleted] - Whether soft-deleted accounts are included.
 * @param {number} [filters.page] - Zero-based page index.
 * @param {number} [filters.size] - Page size (1..100).
 * @param {string} token - Admin Bearer JWT.
 * @param {AbortSignal} [signal]
 * @returns {Promise<{items: Array, page: number, size: number, totalElements: number, totalPages: number}>}
 */
export async function getAdminUsers(
  { query = '', role = '', includeDeleted = false, page = 0, size = ADMIN_USERS_PAGE_SIZE } = {},
  token,
  signal,
) {
  const params = new URLSearchParams()
  const trimmedQuery = typeof query === 'string' ? query.trim() : ''
  if (trimmedQuery.length > 100) {
    throw new ApiError('La ricerca può contenere al massimo 100 caratteri.', 400)
  }
  if (trimmedQuery) params.set('query', trimmedQuery)
  if (role && ALLOWED_USER_ROLES.includes(role)) params.set('role', role)
  params.set('includeDeleted', String(Boolean(includeDeleted)))
  params.set('page', String(nonNegativeInt(page) ? page : 0))
  params.set('size', String(positiveId(size) && size <= 100 ? size : ADMIN_USERS_PAGE_SIZE))

  const data = await apiFetch(`${ENDPOINTS.adminUsers}?${params.toString()}`, { token, signal })
  return validateAdminUserPage(data)
}

/**
 * Updates an active user's role via PATCH /api/admin/users/{userId}/role.
 * @param {number} userId
 * @param {'USER'|'ADMIN'} role
 * @param {string} token - Admin Bearer JWT.
 * @param {AbortSignal} [signal]
 * @returns {Promise<object>} Updated AdminUserItem.
 */
export async function updateAdminUserRole(userId, role, token, signal) {
  if (!positiveId(userId)) throw new ApiError('ID utente non valido.', 400)
  if (!ALLOWED_USER_ROLES.includes(role)) throw new ApiError('Ruolo utente non valido.', 400)

  const item = await apiFetch(ENDPOINTS.adminUserRole(userId), {
    method: 'PATCH',
    body: { role },
    token,
    signal,
  })
  if (!isValidAdminUserItem(item)) throw new ApiError('Risposta aggiornamento ruolo non valida.', 502)
  return item
}

/**
 * Soft-deletes an active user account via DELETE /api/admin/users/{userId} (204 No Content).
 * @param {number} userId
 * @param {string} token - Admin Bearer JWT.
 * @param {AbortSignal} [signal]
 * @returns {Promise<null>}
 */
export async function deleteAdminUser(userId, token, signal) {
  if (!positiveId(userId)) throw new ApiError('ID utente non valido.', 400)
  return apiFetch(ENDPOINTS.adminUser(userId), {
    method: 'DELETE',
    token,
    signal,
  })
}
