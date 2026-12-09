import { useCallback, useEffect, useState } from 'react'
import { Info, Layers, Package, Shield } from 'lucide-react'
import { useAuth } from '../context/AuthContext.jsx'
import { fetchCardCatalogLookups } from '../services/adminService.js'
import { isDevAdminPreview } from '../utils/adminAccess.js'
import CardManagementTab from '../components/backoffice/CardManagementTab.jsx'
import PackManagementTab from '../components/backoffice/PackManagementTab.jsx'
import AdminErrorBanner from '../components/backoffice/AdminErrorBanner.jsx'

const EMPTY_LOOKUPS = {
  types: [],
  rarities: [],
  factions: [],
  expansions: [],
}

export default function BackofficeScreen({ toast }) {
  const { user, token } = useAuth()
  const [activeTab, setActiveTab] = useState('cards')
  const [lookups, setLookups] = useState(EMPTY_LOOKUPS)
  const [lookupsLoading, setLookupsLoading] = useState(true)
  const [lookupsError, setLookupsError] = useState(null)
  const devPreview = isDevAdminPreview(user)

  const refreshLookups = useCallback(async (signal) => {
    if (!token) return
    setLookupsLoading(true)
    setLookupsError(null)
    try {
      const result = await fetchCardCatalogLookups(token, signal)
      if (signal?.aborted) return
      setLookups(result.lookups)
    } catch (cause) {
      if (signal?.aborted || cause?.name === 'AbortError') return
      setLookupsError(cause)
    } finally {
      if (!signal?.aborted) setLookupsLoading(false)
    }
  }, [token])

  useEffect(() => {
    const controller = new AbortController()
    void refreshLookups(controller.signal)
    return () => controller.abort()
  }, [refreshLookups])

  return (
    <main className="backoffice">
      <header className="panel bo-header">
        <div className="bo-header-copy">
          <h1>
            <Shield size={28} /> BACKOFFICE AMMINISTRATIVO
          </h1>
          <p>
            Gestione centralizzata del catalogo carte (<strong>F10</strong>) e delle configurazioni pacchetti (<strong>F03</strong>).
          </p>
        </div>

        <div className="bo-tabs" role="tablist" aria-label="Sezioni backoffice">
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'cards'}
            className={activeTab === 'cards' ? 'active' : ''}
            onClick={() => setActiveTab('cards')}
          >
            <Layers size={18} /> GESTIONE CARTE
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'packs'}
            className={activeTab === 'packs' ? 'active' : ''}
            onClick={() => setActiveTab('packs')}
          >
            <Package size={18} /> GESTIONE PACCHETTI
          </button>
        </div>
      </header>

      {devPreview && (
        <div className="bo-preview-banner" role="status">
          <Info size={18} />
          <span>
            <strong>Modalità anteprima sviluppo attiva (<code>?adminPreview=1</code>):</strong> stai visualizzando il backoffice con ruolo <code>{user?.role || 'OSPITE'}</code>. Le letture pubbliche funzionano, mentre le scritture su <code>/api/admin/**</code> richiedono un account <code>ADMIN</code> reale (altrimenti il backend risponderà <code>HTTP 403</code>).
          </span>
        </div>
      )}

      {lookupsError && (
        <AdminErrorBanner error={lookupsError} onDismiss={() => setLookupsError(null)} />
      )}

      {activeTab === 'cards' ? (
        <CardManagementTab
          token={token}
          lookups={lookups}
          lookupsLoading={lookupsLoading}
          onCatalogChanged={() => refreshLookups()}
          toast={toast}
        />
      ) : (
        <PackManagementTab
          token={token}
          catalogLookups={lookups}
          toast={toast}
        />
      )}
    </main>
  )
}
