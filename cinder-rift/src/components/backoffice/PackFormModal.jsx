import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  CheckSquare,
  Image as ImageIcon,
  Info,
  Package,
  RefreshCw,
  Search,
  Sparkles,
  Square,
  X,
} from 'lucide-react'
import {
  createPack,
  getAdminCards,
  getAdminPackById,
  getCardById,
  updatePack,
} from '../../services/adminService.js'
import { ApiError } from '../../services/api.js'
import { useDebouncedValue } from '../../hooks/useDebouncedValue.js'
import RequestState from '../ui/RequestState.jsx'
import AdminErrorBanner from './AdminErrorBanner.jsx'

const MAX_INT32 = 2147483647

function parseIntStrict(value) {
  if (value === '' || value === null || value === undefined) return Number.NaN
  const trimmed = String(value).trim()
  if (!/^-?\d+$/.test(trimmed)) return Number.NaN
  const num = Number(trimmed)
  if (!Number.isInteger(num) || num < 0 || num > MAX_INT32) return Number.NaN
  return num
}

function parsePositiveIdStrict(value) {
  const num = parseIntStrict(value)
  if (!Number.isInteger(num) || num <= 0) return Number.NaN
  return num
}

function formatArtworkOption(art) {
  return `#${art.id} · Standard ${art.standard}% · Extended ${art.extended_art}% · Full ${art.full_art}% · Alternate ${art.alternate_art}%`
}

function formatSlotTypeOption(slot) {
  const rates = Array.isArray(slot.pull_rates)
    ? slot.pull_rates.map((r) => `${r.rarity_code} ${r.probability}%`).join(', ')
    : ''
  return `#${slot.id} · ${slot.description}${rates ? ` (${rates})` : ''}`
}

function cardArtThumb(card) {
  return card?.artworks?.find((a) => a.artCode === 'STANDARD')?.imageUrl
    || card?.artworks?.find((a) => a.imageUrl)?.imageUrl
    || null
}

function FilterCheckGroup({ title, options, selected, onChange, emptyFallbackValue, onEmptyFallbackChange }) {
  const mergedCodes = useMemo(() => {
    const map = new Map()
    for (const opt of options) {
      if (opt.code) map.set(opt.code, opt)
    }
    for (const code of selected) {
      if (code && !map.has(code)) {
        map.set(code, { id: code, code, name: code })
      }
    }
    return [...map.values()]
  }, [options, selected])

  const selectedSet = new Set(selected)

  const toggleCode = (code) => {
    if (selectedSet.has(code)) {
      onChange(selected.filter((item) => item !== code))
    } else {
      onChange([...selected, code])
    }
  }

  return (
    <div className="bo-filter-group">
      <div className="bo-filter-group-head">
        <strong>{title} *</strong>
        {mergedCodes.length > 0 && (
          <div className="bo-filter-group-actions">
            <button type="button" onClick={() => onChange(mergedCodes.map((o) => o.code))}>
              Tutti
            </button>
            <button type="button" onClick={() => onChange([])}>
              Nessuno
            </button>
          </div>
        )}
      </div>

      {mergedCodes.length > 0 ? (
        <div className="bo-check-grid">
          {mergedCodes.map((opt) => {
            const checked = selectedSet.has(opt.code)
            return (
              <label key={opt.code} className={`bo-check-pill ${checked ? 'checked' : ''}`}>
                <input
                  type="checkbox"
                  checked={checked}
                  onChange={() => toggleCode(opt.code)}
                />
                {checked ? <CheckSquare size={15} /> : <Square size={15} />}
                <span>{opt.name}</span>
                <small>{opt.code}</small>
              </label>
            )
          })}
        </div>
      ) : (
        <input
          type="text"
          placeholder="Codici separati da virgola (es. CYB, SAP)"
          value={emptyFallbackValue}
          onChange={(event) => onEmptyFallbackChange(event.target.value)}
        />
      )}
    </div>
  )
}

