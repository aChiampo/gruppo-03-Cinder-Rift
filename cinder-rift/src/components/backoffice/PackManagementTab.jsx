import { useCallback, useEffect, useMemo, useState } from 'react'
import { Coins, Edit3, Layers, Package, Plus, RefreshCw, Sparkles, Trash2 } from 'lucide-react'
import {
  deletePack,
  extractPackLookups,
  getAdminPacks,
  getAdminSlotPullTypes,
} from '../../services/adminService.js'
import RequestState from '../ui/RequestState.jsx'
import AdminErrorBanner from './AdminErrorBanner.jsx'
import ConfirmModal from './ConfirmModal.jsx'
import PackFormModal from './PackFormModal.jsx'
import SlotPullTypeFormModal from './SlotPullTypeFormModal.jsx'

function PackThumb({ pack }) {
  const [failed, setFailed] = useState(false)
  useEffect(() => {
    setFailed(false)
  }, [pack.pack_image_url])

  if (!pack.pack_image_url || failed) {
    return (
      <span className="bo-pack-thumb bo-pack-thumb-empty" aria-hidden="true">
        <Package size={24} />
      </span>
    )
  }
  return <img className="bo-pack-thumb" src={pack.pack_image_url} alt={pack.pack_name} onError={() => setFailed(true)} />
}

