import { useEffect, useMemo, useState } from 'react'
import { Image as ImageIcon, Info, Plus, RefreshCw, Trash2, X } from 'lucide-react'
import {
  ALLOWED_ART_CODES,
  createCard,
  getCardById,
  getAdminEffects,
  updateCard,
} from '../../services/adminService.js'
import { ApiError } from '../../services/api.js'
import RequestState from '../ui/RequestState.jsx'
import AdminErrorBanner from './AdminErrorBanner.jsx'
import CardEffectsEditor, { buildCardEffectsPayload } from './CardEffectsEditor.jsx'

const ART_CODE_LABELS = {
  STANDARD: 'Standard (STANDARD)',
  EXTENDED_ART: 'Extended Art (EXTENDED_ART)',
  FULL_ART: 'Full Art (FULL_ART)',
  ALTERNATE_ART: 'Alternate Art (ALTERNATE_ART)',
}

const MAX_INT32 = 2147483647
const MIN_INT32 = -2147483648

function parseOptionalInt(value) {
  if (value === '' || value === null || value === undefined) return null
  const trimmed = String(value).trim()
  if (!trimmed) return null
  if (!/^-?\d+$/.test(trimmed)) return Number.NaN
  const num = Number(trimmed)
  if (!Number.isInteger(num) || num < MIN_INT32 || num > MAX_INT32) return Number.NaN
  return num
}

function parsePositiveIdOrNull(value) {
  const num = parseOptionalInt(value)
  if (num === null) return null
  if (!Number.isInteger(num) || num <= 0) return Number.NaN
  return num
}

function LookupIdField({ label, value, onChange, options, currentRef }) {
  const mergedOptions = useMemo(() => {
    const map = new Map(options.map((item) => [item.id, item]))
    if (currentRef?.id && !map.has(currentRef.id)) {
      map.set(currentRef.id, {
        id: currentRef.id,
        code: currentRef.code || '',
        name: currentRef.name || currentRef.code || `#${currentRef.id}`,
      })
    }
    return [...map.values()]
  }, [options, currentRef])

  const selectedInOptions = value !== '' && mergedOptions.some((opt) => String(opt.id) === String(value))

  return (
    <div className="bo-field bo-lookup-field">
      <label>{label}</label>
      <div className="bo-lookup-pair">
        <select
          value={selectedInOptions ? String(value) : ''}
          onChange={(event) => onChange(event.target.value)}
          aria-label={`${label} (selezione)`}
        >
          <option value="">{mergedOptions.length > 0 ? '— Non impostato —' : '— Catalogo vuoto —'}</option>
          {mergedOptions.map((opt) => (
            <option key={opt.id} value={String(opt.id)}>
              #{opt.id} · {opt.name}{opt.code ? ` (${opt.code})` : ''}
            </option>
          ))}
        </select>
        <input
          type="number"
          min="1"
          step="1"
          placeholder="ID"
          value={value}
          onChange={(event) => onChange(event.target.value)}
          aria-label={`${label} (ID numerico)`}
          title="ID numerico (fallback manuale)"
        />
      </div>
    </div>
  )
}

