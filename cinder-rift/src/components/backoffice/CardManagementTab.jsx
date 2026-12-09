import { useCallback, useEffect, useId, useState } from 'react'
import { Edit3, Image as ImageIcon, Plus, RefreshCw, Search, Shield, Swords, Trash2, Upload, Zap } from 'lucide-react'
import { deleteCard, getAdminCards } from '../../services/adminService.js'
import { useDebouncedValue } from '../../hooks/useDebouncedValue.js'
import RequestState from '../ui/RequestState.jsx'
import Pagination from '../collection/Pagination.jsx'
import AdminErrorBanner from './AdminErrorBanner.jsx'
import CardFormModal from './CardFormModal.jsx'
import CatalogReferenceModal from './CatalogReferenceModal.jsx'
import ConfirmModal from './ConfirmModal.jsx'
import CardImportPanel from './CardImportPanel.jsx'

const PAGE_SIZE = 15

const RARITY_COLORS = {
  COMMON: '#b6c2d0',
  RARE: '#3d9bff',
  EPIC: '#b34dff',
  LEGENDARY: '#ffb629',
}

function CardThumbnail({ card }) {
  const [failed, setFailed] = useState(false)
  const art = card.artworks?.find((item) => item.artCode === 'STANDARD') || card.artworks?.[0]
  const src = art?.imageUrl

  useEffect(() => {
    setFailed(false)
  }, [src])

  if (!src || failed) {
    return (
      <span className="bo-card-thumb bo-card-thumb-empty" aria-hidden="true">
        <ImageIcon size={20} />
      </span>
    )
  }
  return <img className="bo-card-thumb" src={src} alt={card.name} onError={() => setFailed(true)} />
}

