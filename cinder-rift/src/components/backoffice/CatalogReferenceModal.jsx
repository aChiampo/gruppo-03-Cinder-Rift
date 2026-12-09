import { useEffect, useState } from 'react'
import { X } from 'lucide-react'
import {
  createAdminExpansion,
  createAdminRarity,
} from '../../services/adminService.js'
import { ApiError } from '../../services/api.js'
import AdminErrorBanner from './AdminErrorBanner.jsx'

export default function CatalogReferenceModal({ kind, token, onSaved, onClose }) {
  const isExpansion = kind === 'expansion'
  const [form, setForm] = useState({
    code: '',
    name: '',
    releasedAt: '',
    isActive: true,
    orderIndex: '',
  })
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)

  useEffect(() => {
    const onKeyDown = (event) => {
      if (event.key === 'Escape' && !busy) onClose()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [busy, onClose])

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (busy) return
    setError(null)

    const code = form.code.trim().toUpperCase()
    const name = form.name.trim()
    if (!code || !name) {
      setError(new ApiError('Codice e nome sono obbligatori.', 400))
      return
    }

    let payload
    if (isExpansion) {
      payload = {
        code,
        name,
        releasedAt: form.releasedAt || null,
        isActive: form.isActive,
      }
    } else {
      let orderIndex = null
      if (form.orderIndex.trim()) {
        orderIndex = Number(form.orderIndex)
        if (!Number.isInteger(orderIndex) || orderIndex <= 0 || orderIndex > 2147483647) {
          setError(new ApiError('L’indice di ordinamento deve essere un intero positivo.', 400))
          return
        }
      }
      payload = { code, name, orderIndex }
    }

    setBusy(true)
    try {
      const created = isExpansion
        ? await createAdminExpansion(payload, token)
        : await createAdminRarity(payload, token)
      onSaved(created, kind)
    } catch (cause) {
      setError(cause)
    } finally {
      setBusy(false)
    }
  }

  const title = isExpansion ? 'Nuova espansione' : 'Nuova rarità'

  return (
    <div
      className="bo-overlay"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget && !busy) onClose()
      }}
    >
      <div className="bo-modal bo-reference-modal" role="dialog" aria-modal="true" aria-labelledby="bo-reference-modal-title">
        <div className="bo-modal-head">
          <h2 id="bo-reference-modal-title">{title}</h2>
          <button type="button" className="bo-close-btn" disabled={busy} onClick={onClose} aria-label="Chiudi">
            <X size={20} />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="bo-modal-form">
          <div className="bo-modal-body">
            <AdminErrorBanner error={error} onDismiss={() => setError(null)} />
            <div className="form-grid bo-form-grid">
              <label className="bo-field">
                Codice *
                <input
                  type="text"
                  required
                  maxLength={50}
                  placeholder={isExpansion ? 'Es. CR04' : 'Es. MYTHIC'}
                  value={form.code}
                  onChange={(event) => setForm((current) => ({ ...current, code: event.target.value.toUpperCase() }))}
                />
              </label>
              <label className="bo-field">
                Nome *
                <input
                  type="text"
                  required
                  maxLength={100}
                  value={form.name}
                  onChange={(event) => setForm((current) => ({ ...current, name: event.target.value }))}
                />
              </label>

              {isExpansion ? (
                <>
                  <label className="bo-field">
                    Data di uscita (opzionale)
                    <input
                      type="date"
                      value={form.releasedAt}
                      onChange={(event) => setForm((current) => ({ ...current, releasedAt: event.target.value }))}
                    />
                  </label>
                  <label className="bo-checkbox-inline bo-span-2">
                    <input
                      type="checkbox"
                      checked={form.isActive}
                      onChange={(event) => setForm((current) => ({ ...current, isActive: event.target.checked }))}
                    />
                    <span>Espansione attiva</span>
                  </label>
                </>
              ) : (
                <label className="bo-field">
                  Ordine (opzionale)
                  <input
                    type="number"
                    min="1"
                    step="1"
                    placeholder="Automatico"
                    value={form.orderIndex}
                    onChange={(event) => setForm((current) => ({ ...current, orderIndex: event.target.value }))}
                  />
                </label>
              )}
            </div>
          </div>

          <div className="bo-modal-foot">
            <button type="button" className="btn-outline" disabled={busy} onClick={onClose}>
              ANNULLA
            </button>
            <button type="submit" className="btn-primary bo-submit-btn" disabled={busy}>
              {busy ? 'SALVATAGGIO…' : 'CREA'}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}