function ArtworkRow({ index, artwork, usedCodes, onChange, onRemove }) {
  const [imgFailed, setImgFailed] = useState(false)
  const previewUrl = artwork.imageUrl.trim()

  useEffect(() => {
    setImgFailed(false)
  }, [previewUrl])

  return (
    <div className="bo-artwork-row">
      <div className="bo-artwork-preview">
        {previewUrl && !imgFailed ? (
          <img src={previewUrl} alt={`Anteprima ${artwork.artCode}`} onError={() => setImgFailed(true)} />
        ) : (
          <span className="bo-artwork-placeholder" title={previewUrl ? 'Immagine non caricata' : 'Nessun URL'}>
            <ImageIcon size={20} />
          </span>
        )}
      </div>

      <div className="bo-artwork-fields">
        <div className="bo-field">
          <label htmlFor={`bo-art-code-${index}`}>Codice artwork *</label>
          <select
            id={`bo-art-code-${index}`}
            value={artwork.artCode}
            onChange={(event) => onChange(index, { ...artwork, artCode: event.target.value })}
          >
            {ALLOWED_ART_CODES.map((code) => (
              <option
                key={code}
                value={code}
                disabled={code !== artwork.artCode && usedCodes.has(code)}
              >
                {ART_CODE_LABELS[code]}
              </option>
            ))}
          </select>
        </div>

        <div className="bo-field bo-grow">
          <label htmlFor={`bo-art-url-${index}`}>URL immagine (opzionale)</label>
          <input
            id={`bo-art-url-${index}`}
            type="text"
            placeholder="/img/cards/nome-carta.webp (vuoto = null)"
            value={artwork.imageUrl}
            onChange={(event) => onChange(index, { ...artwork, imageUrl: event.target.value })}
          />
        </div>
      </div>

      <button
        type="button"
        className="bo-icon-danger-btn"
        onClick={() => onRemove(index)}
        aria-label={`Rimuovi variante ${artwork.artCode}`}
        title="Rimuovi variante"
      >
        <Trash2 size={17} />
      </button>
    </div>
  )
}

function toInitialForm(card) {
  if (!card) {
    return {
      name: '',
      description: '',
      typeId: '',
      rarityId: '',
      factionId: '',
      expansionId: '',
      energyCost: '',
      power: '',
      attack: '',
      defense: '',
      artworks: [{ artCode: 'STANDARD', imageUrl: '' }],
      effects: [],
    }
  }
  return {
    name: card.name ?? '',
    description: '',
    typeId: card.type?.id ? String(card.type.id) : '',
    rarityId: card.rarity?.id ? String(card.rarity.id) : '',
    factionId: card.faction?.id ? String(card.faction.id) : '',
    expansionId: card.expansion?.id ? String(card.expansion.id) : '',
    energyCost: card.energyCost ?? '',
    power: card.power ?? '',
    attack: card.attack ?? '',
    defense: card.defense ?? '',
    artworks: Array.isArray(card.artworks)
      ? card.artworks.map((art) => ({
          artCode: art.artCode,
          imageUrl: art.imageUrl ?? '',
        }))
      : [],
    effects: Array.isArray(card.effects)
      ? [...card.effects]
          .sort((left, right) => (left.executionOrder ?? 0) - (right.executionOrder ?? 0))
          .map((effect) => ({
            effectId: Number(effect.effectId),
            parameters: effect.parameters && typeof effect.parameters === 'object'
              ? { ...effect.parameters }
              : {},
          }))
      : [],
  }
}

