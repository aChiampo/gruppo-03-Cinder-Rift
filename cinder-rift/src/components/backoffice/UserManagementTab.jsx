import { useCallback, useEffect, useState } from 'react'
import {
  Calendar,
  Mail,
  RefreshCw,
  Search,
  Shield,
  ShieldAlert,
  ShieldCheck,
  Trash2,
  Trophy,
  UserRound,
} from 'lucide-react'
import {
  ADMIN_USERS_PAGE_SIZE,
  deleteAdminUser,
  getAdminUsers,
  updateAdminUserRole,
} from '../../services/adminUserService.js'
import RequestState from '../ui/RequestState.jsx'
import Pagination from '../collection/Pagination.jsx'
import ConfirmModal from './ConfirmModal.jsx'

function formatRegistrationDate(value) {
  if (!value) return 'N/D'
  const parsed = new Date(value)
  if (Number.isNaN(parsed.getTime())) return String(value)
  const hasTime = typeof value === 'string' && value.includes('T')
  return new Intl.DateTimeFormat(
    'it-IT',
    hasTime
      ? { dateStyle: 'medium', timeStyle: 'short' }
      : { dateStyle: 'medium' },
  ).format(parsed)
}

function UserAvatar({ user }) {
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    setFailed(false)
  }, [user.iconUrl])

  if (!user.iconUrl || failed) {
    return (
      <span className="bo-user-avatar bo-user-avatar-empty" aria-hidden="true">
        <UserRound size={22} />
      </span>
    )
  }

  return (
    <img
      className="bo-user-avatar"
      src={user.iconUrl}
      alt={`Avatar di ${user.nickname}`}
      onError={() => setFailed(true)}
    />
  )
}

