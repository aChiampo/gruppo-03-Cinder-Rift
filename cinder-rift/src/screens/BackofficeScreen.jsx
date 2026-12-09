import { useCallback, useEffect, useState } from 'react'
import { Layers, Package, Shield, Users } from 'lucide-react'
import { useAuth } from '../context/AuthContext.jsx'
import { fetchCardCatalogLookups } from '../services/adminService.js'
import CardManagementTab from '../components/backoffice/CardManagementTab.jsx'
import PackManagementTab from '../components/backoffice/PackManagementTab.jsx'
import UserManagementTab from '../components/backoffice/UserManagementTab.jsx'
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
            Gestione centralizzata del catalogo carte (<strong>F10</strong>), delle configurazioni pacchetti (<strong>F03</strong>) e degli account utente (<strong>F01</strong>).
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
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'users'}
            className={activeTab === 'users' ? 'active' : ''}
            onClick={() => setActiveTab('users')}
          >
            <Users size={18} /> GESTIONE UTENTI
          </button>
        </div>
      </header>

      {lookupsError && (
        <AdminErrorBanner error={lookupsError} onDismiss={() => setLookupsError(null)} />
      )}

      {activeTab === 'cards' && (
        <CardManagementTab
          token={token}
          lookups={lookups}
          lookupsLoading={lookupsLoading}
          onCatalogChanged={() => refreshLookups()}
          toast={toast}
        />
      )}

      {activeTab === 'packs' && (
        <PackManagementTab
          token={token}
          catalogLookups={lookups}
          toast={toast}
        />
      )}

      {activeTab === 'users' && (
        <UserManagementTab
          token={token}
          currentUser={user}
          toast={toast}
        />
      )}
    </main>
  )
}