export default function PackManagementTab({ token, catalogLookups, lookupsLoading, toast }) {
  const [packs, setPacks] = useState([])
  const [status, setStatus] = useState('loading')
  const [error, setError] = useState(null)
  const [slotPullTypes, setSlotPullTypes] = useState([])
  const [slotTypesStatus, setSlotTypesStatus] = useState('loading')
  const [slotTypesError, setSlotTypesError] = useState(null)

  const [formState, setFormState] = useState(null) // null | { mode: 'create' } | { mode: 'edit', packId }
  const [slotTypeFormOpen, setSlotTypeFormOpen] = useState(false)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleteBusy, setDeleteBusy] = useState(false)
  const [deleteError, setDeleteError] = useState(null)

  const loadPacks = useCallback(async (signal) => {
    setStatus('loading')
    setError(null)
    try {
      const result = await getAdminPacks(token, signal)
      if (signal?.aborted) return
      setPacks(result)
      setStatus('ready')
    } catch (cause) {
      if (signal?.aborted || cause?.name === 'AbortError') return
      setError(cause)
      setStatus('error')
    }
  }, [token])

  const loadSlotPullTypes = useCallback(async (signal) => {
    setSlotTypesStatus('loading')
    setSlotTypesError(null)
    try {
      const result = await getAdminSlotPullTypes(token, signal)
      if (signal?.aborted) return
      setSlotPullTypes(result)
      setSlotTypesStatus('ready')
    } catch (cause) {
      if (signal?.aborted || cause?.name === 'AbortError') return
      setSlotTypesError(cause)
      setSlotTypesStatus('error')
    }
  }, [token])

  useEffect(() => {
    const controller = new AbortController()
    void loadPacks(controller.signal)
    return () => controller.abort()
  }, [loadPacks])

  useEffect(() => {
    const controller = new AbortController()
    void loadSlotPullTypes(controller.signal)
    return () => controller.abort()
  }, [loadSlotPullTypes])

  const packLookups = useMemo(() => extractPackLookups(packs), [packs])

  const rarityNameById = useMemo(() => {
    const map = new Map()
    for (const r of catalogLookups.rarities) map.set(r.id, r)
    return map
  }, [catalogLookups.rarities])

  const handlePackSaved = async (savedPack, isEdit) => {
    setFormState(null)
    toast(
      isEdit
        ? `Pacchetto "${savedPack.pack_name}" aggiornato (progressi mercy azzerati).`
        : `Pacchetto "${savedPack.pack_name}" creato.`,
    )
    await loadPacks()
  }

  const handleSlotTypeSaved = async (created) => {
    setSlotTypeFormOpen(false)
    await loadSlotPullTypes()
    toast(`Tipo di slot "${created.description}" creato.`)
  }

  const confirmDelete = async () => {
    if (!deleteTarget || deleteBusy) return
    setDeleteBusy(true)
    setDeleteError(null)
    try {
      await deletePack(deleteTarget.id, token)
      const removedName = deleteTarget.pack_name
      setDeleteTarget(null)
      toast(`Pacchetto "${removedName}" eliminato con rimborso automatico delle copie possedute.`)
      await loadPacks()
    } catch (cause) {
      setDeleteError(cause)
    } finally {
      setDeleteBusy(false)
    }
  }

  return (
    <section className="bo-tab-section" aria-label="Gestione Pacchetti">
      <div className="panel bo-toolbar-panel">
        <div className="bo-pack-toolbar">
          <div>
            <h2>Catalogo Pacchetti</h2>
            <p className="bo-section-hint">
              Con ruolo <code>ADMIN</code> l’elenco include sia i pacchetti acquistabili sia quelli disabilitati.
            </p>
          </div>
          <div className="bo-toolbar-actions">
            <button
              type="button"
              className="btn-outline bo-btn-sm"
              onClick={() => { void loadPacks() }}
              aria-label="Aggiorna elenco pacchetti"
            >
              <RefreshCw size={16} /> Aggiorna
            </button>
            <button
              type="button"
              className="btn-primary bo-btn-create"
              disabled={slotTypesStatus !== 'ready' || slotPullTypes.length === 0 || lookupsLoading || catalogLookups.rarities.length === 0}
              onClick={() => setFormState({ mode: 'create' })}
            >
              <Plus size={18} /> NUOVO PACCHETTO
            </button>
            <button
              type="button"
              className="btn-outline bo-btn-sm"
              disabled={slotTypesStatus === 'loading' || lookupsLoading || catalogLookups.rarities.length === 0}
              onClick={() => setSlotTypeFormOpen(true)}
            >
              <Plus size={16} /> Nuovo Tipo di Slot
            </button>
          </div>
        </div>

        <div className="bo-meta-bar">
          <span>
            {status === 'ready'
              ? `${packs.length} ${packs.length === 1 ? 'pacchetto configurato' : 'pacchetti configurati'} · ${packLookups.artworkPullRates.length} profili artwork · ${slotPullTypes.length} profili slot disponibili`
              : 'Caricamento pacchetti…'}
          </span>
        </div>
        {slotTypesStatus === 'error' && (
          <div className="bo-slot-types-error">
            <AdminErrorBanner error={slotTypesError} />
            <button type="button" className="btn-outline bo-btn-sm" onClick={() => { void loadSlotPullTypes() }}>
              RIPROVA PROFILI SLOT
            </button>
          </div>
        )}
      </div>

      <div className="panel bo-list-panel">
        {status === 'loading' && packs.length === 0 && <RequestState status="loading" />}
        {status === 'error' && (
          <div className="bo-error-wrap">
            <AdminErrorBanner error={error} />
            <button type="button" className="btn-outline" onClick={() => { void loadPacks() }}>
              RIPROVA
            </button>
          </div>
        )}
        {status === 'ready' && packs.length === 0 && (
          <RequestState empty emptyMessage="Nessun pacchetto presente nel catalogo." />
        )}

        {packs.length > 0 && status !== 'error' && (
          <div className={`bo-pack-list ${status === 'loading' ? 'bo-busy' : ''}`}>
            {packs.map((pack) => {
              const cardCount = pack.pack_description?.card_number ?? pack.pack_slots?.length ?? 0
              const hasMercy = Boolean(pack.mercy_threshold && pack.mercy_rarity)
              const mercyRarityInfo = hasMercy ? rarityNameById.get(pack.mercy_rarity) : null

              return (
                <article key={pack.id} className="bo-pack-row">
                  <PackThumb pack={pack} />

                  <div className="bo-pack-main">
                    <div className="bo-card-title-line">
                      <span className="bo-id-badge">#{pack.id}</span>
                      <h3>{pack.pack_name}</h3>
                      <span className={`bo-status-badge ${pack.is_acquirable ? 'acquirable' : 'hidden'}`}>
                        {pack.is_acquirable ? 'Acquistabile' : 'Non acquistabile'}
                      </span>
                    </div>

                    <p className="bo-pack-desc">
                      {pack.pack_description?.pack_description || 'Nessuna descrizione.'}
                    </p>

                    <div className="bo-pack-facts">
                      <span>
                        <Coins size={15} className="bo-cyan" />
                        <strong>{pack.pack_price?.toLocaleString('it-IT') ?? 0}</strong> Scaglie
                      </span>
                      <span>
                        <Layers size={15} className="bo-cyan" />
                        <strong>{cardCount}</strong> carte/pacchetto
                      </span>
                      <span>
                        <Sparkles size={15} className="bo-cyan" />
                        {hasMercy
                          ? `Mercy: soglia ${pack.mercy_threshold} · ${mercyRarityInfo ? mercyRarityInfo.code : `rarità #${pack.mercy_rarity}`}${pack.mercy_slot_pull_type ? ` (slot #${pack.mercy_slot_pull_type})` : ' (rarità esatta)'}`
                          : 'Mercy: disattivato'}
                      </span>
                    </div>

                    <div className="bo-pack-tags">
                      <span className="bo-art-badge">Artwork #{pack.id_artwork_pull_rates}</span>
                      <span className="bo-art-badge">Slot: [{pack.pack_slots?.join(', ') || '—'}]</span>
                      <span className="bo-art-badge">Fazioni: {pack.allowed_factions?.join(', ') || '—'}</span>
                      <span className="bo-art-badge">Espansioni: {pack.allowed_expansions?.join(', ') || '—'}</span>
                    </div>
                  </div>

                  <div className="bo-row-actions">
                    <button
                      type="button"
                      className="btn-outline bo-btn-sm"
                      onClick={() => setFormState({ mode: 'edit', packId: pack.id })}
                    >
                      <Edit3 size={15} /> Modifica
                    </button>
                    <button
                      type="button"
                      className="bo-btn-danger-outline bo-btn-sm"
                      onClick={() => {
                        setDeleteError(null)
                        setDeleteTarget(pack)
                      }}
                    >
                      <Trash2 size={15} /> Elimina
                    </button>
                  </div>
                </article>
              )
            })}
          </div>
        )}
      </div>

      {formState && (
        <PackFormModal
          packId={formState.mode === 'edit' ? formState.packId : null}
          catalogLookups={catalogLookups}
          packLookups={packLookups}
          slotPullTypes={slotPullTypes}
          token={token}
          onSaved={handlePackSaved}
          onClose={() => setFormState(null)}
        />
      )}

      {slotTypeFormOpen && (
        <SlotPullTypeFormModal
          catalogLookups={catalogLookups}
          token={token}
          onSaved={handleSlotTypeSaved}
          onClose={() => setSlotTypeFormOpen(false)}
        />
      )}

      {deleteTarget && (
        <ConfirmModal
          title={`Elimina pacchetto #${deleteTarget.id}`}
          message={`Confermi l’eliminazione definitiva del pacchetto "${deleteTarget.pack_name}"?`}
          warning={`Attenzione: il pacchetto verrà eliminato e tutte le copie attualmente possedute dagli utenti verranno rimborsate automaticamente in Scaglie al prezzo attuale di ${deleteTarget.pack_price?.toLocaleString('it-IT') ?? 0} Scaglie per unità, rimuovendo anche i relativi progressi mercy.`}
          confirmLabel="ELIMINA E RIMBORSA"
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
