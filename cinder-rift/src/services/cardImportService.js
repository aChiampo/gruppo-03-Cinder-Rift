import { apiFetch, ApiError } from './api.js'
import { ENDPOINTS } from './endpoints.js'

export const MAX_CARD_CSV_BYTES = 1_048_576
export const MAX_CARD_CSV_ROWS = 1000

/** Checks file metadata before upload; CSV content is validated by the server. */
export function validateCardImportFile(file) {
  if (!file || !/\.csv$/i.test(file.name || '')) throw new ApiError('Seleziona un file con estensione .csv.', 400)
  if (!file.size) throw new ApiError('Il file CSV è vuoto.', 400)
  if (file.size > MAX_CARD_CSV_BYTES) throw new ApiError('Il file CSV supera il limite di 1 MiB.', 413)
}

/** Sends the raw multipart file through the shared authenticated client. */
export async function importCardsCsv(file, token, signal) {
  validateCardImportFile(file)
  const body = new FormData()
  body.append('file', file)
  const result = await apiFetch(ENDPOINTS.adminCardImport, { method: 'POST', body, token, signal, timeoutMs: 60_000 })
  if (!Number.isInteger(result?.importedCount) || result.importedCount < 1 || result.importedCount > MAX_CARD_CSV_ROWS ||
      !Array.isArray(result.cardIds) || result.cardIds.length !== result.importedCount ||
      !result.cardIds.every((id) => Number.isInteger(id) && id > 0) || new Set(result.cardIds).size !== result.cardIds.length) {
    throw new ApiError('Risposta importazione non valida. Controlla il catalogo prima di riprovare.', 502)
  }
  return result
}