export default function UserManagementTab({ token, currentUser, toast }) {
  const [queryInput, setQueryInput] = useState('')
  const [activeQuery, setActiveQuery] = useState('')
  const [role, setRole] = useState('')
  const [includeDeleted, setIncludeDeleted] = useState(false)
  const [page, setPage] = useState(1)

  const [users, setUsers] = useState([])
  const [totalElements, setTotalElements] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [status, setStatus] = useState('loading')
  const [error, setError] = useState(null)

  const [confirmAction, setConfirmAction] = useState(null)
  const [actionBusy, setActionBusy] = useState(false)
  const [actionError, setActionError] = useState(null)

  useEffect(() => {
    const timer = setTimeout(() => {
      if (queryInput !== activeQuery) {
        setActiveQuery(queryInput)
        setPage(1)
      }
    }, 300)
    return () => clearTimeout(timer)
  }, [queryInput, activeQuery])

  const loadUsers = useCallback(async (signal) => {
    setStatus('loading')
    setError(null)
    try {
      const result = await getAdminUsers(
        {
          query: activeQuery,
          role,
          includeDeleted,
          page: page - 1,
          size: ADMIN_USERS_PAGE_SIZE,
        },
        token,
        signal,
      )
      if (signal?.aborted) return

      if (result.totalPages > 0 && page > result.totalPages) {
        setPage(result.totalPages)
        return
      }

      setUsers(result.items)
      setTotalElements(result.totalElements)
      setTotalPages(result.totalPages)
      setStatus('ready')
    } catch (cause) {
      if (signal?.aborted || cause?.name === 'AbortError') return
      setError(cause)
      setStatus('error')
    }
  }, [token, activeQuery, role, includeDeleted, page])

  useEffect(() => {
    const controller = new AbortController()
    void loadUsers(controller.signal)
    return () => controller.abort()
  }, [loadUsers])

  const handleSearchSubmit = (event) => {
    event.preventDefault()
    if (queryInput !== activeQuery) {
      setActiveQuery(queryInput)
      setPage(1)
    } else {
      void loadUsers()
    }
  }

  const handleRoleFilterChange = (event) => {
    setRole(event.target.value)
    setPage(1)
  }

  const handleIncludeDeletedChange = (event) => {
    setIncludeDeleted(event.target.checked)
    setPage(1)
  }

  const resetFilters = () => {
    setQueryInput('')
    setActiveQuery('')
    setRole('')
    setIncludeDeleted(false)
    setPage(1)
  }

  const hasFilters = Boolean(queryInput.trim() || activeQuery.trim() || role || includeDeleted)

  const openRoleModal = (item) => {
    const nextRole = item.role === 'ADMIN' ? 'USER' : 'ADMIN'
    setActionError(null)
    setConfirmAction({ type: 'role', user: item, nextRole })
  }

  const openDeleteModal = (item) => {
    setActionError(null)
    setConfirmAction({ type: 'delete', user: item })
  }

  const executeConfirmAction = async () => {
    if (!confirmAction || actionBusy) return
    setActionBusy(true)
    setActionError(null)
    try {
      if (confirmAction.type === 'role') {
        const updated = await updateAdminUserRole(confirmAction.user.id, confirmAction.nextRole, token)
        setConfirmAction(null)
        toast(
          confirmAction.nextRole === 'ADMIN'
            ? `Utente "${updated.nickname}" promosso ad ADMIN.`
            : `Utente "${updated.nickname}" retrocesso a USER.`,
        )
      } else {
        await deleteAdminUser(confirmAction.user.id, token)
        const removedNickname = confirmAction.user.nickname
        setConfirmAction(null)
        toast(`Account "${removedNickname}" eliminato logicamente.`)
      }
      await loadUsers()
    } catch (cause) {
      setActionError(cause)
      if (cause?.status === 404) {
        void loadUsers()
      }
    } finally {
      setActionBusy(false)
    }
  }

  const modalProps = (() => {
    if (!confirmAction) return null
    if (confirmAction.type === 'role') {
      const isPromotion = confirmAction.nextRole === 'ADMIN'
      return {
        title: isPromotion
          ? `Promuovi ${confirmAction.user.nickname} ad ADMIN`
          : `Retrocedi ${confirmAction.user.nickname} a USER`,
        message: isPromotion
          ? `Confermi la promozione dell’account "${confirmAction.user.nickname}" (${confirmAction.user.email}) al ruolo ADMIN?`
          : `Confermi la retrocessione dell’account "${confirmAction.user.nickname}" (${confirmAction.user.email}) al ruolo USER?`,
        warning: isPromotion
          ? 'L’utente otterrà accesso completo al Backoffice amministrativo (gestione carte, pacchetti e account utente).'
          : 'Attenzione: l’utente perderà l’accesso alle funzioni amministrative. L’operazione viene rifiutata (HTTP 409) in caso di auto-retrocessione o sull’ultimo ADMIN attivo.',
        confirmLabel: isPromotion ? 'PROMUOVI AD ADMIN' : 'RETROCEDI A USER',
        danger: !isPromotion,
      }
    }
    return {
      title: `Elimina account #${confirmAction.user.id}`,
      message: `Confermi l’eliminazione logica dell’account "${confirmAction.user.nickname}" (${confirmAction.user.email})?`,
      warning:
        'Attenzione: l’eliminazione logica revoca tutte le sessioni attive e i token di recupero, e ripulisce amicizie, richieste e annunci o trattative di scambio aperti. L’operazione viene rifiutata (HTTP 409) se rimuoverebbe l’ultimo ADMIN attivo.',
      confirmLabel: 'ELIMINA ACCOUNT',
      danger: true,
    }
  })()

  return (
    <section className="bo-tab-section" aria-label="Gestione Utenti">
      <div className="panel bo-toolbar-panel">
        <div className="bo-toolbar-top">
          <form className="bo-search-form" onSubmit={handleSearchSubmit}>
            <div className="bo-search-box">
              <Search size={17} />
              <input
                type="search"
                maxLength={100}
                placeholder="Cerca per nickname o email..."
                value={queryInput}
                onChange={(event) => setQueryInput(event.target.value)}
                aria-label="Cerca utente per nickname o email"
              />
            </div>
            <button type="submit" className="btn-outline bo-btn-sm">
              Cerca
            </button>
          </form>

          <div className="bo-filter-row">
            <select
              value={role}
              onChange={handleRoleFilterChange}
              aria-label="Filtra per ruolo"
            >
              <option value="">Tutti i ruoli</option>
              <option value="USER">USER</option>
              <option value="ADMIN">ADMIN</option>
            </select>

            <label className="bo-checkbox-inline bo-filter-check">
              <input
                type="checkbox"
                checked={includeDeleted}
                onChange={handleIncludeDeletedChange}
              />
              <span>Mostra account eliminati</span>
            </label>

            {hasFilters && (
              <button type="button" className="btn-outline bo-btn-sm" onClick={resetFilters}>
                Reset
              </button>
            )}
          </div>

          <div className="bo-toolbar-actions">
            <button
              type="button"
              className="btn-outline bo-btn-sm"
              onClick={() => { void loadUsers() }}
              aria-label="Aggiorna elenco utenti"
            >
              <RefreshCw size={16} /> Aggiorna
            </button>
          </div>
        </div>

        <div className="bo-meta-bar">
          <span>
            {status === 'ready'
              ? `${totalElements} ${totalElements === 1 ? 'account trovato' : 'account trovati'}${includeDeleted ? ' (inclusi eliminati)' : ' (solo attivi)'}`
              : 'Consultazione account utente F01'}
          </span>
          {totalPages > 1 && <span>Pagina {page} di {totalPages}</span>}
        </div>
      </div>

      <div className="panel bo-list-panel">
        {status === 'loading' && users.length === 0 && <RequestState status="loading" />}
        {status === 'error' && (
          <RequestState status="error" error={error} retry={() => { void loadUsers() }} />
        )}
        {status === 'ready' && users.length === 0 && (
          <RequestState
            empty
            emptyMessage={
              hasFilters
                ? 'Nessun account corrisponde ai filtri selezionati.'
                : 'Nessun account presente.'
            }
          />
        )}

        {users.length > 0 && status !== 'error' && (
          <>
            <div className={`bo-user-list ${status === 'loading' ? 'bo-busy' : ''}`}>
              {users.map((item) => {
                const isSelf = currentUser?.id === item.id
                const isAdmin = item.role === 'ADMIN'
                const nextRoleLabel = isAdmin ? 'Retrocedi a USER' : 'Promuovi ad ADMIN'

                return (
                  <article
                    key={item.id}
                    className={`bo-user-row ${item.deleted ? 'is-deleted' : ''}`}
                  >
                    <UserAvatar user={item} />

                    <div className="bo-user-main">
                      <div className="bo-card-title-line">
                        <span className="bo-id-badge">#{item.id}</span>
                        <h3>{item.nickname}</h3>
                        <span className={`bo-role-badge ${isAdmin ? 'admin' : 'user'}`}>
                          {isAdmin && <Shield size={12} />}
                          {item.role}
                        </span>
                        <span className={`bo-status-badge ${item.deleted ? 'deleted' : 'active'}`}>
                          {item.deleted ? 'Eliminato' : 'Attivo'}
                        </span>
                        {isSelf && (
                          <span className="bo-self-badge" title="Utente autenticato nella sessione corrente">
                            Account corrente
                          </span>
                        )}
                      </div>

                      <div className="bo-user-sub">
                        <span>
                          <Mail size={14} className="bo-cyan" /> {item.email}
                        </span>
                        <span>•</span>
                        <span>
                          <Calendar size={14} className="bo-cyan" /> Registrato il {formatRegistrationDate(item.registrationDate)}
                        </span>
                      </div>
                    </div>

                    <div className="bo-card-stats bo-user-stats" aria-label="Punti ranking">
                      <span title="Punti ranking">
                        <Trophy size={14} /> {(item.rankingPoints ?? 0).toLocaleString('it-IT')} pt
                      </span>
                    </div>

                    {!item.deleted && (
                      <div className="bo-row-actions">
                        <button
                          type="button"
                          className="btn-outline bo-btn-sm"
                          disabled={isSelf}
                          title={isSelf ? 'Account corrente: non puoi modificare il tuo ruolo' : nextRoleLabel}
                          onClick={() => openRoleModal(item)}
                        >
                          {isAdmin ? <ShieldAlert size={15} /> : <ShieldCheck size={15} />}
                          {nextRoleLabel}
                        </button>
                        <button
                          type="button"
                          className="bo-btn-danger-outline bo-btn-sm"
                          disabled={isSelf}
                          title={isSelf ? 'Account corrente: non puoi eliminare il tuo account da questa vista' : 'Elimina account'}
                          onClick={() => openDeleteModal(item)}
                        >
                          <Trash2 size={15} /> Elimina account
                        </button>
                      </div>
                    )}
                  </article>
                )
              })}
            </div>

            <Pagination page={page} pageCount={totalPages} onChange={setPage} />
          </>
        )}
      </div>

      {confirmAction && modalProps && (
        <ConfirmModal
          title={modalProps.title}
          message={modalProps.message}
          warning={modalProps.warning}
          confirmLabel={modalProps.confirmLabel}
          danger={modalProps.danger}
          busy={actionBusy}
          error={actionError}
          onConfirm={executeConfirmAction}
          onCancel={() => {
            setActionError(null)
            setConfirmAction(null)
          }}
        />
      )}
    </section>
  )
}
