import { Home, Layers, BookCopy, Swords, ShoppingBag, Shield, Settings, Plus, Coins, LogOut, RefreshCw } from 'lucide-react'
import { useAuth } from '../../context/AuthContext.jsx'
import { adminNavItem, navItems } from '../../data/navigation.js'
import { canAccessBackoffice } from '../../utils/adminAccess.js'

const icons = { Home, Layers, BookCopy, Swords, ShoppingBag, Shield }

export default function Header({ page, setPage, credits, balanceError, onRefreshBalance }) {
  const { user, logout } = useAuth()
  const items = canAccessBackoffice(user) ? [...navItems, adminNavItem] : navItems
  return (
    <header className="header">
      <button className="brand" onClick={() => setPage('home')} aria-label="Cinder-Rift home">
        <img src="/img/logo-cinder-rift-bianco.png" alt="Cinder-Rift — The Cobalt Addiction" />
      </button>

      <nav className="nav">
        {items.map((n) => {
          const Icon = icons[n.icon]
          return (
            <button key={n.id} className={`nav-item ${page === n.id ? 'active' : ''}`} onClick={() => setPage(n.id)}>
              <Icon size={20} /> <span>{n.label}</span>
            </button>
          )
        })}
      </nav>

      <div className="userbox">
        <button className="profile" onClick={() => setPage('profilo')}>
          <img src={user.avatar || '/img/avatar-cyborg.jpg'} alt="" />
          <span><strong>{user.name}</strong><small>{user.rankingPoints ?? 0} punti</small></span>
        </button>
        <div
          className="credits"
          title={balanceError ? `Saldo Scaglie non aggiornato: ${balanceError.message}` : 'Saldo Scaglie (sempre visibile)'}
        >
          <Coins size={22} color="#44C3F4" />
          <b aria-live="polite">{Number.isInteger(credits) ? credits.toLocaleString('it-IT') : '—'}</b>
          {balanceError && (
            <>
              <span className="credits-error" role="status">Non aggiornato</span>
              <button className="credits-retry" onClick={onRefreshBalance} aria-label="Aggiorna saldo Scaglie">
                <RefreshCw size={15} />
              </button>
            </>
          )}
          <button className="plus" onClick={() => setPage('negozio')} aria-label="Acquista Scaglie"><Plus size={16} /></button>
        </div>
        <button className="icon-btn" onClick={() => setPage('impostazioni')} aria-label="Impostazioni"><Settings size={22} /></button>
        <button className="icon-btn" onClick={logout} aria-label="Esci" title="Esci"><LogOut size={22} /></button>
      </div>
    </header>
  )
}