function CatalogCardPicker({ activeSlotKey, token, onSelect, onClose }) {
  const [search, setSearch] = useState('')
  const debouncedSearch = useDebouncedValue(search, 250)
  const [page, setPage] = useState(0)
  const [items, setItems] = useState([])
  const [totalPages, setTotalPages] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  const load = useCallback(async (signal) => {
    setLoading(true)
    setError(null)
    try {
      const res = await getAdminCards({ page, size: 12, name: debouncedSearch }, token, signal)
      if (signal?.aborted) return
      setItems(res.items)
      setTotalPages(res.totalPages)
    } catch (cause) {
      if (signal?.aborted || cause?.name === 'AbortError') return
      setError(cause)
    } finally {
      if (!signal?.aborted) setLoading(false)
    }
  }, [token, page, debouncedSearch])

  useEffect(() => {
    const controller = new AbortController()
    void load(controller.signal)
    return () => controller.abort()
  }, [load])

  return (
    <div className="bo-picker-drawer" role="region" aria-label={`Selezione carta per ${activeSlotKey}`}>
      <div className="bo-picker-head">
        <h4>Seleziona carta reale dal catalogo per <code>{activeSlotKey}</code></h4>
        <button type="button" className="bo-close-btn" onClick={onClose} aria-label="Chiudi selettore carta">
          <X size={18} />
        </button>
      </div>

      <div className="bo-picker-search">
        <Search size={16} />
        <input
          type="search"
          placeholder="Cerca nel catalogo per nome..."
          value={search}
          onChange={(event) => {
            setSearch(event.target.value)
            setPage(0)
          }}
        />
      </div>

      {loading && <RequestState status="loading" />}
      {error && <AdminErrorBanner error={error} />}
      {!loading && !error && items.length === 0 && (
        <p className="bo-empty-inline">Nessuna carta trovata nel catalogo.</p>
      )}

      {!loading && !error && items.length > 0 && (
        <>
          <div className="bo-picker-grid">
            {items.map((card) => {
              const thumb = cardArtThumb(card)
              return (
                <button
                  key={card.id}
                  type="button"
                  className="bo-picker-card"
                  onClick={() => onSelect(card)}
                >
                  {thumb ? (
                    <img src={thumb} alt={card.name} />
                  ) : (
                    <span className="bo-picker-thumb-fallback"><ImageIcon size={18} /></span>
                  )}
                  <span className="bo-picker-card-info">
                    <strong>#{card.id} · {card.name}</strong>
                    <small>{card.rarity?.code || 'N/D'} · {card.faction?.code || 'NEUTRAL'}</small>
                  </span>
                </button>
              )
            })}
          </div>

          {totalPages > 1 && (
            <div className="bo-picker-pager">
              <button
                type="button"
                className="btn-outline bo-btn-sm"
                disabled={page <= 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
              >
                Precedente
              </button>
              <span>Pagina {page + 1} / {totalPages}</span>
              <button
                type="button"
                className="btn-outline bo-btn-sm"
                disabled={page + 1 >= totalPages}
                onClick={() => setPage((p) => p + 1)}
              >
                Successiva
              </button>
            </div>
          )}
        </>
      )}
    </div>
  )
}

function buildCreateState(catalogLookups, packLookups, slotPullTypes) {
  const defaultCardNumber = 5
  const defaultSlotId = slotPullTypes[0]?.id ? String(slotPullTypes[0].id) : ''
  const defaultArtRateId = packLookups.artworkPullRates[0]?.id ? String(packLookups.artworkPullRates[0].id) : ''
  const defaultRarityCode = catalogLookups.rarities[0]?.code || 'COMMON'
  const bestRarityCode = catalogLookups.rarities[catalogLookups.rarities.length - 1]?.code || 'LEGENDARY'

  return {
    pack_name: '',
    pack_price: '100',
    is_acquirable: false,
    pack_image_url: '',
    id_artwork_pull_rates: defaultArtRateId,
    allowed_factions: catalogLookups.factions.map((f) => f.code),
    allowed_types: catalogLookups.types.map((t) => t.code),
    allowed_expansions: catalogLookups.expansions.map((e) => e.code),
    allowed_rarities: catalogLookups.rarities.map((r) => r.code),
    pack_description_text: '',
    card_number: String(defaultCardNumber),
    granted_number: '0',
    granted_rarity: defaultRarityCode,
    best_pull_rarity: bestRarityCode,
    example_pull: {},
    pack_slots: Array.from({ length: defaultCardNumber }, () => defaultSlotId),
    mercy_enabled: false,
    mercy_threshold: '10',
    mercy_rarity: catalogLookups.rarities.find((r) => r.code === 'EPIC')?.id
      ? String(catalogLookups.rarities.find((r) => r.code === 'EPIC').id)
      : '',
    mercy_slot_pull_type: '',
  }
}

function buildEditState(pack) {
  const cardNumber = pack.pack_description?.card_number ?? pack.pack_slots?.length ?? 5
  const mercyActive = pack.mercy_threshold !== null && pack.mercy_threshold !== undefined
    && pack.mercy_rarity !== null && pack.mercy_rarity !== undefined

  return {
    pack_name: pack.pack_name ?? '',
    pack_price: String(pack.pack_price ?? 0),
    is_acquirable: Boolean(pack.is_acquirable),
    pack_image_url: pack.pack_image_url ?? '',
    id_artwork_pull_rates: pack.id_artwork_pull_rates ? String(pack.id_artwork_pull_rates) : '',
    allowed_factions: Array.isArray(pack.allowed_factions) ? [...pack.allowed_factions] : [],
    allowed_types: Array.isArray(pack.allowed_types) ? [...pack.allowed_types] : [],
    allowed_expansions: Array.isArray(pack.allowed_expansions) ? [...pack.allowed_expansions] : [],
    allowed_rarities: Array.isArray(pack.allowed_rarities) ? [...pack.allowed_rarities] : [],
    pack_description_text: pack.pack_description?.pack_description ?? '',
    card_number: String(cardNumber),
    granted_number: String(pack.pack_description?.granted_number ?? 0),
    granted_rarity: pack.pack_description?.granted_rarity ?? 'COMMON',
    best_pull_rarity: pack.pack_description?.best_pull_rarity ?? 'LEGENDARY',
    example_pull: pack.pack_description?.example_pull ? { ...pack.pack_description.example_pull } : {},
    pack_slots: Array.isArray(pack.pack_slots) ? pack.pack_slots.map(String) : [],
    mercy_enabled: mercyActive,
    mercy_threshold: pack.mercy_threshold ? String(pack.mercy_threshold) : '10',
    mercy_rarity: pack.mercy_rarity ? String(pack.mercy_rarity) : '',
    mercy_slot_pull_type: pack.mercy_slot_pull_type ? String(pack.mercy_slot_pull_type) : '',
  }
}

export default function PackFormModal({
  packId,
  catalogLookups,
  packLookups,
  slotPullTypes = [],
  token,
  onSaved,
  onClose,
}) {
  const isEdit = Number.isInteger(packId) && packId > 0
  const [loading, setLoading] = useState(isEdit)
  const [loadError, setLoadError] = useState(null)
  const [loadedPack, setLoadedPack] = useState(null)
  const [form, setForm] = useState(() => buildCreateState(catalogLookups, packLookups, slotPullTypes))
  const [fallbackFilters, setFallbackFilters] = useState({
    allowed_factions: '',
    allowed_types: '',
    allowed_expansions: '',
    allowed_rarities: '',
  })
  const [activePickerSlot, setActivePickerSlot] = useState(null)
  const [refreshingPreviews, setRefreshingPreviews] = useState(false)
  const [imgPreviewFailed, setImgPreviewFailed] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)

  useEffect(() => {
    if (!isEdit) return undefined
    const controller = new AbortController()
    setLoading(true)
    setLoadError(null)
    getAdminPackById(packId, token, controller.signal)
      .then((data) => {
        if (controller.signal.aborted) return
        setLoadedPack(data)
        setForm(buildEditState(data))
      })
      .catch((cause) => {
        if (controller.signal.aborted) return
        setLoadError(cause)
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false)
      })
    return () => controller.abort()
  }, [isEdit, packId, token])

  useEffect(() => {
    setImgPreviewFailed(false)
  }, [form.pack_image_url])

  useEffect(() => {
    const onKeyDown = (event) => {
      if (event.key === 'Escape' && !busy) {
        if (activePickerSlot) setActivePickerSlot(null)
        else onClose()
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [busy, activePickerSlot, onClose])

  const artworkOptions = useMemo(() => {
    const map = new Map(packLookups.artworkPullRates.map((item) => [item.id, item]))
    if (loadedPack?.artwork_pull_rates?.id && !map.has(loadedPack.artwork_pull_rates.id)) {
      map.set(loadedPack.artwork_pull_rates.id, loadedPack.artwork_pull_rates)
    }
    return [...map.values()].sort((a, b) => a.id - b.id)
  }, [packLookups.artworkPullRates, loadedPack])

  const slotTypeOptions = useMemo(() => {
    const map = new Map(slotPullTypes.map((item) => [item.id, item]))
    if (Array.isArray(loadedPack?.slot_pull_types)) {
      for (const slot of loadedPack.slot_pull_types) {
        if (slot?.id && !map.has(slot.id)) map.set(slot.id, slot)
      }
    }
    return [...map.values()].sort((a, b) => a.id - b.id)
  }, [slotPullTypes, loadedPack])

  const rarityCodeOptions = useMemo(() => {
    const set = new Set(catalogLookups.rarities.map((r) => r.code).filter(Boolean))
    if (form.granted_rarity) set.add(form.granted_rarity)
    if (form.best_pull_rarity) set.add(form.best_pull_rarity)
    return [...set]
  }, [catalogLookups.rarities, form.granted_rarity, form.best_pull_rarity])

  const cardCount = useMemo(() => {
    const n = parsePositiveIdStrict(form.card_number)
    return Number.isInteger(n) ? Math.min(n, 30) : 1
  }, [form.card_number])

  const updateCardNumber = (rawValue) => {
    setForm((prev) => {
      const parsed = parsePositiveIdStrict(rawValue)
      if (!Number.isInteger(parsed)) {
        return { ...prev, card_number: rawValue }
      }
      const bounded = Math.min(parsed, 30)
      const defaultSlot = slotTypeOptions[0]?.id ? String(slotTypeOptions[0].id) : ''
      const nextSlots = Array.from({ length: bounded }, (_, idx) => prev.pack_slots[idx] ?? defaultSlot)
      return {
        ...prev,
        card_number: rawValue,
        pack_slots: nextSlots,
      }
    })
  }

  const updateSlot = (index, value) => {
    setForm((prev) => ({
      ...prev,
      pack_slots: prev.pack_slots.map((slot, idx) => (idx === index ? value : slot)),
    }))
  }

  const handleSelectPreviewCard = (card) => {
    if (!activePickerSlot) return
    setForm((prev) => ({
      ...prev,
      example_pull: {
        ...prev.example_pull,
        [activePickerSlot]: card,
      },
    }))
    setActivePickerSlot(null)
  }

  const refreshExamplePreviewsFromCatalog = async () => {
    if (refreshingPreviews) return
    setRefreshingPreviews(true)
    setError(null)
    try {
      const nextMap = { ...form.example_pull }
      for (let i = 1; i <= cardCount; i++) {
        const key = `card${i}`
        const current = nextMap[key]
        if (current?.id) {
          nextMap[key] = await getCardById(current.id, token)
        }
      }
      setForm((prev) => ({ ...prev, example_pull: nextMap }))
    } catch (cause) {
      setError(cause)
    } finally {
      setRefreshingPreviews(false)
    }
  }

  const resolveFilterCodes = (key) => {
    const selected = form[key]
    if (selected.length > 0) return [...new Set(selected)]
    const raw = fallbackFilters[key]
    if (!raw.trim()) return []
    return [...new Set(raw.split(',').map((s) => s.trim()).filter(Boolean))]
  }

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (busy) return
    setError(null)

    const packName = form.pack_name.trim()
    if (!packName) {
      setError(new ApiError('Il nome del pacchetto è obbligatorio.', 400))
      return
    }

    const packPrice = parseIntStrict(form.pack_price)
    if (!Number.isInteger(packPrice) || packPrice < 0) {
      setError(new ApiError('Il prezzo in Scaglie deve essere un intero maggiore o uguale a 0.', 400))
      return
    }

    const artworkRatesId = parsePositiveIdStrict(form.id_artwork_pull_rates)
    if (!Number.isInteger(artworkRatesId)) {
      setError(new ApiError('Seleziona o inserisci un ID positivo valido per artwork_pull_rates.', 400))
      return
    }

    const allowedFactions = resolveFilterCodes('allowed_factions')
    const allowedTypes = resolveFilterCodes('allowed_types')
    const allowedExpansions = resolveFilterCodes('allowed_expansions')
    const allowedRarities = resolveFilterCodes('allowed_rarities')
    if (!allowedFactions.length || !allowedTypes.length || !allowedExpansions.length || !allowedRarities.length) {
      setError(new ApiError('Tutti e quattro i filtri (fazioni, tipi, espansioni, rarità) richiedono almeno un codice selezionato.', 400))
      return
    }

    const descText = form.pack_description_text.trim()
    if (!descText) {
      setError(new ApiError('Il testo descrittivo del pacchetto è obbligatorio.', 400))
      return
    }

    const cardNumber = parsePositiveIdStrict(form.card_number)
    if (!Number.isInteger(cardNumber) || cardNumber < 1) {
      setError(new ApiError('Il numero di carte per pacchetto (card_number) deve essere almeno 1.', 400))
      return
    }

    const grantedNumber = parseIntStrict(form.granted_number)
    if (!Number.isInteger(grantedNumber) || grantedNumber < 0 || grantedNumber > cardNumber) {
      setError(new ApiError(`granted_number deve essere compreso tra 0 e ${cardNumber}.`, 400))
      return
    }

    const grantedRarity = form.granted_rarity.trim()
    const bestPullRarity = form.best_pull_rarity.trim()
    if (!grantedRarity || !bestPullRarity) {
      setError(new ApiError('I codici rarità granted_rarity e best_pull_rarity sono obbligatori.', 400))
      return
    }

    const packSlots = []
    for (let i = 0; i < cardNumber; i++) {
      const slotId = parsePositiveIdStrict(form.pack_slots[i])
      if (!Number.isInteger(slotId)) {
        setError(new ApiError(`Lo slot #${i + 1} richiede un ID di slot_pull_types positivo valido.`, 400))
        return
      }
      packSlots.push(slotId)
    }

    const examplePull = {}
    for (let i = 1; i <= cardNumber; i++) {
      const key = `card${i}`
      const cardObj = form.example_pull[key]
      if (!cardObj || !Number.isInteger(cardObj.id) || cardObj.id <= 0) {
        setError(new ApiError(`Seleziona una carta reale dal catalogo per lo slot di anteprima ${key}.`, 400))
        return
      }
      examplePull[key] = cardObj
    }

    let mercyThreshold = null
    let mercyRarity = null
    let mercySlotPullType = null
    if (form.mercy_enabled) {
      mercyThreshold = parsePositiveIdStrict(form.mercy_threshold)
      mercyRarity = parsePositiveIdStrict(form.mercy_rarity)
      if (!Number.isInteger(mercyThreshold) || !Number.isInteger(mercyRarity)) {
        setError(new ApiError('Quando Mercy è attivo, soglia (mercy_threshold) e ID rarità (mercy_rarity) devono essere interi positivi.', 400))
        return
      }
      if (String(form.mercy_slot_pull_type).trim() !== '') {
        mercySlotPullType = parsePositiveIdStrict(form.mercy_slot_pull_type)
        if (!Number.isInteger(mercySlotPullType)) {
          setError(new ApiError('mercy_slot_pull_type deve essere un intero positivo valido o vuoto.', 400))
          return
        }
      }
    }

    const payload = {
      id_artwork_pull_rates: artworkRatesId,
      pack_name: packName,
      pack_description: {
        pack_description: descText,
        card_number: cardNumber,
        granted_number: grantedNumber,
        granted_rarity: grantedRarity,
        best_pull_rarity: bestPullRarity,
        example_pull: examplePull,
      },
      pack_price: packPrice,
      is_acquirable: Boolean(form.is_acquirable),
      pack_image_url: form.pack_image_url.trim() ? form.pack_image_url.trim() : null,
      allowed_factions: allowedFactions,
      allowed_types: allowedTypes,
      allowed_expansions: allowedExpansions,
      allowed_rarities: allowedRarities,
      mercy_threshold: mercyThreshold,
      mercy_rarity: mercyRarity,
      mercy_slot_pull_type: mercySlotPullType,
      pack_slots: packSlots,
    }

    setBusy(true)
    try {
      const saved = isEdit
        ? await updatePack(packId, payload, token)
        : await createPack(payload, token)
      onSaved(saved, isEdit)
    } catch (cause) {
      setError(cause)
    } finally {
      setBusy(false)
    }
  }

  const imagePreviewUrl = form.pack_image_url.trim()

  return (
    <div
      className="bo-overlay"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget && !busy) onClose()
      }}
    >
      <div className="bo-modal bo-form-modal bo-pack-modal" role="dialog" aria-modal="true" aria-labelledby="bo-pack-modal-title">
        <div className="bo-modal-head">
          <h2 id="bo-pack-modal-title">
            {isEdit ? `Modifica pacchetto #${packId}` : 'Nuovo pacchetto F03'}
          </h2>
          <button type="button" className="bo-close-btn" disabled={busy} onClick={onClose} aria-label="Chiudi">
            <X size={20} />
          </button>
        </div>

        {loading ? (
          <div className="bo-modal-body"><RequestState status="loading" /></div>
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
                    <strong>Attenzione riconciliazione F03:</strong> il salvataggio (<code>PUT</code>) sostituisce l’intera configurazione del pacchetto e <strong>azzera i progressi mercy</strong> accumulati dagli utenti su questo pacchetto, mantenendo invariate le copie chiuse già possedute.
                  </span>
                </div>
              )}

              <AdminErrorBanner error={error} onDismiss={() => setError(null)} />

              <div className="bo-form-section">
                <h3>Dati principali e visibilità</h3>
                <div className="form-grid bo-form-grid">
                  <label>
                    Nome pacchetto (pack_name) *
                    <input
                      type="text"
                      required
                      placeholder="Es. Frattura Instabile"
                      value={form.pack_name}
                      onChange={(event) => setForm((p) => ({ ...p, pack_name: event.target.value }))}
                    />
                  </label>

                  <label>
                    Prezzo in Scaglie (pack_price) *
                    <input
                      type="number"
                      min="0"
                      step="1"
                      required
                      value={form.pack_price}
                      onChange={(event) => setForm((p) => ({ ...p, pack_price: event.target.value }))}
                    />
                  </label>

                  <div className="bo-span-2 bo-pack-img-row">
                    <label className="bo-grow">
                      URL immagine pacchetto (pack_image_url, opzionale)
                      <input
                        type="text"
                        placeholder="/img/packs/nome-file.webp (vuoto = null)"
                        value={form.pack_image_url}
                        onChange={(event) => setForm((p) => ({ ...p, pack_image_url: event.target.value }))}
                      />
                    </label>
                    <div className="bo-pack-img-preview">
                      {imagePreviewUrl && !imgPreviewFailed ? (
                        <img
                          src={imagePreviewUrl}
                          alt="Anteprima pacchetto"
                          onError={() => setImgPreviewFailed(true)}
                        />
                      ) : (
                        <span className="bo-artwork-placeholder" title="Anteprima immagine pacchetto">
                          <Package size={22} />
                        </span>
                      )}
                    </div>
                  </div>

                  <label className="bo-checkbox-inline bo-span-2">
                    <input
                      type="checkbox"
                      checked={form.is_acquirable}
                      onChange={(event) => setForm((p) => ({ ...p, is_acquirable: event.target.checked }))}
                    />
                    <span>Acquistabile nel negozio (<code>is_acquirable</code>) — visibile agli utenti standard</span>
                  </label>

                  <div className="bo-field bo-span-2 bo-lookup-field">
                    <label>Profilo probabilità artwork (id_artwork_pull_rates) *</label>
                    <div className="bo-lookup-pair">
                      <select
                        value={artworkOptions.some((a) => String(a.id) === String(form.id_artwork_pull_rates))
                          ? String(form.id_artwork_pull_rates)
                          : ''}
                        onChange={(event) => setForm((p) => ({ ...p, id_artwork_pull_rates: event.target.value }))}
                      >
                        <option value="">
                          {artworkOptions.length > 0 ? '— Seleziona profilo artwork —' : '— Nessun profilo letto da /api/packs —'}
                        </option>
                        {artworkOptions.map((art) => (
                          <option key={art.id} value={String(art.id)}>
                            {formatArtworkOption(art)}
                          </option>
                        ))}
                      </select>
                      <input
                        type="number"
                        min="1"
                        step="1"
                        placeholder="ID"
                        value={form.id_artwork_pull_rates}
                        onChange={(event) => setForm((p) => ({ ...p, id_artwork_pull_rates: event.target.value }))}
                        aria-label="ID manuale id_artwork_pull_rates"
                      />
                    </div>
                  </div>
                </div>
              </div>

              <div className="bo-form-section">
                <h3>Pool carte ammesse (filtri cumulativi)</h3>
                <p className="bo-section-hint">
                  Ogni categoria deve avere almeno un codice selezionato. Ogni rarità con probabilità positiva negli slot o in mercy deve avere carte eleggibili con variante <code>STANDARD</code>.
                </p>
                <div className="bo-filters-stack">
                  <FilterCheckGroup
                    title="Fazioni ammesse (allowed_factions)"
                    options={catalogLookups.factions}
                    selected={form.allowed_factions}
                    onChange={(next) => setForm((p) => ({ ...p, allowed_factions: next }))}
                    emptyFallbackValue={fallbackFilters.allowed_factions}
                    onEmptyFallbackChange={(val) => setFallbackFilters((p) => ({ ...p, allowed_factions: val }))}
                  />
                  <FilterCheckGroup
                    title="Tipi ammessi (allowed_types)"
                    options={catalogLookups.types}
                    selected={form.allowed_types}
                    onChange={(next) => setForm((p) => ({ ...p, allowed_types: next }))}
                    emptyFallbackValue={fallbackFilters.allowed_types}
                    onEmptyFallbackChange={(val) => setFallbackFilters((p) => ({ ...p, allowed_types: val }))}
                  />
                  <FilterCheckGroup
                    title="Espansioni ammesse (allowed_expansions)"
                    options={catalogLookups.expansions}
                    selected={form.allowed_expansions}
                    onChange={(next) => setForm((p) => ({ ...p, allowed_expansions: next }))}
                    emptyFallbackValue={fallbackFilters.allowed_expansions}
                    onEmptyFallbackChange={(val) => setFallbackFilters((p) => ({ ...p, allowed_expansions: val }))}
                  />
                  <FilterCheckGroup
                    title="Rarità ammesse (allowed_rarities)"
                    options={catalogLookups.rarities}
                    selected={form.allowed_rarities}
                    onChange={(next) => setForm((p) => ({ ...p, allowed_rarities: next }))}
                    emptyFallbackValue={fallbackFilters.allowed_rarities}
                    onEmptyFallbackChange={(val) => setFallbackFilters((p) => ({ ...p, allowed_rarities: val }))}
                  />
                </div>
              </div>

              <div className="bo-form-section">
                <h3>Descrizione strutturata (pack_description)</h3>
                <div className="form-grid bo-form-grid">
                  <label className="bo-span-2">
                    Testo descrittivo (pack_description.pack_description) *
                    <textarea
                      rows={2}
                      required
                      placeholder="Descrizione mostrata nel negozio e nell'inventario"
                      value={form.pack_description_text}
                      onChange={(event) => setForm((p) => ({ ...p, pack_description_text: event.target.value }))}
                    />
                  </label>

                  <label>
                    Carte per pacchetto (card_number) *
                    <input
                      type="number"
                      min="1"
                      max="30"
                      step="1"
                      required
                      value={form.card_number}
                      onChange={(event) => updateCardNumber(event.target.value)}
                    />
                  </label>

                  <label>
                    Carte garantite metadata (granted_number) *
                    <input
                      type="number"
                      min="0"
                      max={cardCount}
                      step="1"
                      required
                      value={form.granted_number}
                      onChange={(event) => setForm((p) => ({ ...p, granted_number: event.target.value }))}
                    />
                  </label>

                  <label>
                    Rarità garantita metadata (granted_rarity) *
                    {rarityCodeOptions.length > 0 ? (
                      <select
                        value={form.granted_rarity}
                        onChange={(event) => setForm((p) => ({ ...p, granted_rarity: event.target.value }))}
                      >
                        {rarityCodeOptions.map((code) => (
                          <option key={code} value={code}>{code}</option>
                        ))}
                      </select>
                    ) : (
                      <input
                        type="text"
                        required
                        placeholder="Es. RARE"
                        value={form.granted_rarity}
                        onChange={(event) => setForm((p) => ({ ...p, granted_rarity: event.target.value }))}
                      />
                    )}
                  </label>

                  <label>
                    Migliore rarità ottenibile (best_pull_rarity) *
                    {rarityCodeOptions.length > 0 ? (
                      <select
                        value={form.best_pull_rarity}
                        onChange={(event) => setForm((p) => ({ ...p, best_pull_rarity: event.target.value }))}
                      >
                        {rarityCodeOptions.map((code) => (
                          <option key={code} value={code}>{code}</option>
                        ))}
                      </select>
                    ) : (
                      <input
                        type="text"
                        required
                        placeholder="Es. LEGENDARY"
                        value={form.best_pull_rarity}
                        onChange={(event) => setForm((p) => ({ ...p, best_pull_rarity: event.target.value }))}
                      />
                    )}
                  </label>
                </div>

                <div className="bo-subsection">
                  <div className="bo-section-head">
                    <div>
                      <h4>Carte di anteprima (<code>example_pull</code>: card1 … card{cardCount}) *</h4>
                      <p className="bo-section-hint">
                        Il backend richiede l’oggetto <code>CardCatalogItem</code> completo ed esatto restituito da <code>GET /api/cards</code> per ogni slot.
                      </p>
                    </div>
                    {isEdit && (
                      <button
                        type="button"
                        className="btn-outline bo-btn-sm"
                        disabled={refreshingPreviews}
                        onClick={refreshExamplePreviewsFromCatalog}
                      >
                        <RefreshCw size={15} />
                        {refreshingPreviews ? 'Riallineamento…' : 'Riallinea da catalogo'}
                      </button>
                    )}
                  </div>

                  <div className="bo-example-slots">
                    {Array.from({ length: cardCount }, (_, idx) => {
                      const key = `card${idx + 1}`
                      const chosen = form.example_pull[key]
                      const thumb = cardArtThumb(chosen)
                      const isActive = activePickerSlot === key
                      return (
                        <div key={key} className={`bo-example-slot ${isActive ? 'active' : ''}`}>
                          <span className="bo-slot-key">{key}</span>
                          {chosen ? (
                            <div className="bo-example-chosen">
                              {thumb ? (
                                <img src={thumb} alt={chosen.name} />
                              ) : (
                                <span className="bo-picker-thumb-fallback"><ImageIcon size={16} /></span>
                              )}
                              <div>
                                <strong>#{chosen.id} · {chosen.name}</strong>
                                <small>{chosen.rarity?.code || 'N/D'} · {chosen.faction?.code || 'NEUTRAL'}</small>
                              </div>
                            </div>
                          ) : (
                            <span className="bo-example-empty">Nessuna carta selezionata</span>
                          )}
                          <button
                            type="button"
                            className="btn-outline bo-btn-sm"
                            onClick={() => setActivePickerSlot(isActive ? null : key)}
                          >
                            {isActive ? 'Chiudi' : chosen ? 'Cambia' : 'Scegli carta'}
                          </button>
                        </div>
                      )
                    })}
                  </div>

                  {activePickerSlot && (
                    <CatalogCardPicker
                      activeSlotKey={activePickerSlot}
                      token={token}
                      onSelect={handleSelectPreviewCard}
                      onClose={() => setActivePickerSlot(null)}
                    />
                  )}
                </div>
              </div>

              <div className="bo-form-section">
                <h3>Configurazione slot ordinati (<code>pack_slots</code>) *</h3>
                <p className="bo-section-hint">
                  Lista ordinata di lunghezza esattamente pari a <code>card_number</code> ({cardCount}). Ogni posizione referenzia un ID di <code>slot_pull_types</code>.
                </p>
                <div className="bo-slots-list">
                  {Array.from({ length: cardCount }, (_, idx) => {
                    const slotVal = form.pack_slots[idx] ?? ''
                    const knownSelected = slotTypeOptions.some((opt) => String(opt.id) === String(slotVal))
                    return (
                      <div key={`slot-${idx + 1}`} className="bo-slot-row bo-lookup-pair">
                        <span className="bo-slot-index">Slot {idx + 1}</span>
                        <select
                          value={knownSelected ? String(slotVal) : ''}
                          onChange={(event) => updateSlot(idx, event.target.value)}
                          aria-label={`Slot ${idx + 1} profilo`}
                        >
                          <option value="">
                            {slotTypeOptions.length > 0 ? '— Seleziona profilo slot —' : '— Nessun profilo letto —'}
                          </option>
                          {slotTypeOptions.map((opt) => (
                            <option key={opt.id} value={String(opt.id)}>
                              {formatSlotTypeOption(opt)}
                            </option>
                          ))}
                        </select>
                        <input
                          type="number"
                          min="1"
                          step="1"
                          placeholder="ID"
                          value={slotVal}
                          onChange={(event) => updateSlot(idx, event.target.value)}
                          aria-label={`Slot ${idx + 1} ID manuale`}
                        />
                      </div>
                    )
                  })}
                </div>
              </div>

              <div className="bo-form-section">
                <div className="bo-section-head">
                  <div>
                    <h3><Sparkles size={17} /> Garanzia Mercy (opzionale)</h3>
                    <p className="bo-section-hint">
                      Se disabilitata, invia <code>null</code> per tutti e tre i campi mercy. Con profilo slot opzionale sostituisce l’ultimo slot prima dell’estrazione; senza profilo usa la sostituzione a rarità esatta.
                    </p>
                  </div>
                  <label className="bo-checkbox-inline">
                    <input
                      type="checkbox"
                      checked={form.mercy_enabled}
                      onChange={(event) => setForm((p) => ({ ...p, mercy_enabled: event.target.checked }))}
                    />
                    <span>Abilita Mercy</span>
                  </label>
                </div>

                {form.mercy_enabled && (
                  <div className="form-grid bo-form-grid">
                    <label>
                      Soglia aperture (mercy_threshold) *
                      <input
                        type="number"
                        min="1"
                        step="1"
                        required
                        value={form.mercy_threshold}
                        onChange={(event) => setForm((p) => ({ ...p, mercy_threshold: event.target.value }))}
                      />
                    </label>

                    <div className="bo-field bo-lookup-field">
                      <label>Rarità minima Mercy (ID numerico mercy_rarity) *</label>
                      <div className="bo-lookup-pair">
                        <select
                          value={catalogLookups.rarities.some((r) => String(r.id) === String(form.mercy_rarity))
                            ? String(form.mercy_rarity)
                            : ''}
                          onChange={(event) => setForm((p) => ({ ...p, mercy_rarity: event.target.value }))}
                        >
                          <option value="">— Seleziona rarità (ID) —</option>
                          {catalogLookups.rarities.map((r) => (
                            <option key={r.id} value={String(r.id)}>
                              #{r.id} · {r.name} ({r.code})
                            </option>
                          ))}
                        </select>
                        <input
                          type="number"
                          min="1"
                          step="1"
                          placeholder="ID"
                          value={form.mercy_rarity}
                          onChange={(event) => setForm((p) => ({ ...p, mercy_rarity: event.target.value }))}
                          aria-label="ID numerico mercy_rarity"
                        />
                      </div>
                    </div>

                    <div className="bo-field bo-span-2 bo-lookup-field">
                      <label>Profilo slot pesato Mercy (ID numerico mercy_slot_pull_type, opzionale)</label>
                      <div className="bo-lookup-pair">
                        <select
                          value={slotTypeOptions.some((s) => String(s.id) === String(form.mercy_slot_pull_type))
                            ? String(form.mercy_slot_pull_type)
                            : ''}
                          onChange={(event) => setForm((p) => ({ ...p, mercy_slot_pull_type: event.target.value }))}
                        >
                          <option value="">Nessun profilo (sostituzione a rarità esatta)</option>
                          {slotTypeOptions.map((opt) => (
                            <option key={opt.id} value={String(opt.id)}>
                              {formatSlotTypeOption(opt)}
                            </option>
                          ))}
                        </select>
                        <input
                          type="number"
                          min="1"
                          step="1"
                          placeholder="null"
                          value={form.mercy_slot_pull_type}
                          onChange={(event) => setForm((p) => ({ ...p, mercy_slot_pull_type: event.target.value }))}
                          aria-label="ID numerico mercy_slot_pull_type"
                        />
                      </div>
                    </div>
                  </div>
                )}
              </div>
            </div>

            <div className="bo-modal-foot">
              <button type="button" className="btn-outline" disabled={busy} onClick={onClose}>
                ANNULLA
              </button>
              <button type="submit" className="btn-primary bo-submit-btn" disabled={busy}>
                {busy ? 'SALVATAGGIO…' : isEdit ? 'SALVA MODIFICHE' : 'CREA PACCHETTO'}
              </button>
            </div>
          </form>
        )}
      </div>
    </div>
  )
}