export default function CardManagementTab({ token, lookups, lookupsLoading, onCatalogChanged, toast }) {
  const importPanelId = useId()
  const [importOpen, setImportOpen] = useState(false)
  const [query, setQuery] = useState('')
  const debouncedQuery = useDebouncedValue(query, 300)
  const [faction, setFaction] = useState('')
  const [rarity, setRarity] = useState('')
  const [type, setType] = useState('')
  const [page, setPage] = useState(1)

  const [cards, setCards] = useState([])
  const [totalElements, setTotalElements] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [status, setStatus] = useState('loading')
  const [error, setError] = useState(null)

  const [formState, setFormState] = useState(null) // null | { mode: 'create' } | { mode: 'edit', cardId }
  const [referenceForm, setReferenceForm] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleteBusy, setDeleteBusy] = useState(false)
  const [deleteError, setDeleteError] = useState(null)

  const loadCards = useCallback(async (signal) => {
    setStatus('loading')
    setError(null)
    try {
      const result = await getAdminCards(
        {
          page: page - 1,
          size: PAGE_SIZE,
          name: debouncedQuery,
          faction,
          rarity,
          type,
        },
        token,
        signal,
      )
      if (signal?.aborted) return
      setCards(result.items)
      setTotalElements(result.totalElements)
      setTotalPages(result.totalPages)
      setStatus('ready')
    } catch (cause) {
      if (signal?.aborted || cause?.name === 'AbortError') return
      setError(cause)
      setStatus('error')
    }
  }, [token, page, debouncedQuery, faction, rarity, type])

  useEffect(() => {
    const controller = new AbortController()
    void loadCards(controller.signal)
    return () => controller.abort()
  }, [loadCards])

  const handleFilterChange = (setter) => (event) => {
    setter(event.target.value)
    setPage(1)
  }

  const resetFilters = () => {
    setQuery('')
    setFaction('')
    setRarity('')
    setType('')
    setPage(1)
  }

  const hasFilters = Boolean(query.trim() || faction || rarity || type)

  const handleCardSaved = async (savedCard, isEdit) => {
    setFormState(null)
    toast(isEdit ? `Carta "${savedCard.name}" aggiornata.` : `Carta "${savedCard.name}" creata nel catalogo.`)
    await Promise.all([loadCards(), onCatalogChanged?.()])
  }

  const handleReferenceSaved = async (created, kind) => {
    setReferenceForm(null)
    await onCatalogChanged?.()
    toast(kind === 'expansion'
      ? `Espansione "${created.name}" creata.`
      : `Rarità "${created.name}" creata.`)
  }

  const confirmDelete = async () => {
    if (!deleteTarget || deleteBusy) return
    setDeleteBusy(true)
    setDeleteError(null)
    try {
      await deleteCard(deleteTarget.id, token)
      const removedName = deleteTarget.name
      setDeleteTarget(null)
      toast(`Carta "${removedName}" eliminata logicamente dal catalogo.`)
      await Promise.all([loadCards(), onCatalogChanged?.()])
    } catch (cause) {
      setDeleteError(cause)
    } finally {
      setDeleteBusy(false)
    }
  }

  return (
    <section className="bo-tab-section" aria-label="Gestione Carte">
      <div className="panel bo-toolbar-panel">
        <div className="bo-toolbar-top bo-card-toolbar-top">
          <div className="bo-search-box">
            <Search size={17} />
            <input
              type="search"
              placeholder="Cerca carta per nome..."
              value={query}
              onChange={(event) => {
                setQuery(event.target.value)
                setPage(1)
              }}
              aria-label="Cerca carta per nome"
            />
          </div>

          <div className="bo-filter-row">
            <select
              value={faction}
              onChange={handleFilterChange(setFaction)}
              aria-label="Filtra per fazione"
              disabled={lookupsLoading && lookups.factions.length === 0}
            >
              <option value="">Tutte le fazioni</option>
              {lookups.factions.map((item) => (
                <option key={item.id} value={item.code}>
                  {item.name} ({item.code})
                </option>
              ))}
            </select>

            <select
              value={rarity}
              onChange={handleFilterChange(setRarity)}
              aria-label="Filtra per rarità"
              disabled={lookupsLoading && lookups.rarities.length === 0}
            >
              <option value="">Tutte le rarità</option>
              {lookups.rarities.map((item) => (
                <option key={item.id} value={item.code}>
                  {item.name} ({item.code})
                </option>
              ))}
            </select>

            <select
              value={type}
              onChange={handleFilterChange(setType)}
              aria-label="Filtra per tipo"
              disabled={lookupsLoading && lookups.types.length === 0}
            >
              <option value="">Tutti i tipi</option>
              {lookups.types.map((item) => (
                <option key={item.id} value={item.code}>
                  {item.name} ({item.code})
                </option>
              ))}
            </select>

            {hasFilters && (
              <button type="button" className="btn-outline bo-btn-sm" onClick={resetFilters}>
                Azzera
              </button>
            )}
          </div>

          <div className="bo-toolbar-actions bo-card-toolbar-actions">
            <button
              type="button"
              className="btn-outline bo-btn-sm"
              onClick={() => { void loadCards() }}
              aria-label="Aggiorna elenco carte"
            >
              <RefreshCw size={16} /> Aggiorna
            </button>
            <button
              type="button"
              className="btn-primary bo-btn-create"
              disabled={lookupsLoading}
              onClick={() => setFormState({ mode: 'create' })}
            >
              <Plus size={18} /> NUOVA CARTA
            </button>
            <button
              type="button"
              className="btn-outline bo-btn-sm bo-card-import-toggle"
              aria-expanded={importOpen}
              aria-controls={importPanelId}
              onClick={() => setImportOpen((open) => !open)}
            >
              <Upload size={16} aria-hidden="true" /> Importa csv
            </button>
          </div>
        </div>
        <div className="bo-catalog-quick-actions" aria-label="Creazione rapida catalogo">
          <button type="button" className="btn-outline bo-btn-sm" disabled={lookupsLoading} onClick={() => setReferenceForm('expansion')}>
            <Plus size={15} /> Nuova Espansione
          </button>
          <button type="button" className="btn-outline bo-btn-sm" disabled={lookupsLoading} onClick={() => setReferenceForm('rarity')}>
            <Plus size={15} /> Nuova Rarità
          </button>
        </div>

        <div className="bo-meta-bar">
          <span>
            {status === 'ready'
              ? `${totalElements} ${totalElements === 1 ? 'carta attiva' : 'carte attive'} nel catalogo`
              : 'Consultazione catalogo carte'}
          </span>
          {totalPages > 1 && <span>Pagina {page} di {totalPages}</span>}
        </div>
      </div>

      <CardImportPanel id={importPanelId} open={importOpen} token={token} onImported={async ({ importedCount }) => {
        toast(`Importazione completata: ${importedCount} carte create.`)
        await Promise.all([loadCards(), onCatalogChanged?.()])
      }} />

      <div className="panel bo-list-panel">
        {status === 'loading' && cards.length === 0 && <RequestState status="loading" />}
        {status === 'error' && (
          <div className="bo-error-wrap">
            <AdminErrorBanner error={error} />
            <button type="button" className="btn-outline" onClick={() => { void loadCards() }}>
              RIPROVA
            </button>
          </div>
        )}
        {status === 'ready' && cards.length === 0 && (
          <RequestState
            empty
            emptyMessage={hasFilters ? 'Nessuna carta corrisponde ai filtri selezionati.' : 'Il catalogo carte è attualmente vuoto.'}
          />
        )}

        {cards.length > 0 && status !== 'error' && (
          <>
            <div className={`bo-card-list ${status === 'loading' ? 'bo-busy' : ''}`}>
              {cards.map((card) => {
                const rarityColor = RARITY_COLORS[card.rarity?.code] || 'var(--cyan)'
                return (
                  <article key={card.id} className="bo-card-row">
                    <CardThumbnail card={card} />
                    <div className="bo-card-main">
                      <div className="bo-card-title-line">
                        <span className="bo-id-badge">#{card.id}</span>
                        <h3>{card.name}</h3>
                        <span className="bo-pill" style={{ '--pill-c': rarityColor }}>
                          {card.rarity?.name || card.rarity?.code || 'Senza rarità'}
                        </span>
                      </div>
                      <div className="bo-card-sub">
                        <span>{card.type?.name || 'Tipo N/D'}</span>
                        <span>•</span>
                        <span>{card.faction?.name || 'Neutrale'}</span>
                        <span>•</span>
                        <span>{card.expansion?.name || card.expansion?.code || 'Espansione N/D'}</span>
                      </div>
                      <div className="bo-card-art-badges">
                        {card.artworks?.length > 0
                          ? card.artworks.map((art) => (
                              <span key={art.cardArtId} className="bo-art-badge">
                                {art.artCode}
                              </span>
                            ))
                          : <span className="bo-art-badge muted">Nessun artwork</span>}
                      </div>
                      {card.effects?.length > 0 && (
                        <div className="bo-card-effect-badges" aria-label="Effetti associati">
                          {card.effects.map((effect) => (
                            <span key={effect.id} className="bo-effect-badge" title={effect.description}>
                              {effect.code}
                            </span>
                          ))}
                        </div>
                      )}
                    </div>

                    <div className="bo-card-stats" aria-label="Statistiche carta">
                      <span title="Costo energia"><Zap size={14} /> {card.energyCost ?? '—'}</span>
                      <span title="Potenza">PWR {card.power ?? '—'}</span>
                      <span title="Attacco"><Swords size={14} /> {card.attack ?? '—'}</span>
                      <span title="Difesa"><Shield size={14} /> {card.defense ?? '—'}</span>
                    </div>

                    <div className="bo-row-actions">
                      <button
                        type="button"
                        className="btn-outline bo-btn-sm"
                        onClick={() => setFormState({ mode: 'edit', cardId: card.id })}
                      >
                        <Edit3 size={15} /> Modifica
                      </button>
                      <button
                        type="button"
                        className="bo-btn-danger-outline bo-btn-sm"
                        onClick={() => {
                          setDeleteError(null)
                          setDeleteTarget(card)
                        }}
                      >
                        <Trash2 size={15} /> Elimina
                      </button>
                    </div>
                  </article>
                )
              })}
            </div>

            <Pagination page={page} pageCount={totalPages} onChange={setPage} />
          </>
        )}
      </div>

      {formState && (
        <CardFormModal
          cardId={formState.mode === 'edit' ? formState.cardId : null}
          lookups={lookups}
          token={token}
          onSaved={handleCardSaved}
          onClose={() => setFormState(null)}
        />
      )}

      {referenceForm && (
        <CatalogReferenceModal
          kind={referenceForm}
          token={token}
          onSaved={handleReferenceSaved}
          onClose={() => setReferenceForm(null)}
        />
      )}

      {deleteTarget && (
        <ConfirmModal
          title={`Elimina carta #${deleteTarget.id}`}
          message={`Vuoi eliminare logicamente "${deleteTarget.name}" dal catalogo?`}
          warning="Attenzione: la cancellazione logica della carta è irreversibile tramite API. L’operazione viene rifiutata (HTTP 409) se la carta è già presente in collezioni, mazzi o annunci/trattative di scambio attivi."
          confirmLabel="ELIMINA CARTA"
          busy={deleteBusy}
          error={deleteError}
          onConfirm={confirmDelete}
          onCancel={() => {
            setDeleteError(null)
            setDeleteTarget(null)
          }}
        />
      )}
    </section>
  )
}