export default function CardFormModal({ cardId, lookups, token, onSaved, onClose }) {
  const isEdit = Number.isInteger(cardId) && cardId > 0
  const [loading, setLoading] = useState(isEdit)
  const [loadError, setLoadError] = useState(null)
  const [loadedCard, setLoadedCard] = useState(null)
  const [form, setForm] = useState(() => toInitialForm(null))
  const [effectDefinitions, setEffectDefinitions] = useState([])
  const [effectsStatus, setEffectsStatus] = useState('loading')
  const [effectsError, setEffectsError] = useState(null)
  const [effectsRetry, setEffectsRetry] = useState(0)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)

  useEffect(() => {
    if (!isEdit) return undefined
    const controller = new AbortController()
    setLoading(true)
    setLoadError(null)
    getCardById(cardId, token, controller.signal)
      .then((data) => {
        if (controller.signal.aborted) return
        setLoadedCard(data)
        setForm(toInitialForm(data))
      })
      .catch((cause) => {
        if (controller.signal.aborted) return
        setLoadError(cause)
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false)
      })
    return () => controller.abort()
  }, [isEdit, cardId, token])

  useEffect(() => {
    const controller = new AbortController()
    setEffectsStatus('loading')
    setEffectsError(null)
    getAdminEffects(token, controller.signal)
      .then((data) => {
        if (controller.signal.aborted) return
        setEffectDefinitions(data)
        setEffectsStatus('ready')
      })
      .catch((cause) => {
        if (controller.signal.aborted || cause?.name === 'AbortError') return
        setEffectsError(cause)
        setEffectsStatus('error')
      })
    return () => controller.abort()
  }, [token, effectsRetry])

  useEffect(() => {
    const onKeyDown = (event) => {
      if (event.key === 'Escape' && !busy) onClose()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [busy, onClose])

  const usedArtCodes = new Set(form.artworks.map((item) => item.artCode))
  const nextAvailableArtCode = ALLOWED_ART_CODES.find((code) => !usedArtCodes.has(code))

  const updateField = (field, value) => {
    setForm((prev) => ({ ...prev, [field]: value }))
  }

  const updateArtwork = (index, nextArtwork) => {
    setForm((prev) => ({
      ...prev,
      artworks: prev.artworks.map((item, idx) => (idx === index ? nextArtwork : item)),
    }))
  }

  const removeArtwork = (index) => {
    setForm((prev) => ({
      ...prev,
      artworks: prev.artworks.filter((_, idx) => idx !== index),
    }))
  }

  const addArtwork = () => {
    if (!nextAvailableArtCode) return
    setForm((prev) => ({
      ...prev,
      artworks: [...prev.artworks, { artCode: nextAvailableArtCode, imageUrl: '' }],
    }))
  }

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (busy) return
    setError(null)
    if (effectsStatus !== 'ready') {
      setError(new ApiError('Caricamento del catalogo effetti non completato. Riprova prima di salvare.', 400))
      return
    }

    const trimmedName = form.name.trim()
    if (!trimmedName) {
      setError(new ApiError('Il nome della carta è obbligatorio.', 400))
      return
    }

    const typeId = parsePositiveIdOrNull(form.typeId)
    const rarityId = parsePositiveIdOrNull(form.rarityId)
    const factionId = parsePositiveIdOrNull(form.factionId)
    const expansionId = parsePositiveIdOrNull(form.expansionId)
    if ([typeId, rarityId, factionId, expansionId].some(Number.isNaN)) {
      setError(new ApiError('Gli ID di tipo, rarità, fazione ed espansione devono essere interi positivi oppure vuoti.', 400))
      return
    }

    const energyCost = parseOptionalInt(form.energyCost)
    const power = parseOptionalInt(form.power)
    const attack = parseOptionalInt(form.attack)
    const defense = parseOptionalInt(form.defense)
    if ([energyCost, power, attack, defense].some(Number.isNaN)) {
      setError(new ApiError('Costo energia, potenza, attacco e difesa devono essere numeri interi validi.', 400))
      return
    }

    const seenCodes = new Set()
    const seenUrls = new Set()
    const artworks = []
    for (const item of form.artworks) {
      if (!ALLOWED_ART_CODES.includes(item.artCode)) {
        setError(new ApiError(`Codice artwork non ammesso: ${item.artCode}`, 400))
        return
      }
      if (seenCodes.has(item.artCode)) {
        setError(new ApiError(`Codice artwork duplicato: ${item.artCode}`, 400))
        return
      }
      seenCodes.add(item.artCode)
      const trimmedUrl = item.imageUrl.trim()
      const imageUrl = trimmedUrl ? trimmedUrl : null
      if (imageUrl !== null) {
        if (seenUrls.has(imageUrl)) {
          setError(new ApiError(`URL immagine duplicato nella stessa carta: ${imageUrl}`, 400))
          return
        }
        seenUrls.add(imageUrl)
      }
      artworks.push({ artCode: item.artCode, imageUrl })
    }

    let effects
    try {
      effects = buildCardEffectsPayload(form.effects, effectDefinitions, lookups.factions)
    } catch (cause) {
      setError(new ApiError(cause.message, 400))
      return
    }

    const payload = {
      name: trimmedName,
      description: form.description.trim() ? form.description.trim() : null,
      typeId,
      energyCost,
      power,
      rarityId,
      attack,
      defense,
      factionId,
      expansionId,
      artworks,
      effects,
    }

    setBusy(true)
    try {
      const saved = isEdit
        ? await updateCard(cardId, payload, token)
        : await createCard(payload, token)
      onSaved(saved, isEdit)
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
      <div className="bo-modal bo-form-modal" role="dialog" aria-modal="true" aria-labelledby="bo-card-modal-title">
        <div className="bo-modal-head">
          <h2 id="bo-card-modal-title">
            {isEdit ? `Modifica carta #${cardId}` : 'Nuova carta nel catalogo'}
          </h2>
          <button type="button" className="bo-close-btn" disabled={busy} onClick={onClose} aria-label="Chiudi">
            <X size={20} />
          </button>
        </div>

        {loading ? (
          <div className="bo-modal-body">
            <RequestState status="loading" />
          </div>
        ) : loadError ? (
          <div className="bo-modal-body">
            <AdminErrorBanner error={loadError} />
            <div className="bo-modal-foot">
              <button type="button" className="btn-outline" onClick={onClose}>CHIUDI</button>
            </div>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="bo-modal-form">
            <div className="bo-modal-body">
              {isEdit && (
                <div className="bo-notice bo-notice-warn">
                  <Info size={18} />
                  <span>
                    <strong>Nota importante sulla descrizione:</strong> l’API di lettura (<code>GET /api/cards/{cardId}</code>) non restituisce la descrizione precedente. Salvando questa modifica il campo <code>description</code> verrà sovrascritto con il testo inserito sotto (o azzerato a <code>null</code> se lasciato vuoto).
                  </span>
                </div>
              )}

              <AdminErrorBanner error={error} onDismiss={() => setError(null)} />

              <div className="bo-form-section">
                <h3>Identità e descrizione</h3>
                <div className="form-grid bo-form-grid">
                  <label className="bo-span-2">
                    Nome carta *
                    <input
                      type="text"
                      required
                      placeholder="Es. Ash Novice"
                      value={form.name}
                      onChange={(event) => updateField('name', event.target.value)}
                    />
                  </label>
                  <label className="bo-span-2">
                    Descrizione {isEdit ? '(sovrascrive il valore attuale al salvataggio)' : '(opzionale)'}
                    <textarea
                      rows={3}
                      placeholder="Testo descrittivo o lore della carta (lascia vuoto per inviare null)"
                      value={form.description}
                      onChange={(event) => updateField('description', event.target.value)}
                    />
                  </label>
                </div>
              </div>

              <div className="bo-form-section">
                <h3>Classificazione catalogo</h3>
                <p className="bo-section-hint">
                  Opzioni ricavate dal catalogo attivo; usa il campo ID a destra come fallback manuale se il catalogo è vuoto o l’ID non è in elenco.
                </p>
                <div className="form-grid bo-form-grid">
                  <LookupIdField
                    label="Tipo (typeId)"
                    value={form.typeId}
                    onChange={(val) => updateField('typeId', val)}
                    options={lookups.types}
                    currentRef={loadedCard?.type}
                  />
                  <LookupIdField
                    label="Rarità (rarityId)"
                    value={form.rarityId}
                    onChange={(val) => updateField('rarityId', val)}
                    options={lookups.rarities}
                    currentRef={loadedCard?.rarity}
                  />
                  <LookupIdField
                    label="Fazione (factionId)"
                    value={form.factionId}
                    onChange={(val) => updateField('factionId', val)}
                    options={lookups.factions}
                    currentRef={loadedCard?.faction}
                  />
                  <LookupIdField
                    label="Espansione (expansionId)"
                    value={form.expansionId}
                    onChange={(val) => updateField('expansionId', val)}
                    options={lookups.expansions}
                    currentRef={loadedCard?.expansion}
                  />
                </div>
              </div>

              <div className="bo-form-section">
                <h3>Statistiche numeriche</h3>
                <div className="bo-stats-grid">
                  <label>
                    Costo Energia (energyCost)
                    <input
                      type="number"
                      step="1"
                      placeholder="null"
                      value={form.energyCost}
                      onChange={(event) => updateField('energyCost', event.target.value)}
                    />
                  </label>
                  <label>
                    Potenza (power)
                    <input
                      type="number"
                      step="1"
                      placeholder="null"
                      value={form.power}
                      onChange={(event) => updateField('power', event.target.value)}
                    />
                  </label>
                  <label>
                    Attacco (attack)
                    <input
                      type="number"
                      step="1"
                      placeholder="null"
                      value={form.attack}
                      onChange={(event) => updateField('attack', event.target.value)}
                    />
                  </label>
                  <label>
                    Difesa (defense)
                    <input
                      type="number"
                      step="1"
                      placeholder="null"
                      value={form.defense}
                      onChange={(event) => updateField('defense', event.target.value)}
                    />
                  </label>
                </div>
              </div>

              <div className="bo-form-section">
                <div className="bo-section-head">
                  <div>
                    <h3>Varianti Artwork</h3>
                    <p className="bo-section-hint">
                      Ammessi solo i quattro codici canonici senza duplicati nella stessa carta. Consigliata almeno la variante <code>STANDARD</code> per le carte pescabili nei pacchetti.
                    </p>
                  </div>
                  <button
                    type="button"
                    className="btn-outline bo-btn-sm"
                    disabled={!nextAvailableArtCode}
                    onClick={addArtwork}
                  >
                    <Plus size={16} /> Aggiungi variante
                  </button>
                </div>

                {form.artworks.length === 0 ? (
                  <p className="bo-empty-inline">Nessuna variante configurata (verrà inviato <code>artworks: []</code>).</p>
                ) : (
                  <div className="bo-artwork-list">
                    {form.artworks.map((art, index) => (
                      <ArtworkRow
                        key={`${art.artCode}-${index}`}
                        index={index}
                        artwork={art}
                        usedCodes={usedArtCodes}
                        onChange={updateArtwork}
                        onRemove={removeArtwork}
                      />
                    ))}
                  </div>
                )}
              </div>

              <div className="bo-form-section">
                <div className="bo-section-head">
                  <div>
                    <h3>Effetti carta</h3>
                    <p className="bo-section-hint">
                      Seleziona effetti dal catalogo, configura i parametri guidati e riordina l’esecuzione.
                    </p>
                  </div>
                </div>
                {effectsStatus === 'loading' && <RequestState status="loading" />}
                {effectsStatus === 'error' && (
                  <div className="bo-error-wrap">
                    <AdminErrorBanner error={effectsError} />
                    <button
                      type="button"
                      className="btn-outline bo-btn-sm"
                      onClick={() => setEffectsRetry((current) => current + 1)}
                    >
                      <RefreshCw size={15} /> RIPROVA EFFETTI
                    </button>
                  </div>
                )}
                {effectsStatus === 'ready' && (
                  <CardEffectsEditor
                    effects={effectDefinitions}
                    entries={form.effects}
                    factions={lookups.factions}
                    onChange={(effects) => updateField('effects', effects)}
                  />
                )}
              </div>

            </div>

            <div className="bo-modal-foot">
              <button type="button" className="btn-outline" disabled={busy} onClick={onClose}>
                ANNULLA
              </button>
              <button type="submit" className="btn-primary bo-submit-btn" disabled={busy || effectsStatus !== 'ready'}>
                {busy ? 'SALVATAGGIO…' : isEdit ? 'SALVA MODIFICHE' : 'CREA CARTA'}
              </button>
            </div>
          </form>
        )}
      </div>
    </div>
  )
}
