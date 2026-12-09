import { useEffect, useMemo, useState } from 'react'
import { X } from 'lucide-react'
import { createAdminSlotPullType } from '../../services/adminService.js'
import AdminErrorBanner from './AdminErrorBanner.jsx'

const HUNDRED_PERCENT_UNITS = 1000000

function parseProbabilityUnits(value) {
  const raw = String(value).trim()
  if (!raw) return 0
  const match = raw.match(/^(100|[0-9]{1,2})(?:\.([0-9]{0,4}))?$/)
  if (!match) return null
  const whole = Number(match[1])
  const fraction = Number((match[2] || '').padEnd(4, '0'))
  return whole * 10000 + fraction
}

function formatProbability(units) {
  const whole = Math.floor(units / 10000)
  const fraction = String(units % 10000).padStart(4, '0')
  return `${whole}.${fraction}`
}

export default function SlotPullTypeFormModal({ catalogLookups, token, onSaved, onClose }) {
  const rarities = catalogLookups.rarities
  const [description, setDescription] = useState('')
  const [probabilities, setProbabilities] = useState(() => Object.fromEntries(
    rarities.map((rarity) => [rarity.id, '0']),
  ))
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)

  useEffect(() => {
    const onKeyDown = (event) => {
      if (event.key === 'Escape' && !busy) onClose()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [busy, onClose])

  const probabilityRows = useMemo(() => rarities.map((rarity) => ({
    rarity,
    raw: probabilities[rarity.id] ?? '0',
    units: parseProbabilityUnits(probabilities[rarity.id] ?? '0'),
  })), [rarities, probabilities])
  const hasInvalidProbability = probabilityRows.some((row) => row.units === null)
  const totalUnits = hasInvalidProbability
    ? null
    : probabilityRows.reduce((total, row) => total + row.units, 0)
  const canSubmit = Boolean(
    description.trim()
    && rarities.length > 0
    && !hasInvalidProbability
    && totalUnits === HUNDRED_PERCENT_UNITS
    && !busy,
  )

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (!canSubmit) return
    setError(null)
    setBusy(true)
    try {
      const pull_rates = probabilityRows
        .filter((row) => row.units > 0)
        .map(({ rarity, units }) => ({
          id_rarity: rarity.id,
          probability: Number(formatProbability(units)),
        }))
      const created = await createAdminSlotPullType(
        { description: description.trim(), pull_rates },
        token,
      )
      onSaved(created)
    } catch (cause) {
      setError(cause)
    } finally {
      setBusy(false)
    }
  }

  return (
    <div
      className="bo-overlay"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget && !busy) onClose()
      }}
    >
      <div className="bo-modal bo-slot-modal" role="dialog" aria-modal="true" aria-labelledby="bo-slot-modal-title">
        <div className="bo-modal-head">
          <h2 id="bo-slot-modal-title">Nuovo tipo di slot</h2>
          <button type="button" className="bo-close-btn" disabled={busy} onClick={onClose} aria-label="Chiudi">
            <X size={20} />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="bo-modal-form">
          <div className="bo-modal-body">
            <AdminErrorBanner error={error} onDismiss={() => setError(null)} />
            <label className="bo-field">
              Descrizione *
              <input
                type="text"
                required
                maxLength={100}
                placeholder="Es. SLOT_SPECIALE"
                value={description}
                onChange={(event) => setDescription(event.target.value)}
              />
            </label>

            <div className="bo-slot-probabilities">
              <div className="bo-slot-probability-head">
                <strong>Probabilità per rarità attiva</strong>
                <span className={totalUnits === HUNDRED_PERCENT_UNITS ? 'is-valid' : 'is-invalid'}>
                  Totale: {totalUnits === null ? '—' : `${formatProbability(totalUnits)}%`}
                </span>
              </div>
              {rarities.length === 0 ? (
                <p className="bo-empty-inline">Crea prima almeno una rarità attiva.</p>
              ) : (
                <div className="bo-slot-probability-grid">
                  {probabilityRows.map(({ rarity, raw, units }) => (
                    <label key={rarity.id}>
                      <span>{rarity.name} <small>{rarity.code}</small></span>
                      <div className="bo-percent-input">
                        <input
                          type="number"
                          min="0"
                          max="100"
                          step="0.0001"
                          inputMode="decimal"
                          value={raw}
                          aria-label={`Probabilità ${rarity.name}`}
                          aria-invalid={units === null}
                          onChange={(event) => setProbabilities((current) => ({
                            ...current,
                            [rarity.id]: event.target.value,
                          }))}
                        />
                        <span>%</span>
                      </div>
                    </label>
                  ))}
                </div>
              )}
              {hasInvalidProbability && (
                <p className="bo-field-error">Inserisci percentuali da 0 a 100 con al massimo quattro decimali.</p>
              )}
            </div>
          </div>

          <div className="bo-modal-foot">
            <button type="button" className="btn-outline" disabled={busy} onClick={onClose}>
              ANNULLA
            </button>
            <button type="submit" className="btn-primary bo-submit-btn" disabled={!canSubmit}>
              {busy ? 'SALVATAGGIO…' : 'CREA PROFILO'}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}
