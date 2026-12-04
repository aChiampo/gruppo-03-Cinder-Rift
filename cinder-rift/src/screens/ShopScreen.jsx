import { useCallback, useEffect, useState } from 'react'
import { ShoppingBag, Package, Coins, ArrowRight, X, PackageOpen, Eye, RefreshCw, Repeat2, Megaphone, Send, Clock3 } from 'lucide-react'
import { useAuth } from '../context/AuthContext.jsx'
import { getShopData, purchasePack, openPacks } from '../services/shopService.js'
import {
  getMarketplaceAnnouncements, getMyAnnouncements, getMyNegotiations, getMyTrades,
  getTradableCards,
} from '../services/tradeService.js'
import RequestState from '../components/ui/RequestState.jsx'

const rarityColor = (rarity) => ({
  COMMON: '#b6c2d0',
  RARE: '#3d9bff',
  EPIC: '#b34dff',
  LEGENDARY: '#ffb629',
}[rarity?.code] || '#44C3F4')

function PackArt({ pack, size = 'md' }) {
  return (
    <span className={`api-pack-art api-pack-${size}`} style={{ '--pack-url': pack.pack_image_url ? `url("${pack.pack_image_url}")` : 'none' }}>
      {pack.pack_image_url
        ? <img src={pack.pack_image_url} alt="" onError={(event) => { event.currentTarget.style.display = 'none' }} />
        : <span className="api-pack-emblem"><Package size={size === 'lg' ? 54 : 38} /></span>}
      <strong>{pack.pack_name}</strong>
    </span>
  )
}

function PreviewCard({ card }) {
  if (!card) return null
  const rarity = card.rarity
  const art = card.artworks?.find((item) => item.artCode === 'STANDARD') || card.artworks?.[0]
  return (
    <div className="shop-preview-card" style={{ '--rarity': rarityColor(rarity) }}>
      {art?.imageUrl ? <img src={art.imageUrl} alt={card.name} /> : <span className="shop-card-fallback">{card.name}</span>}
      <strong>{card.name}</strong>
      <small>{rarity?.name || rarity?.code || 'Carta'}</small>
    </div>
  )
}

export default function ShopScreen({ onBalance }) {
  const { token, user } = useAuth()
  const [packs, setPacks] = useState([])
  const [owned, setOwned] = useState([])
  const [inventory, setInventory] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [view, setView] = useState('store')
  const [tradeTab, setTradeTab] = useState('announcements')
  const [tradeItems, setTradeItems] = useState([])
  const [tradeLoading, setTradeLoading] = useState(false)
  const [tradeError, setTradeError] = useState(null)
  const [selected, setSelected] = useState(null)
  const [quantity, setQuantity] = useState(1)
  const [busy, setBusy] = useState(false)
  const [opening, setOpening] = useState(null)
  const [shown, setShown] = useState([])

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const data = await getShopData(token)
      setPacks(data.packs)
      setOwned(data.owned)
      setInventory(data.inventory)
      onBalance?.(data.inventory.cobaltShards)
    } catch (cause) {
      setError(cause)
    } finally {
      setLoading(false)
    }
  }, [token, onBalance])

  useEffect(() => { load() }, [load])

  const loadTradeItems = useCallback(async () => {
    if (!token) return
    setTradeLoading(true)
    setTradeError(null)
    try {
      let result = []
      if (tradeTab === 'announcements') result = await getMarketplaceAnnouncements(token)
      if (tradeTab === 'mine') result = await getMyAnnouncements(token)
      if (tradeTab === 'requests') result = await getMyNegotiations(token)
      if (tradeTab === 'history') result = await getMyTrades(token)
      if (tradeTab === 'publish') result = await getTradableCards(user?.id, token)
      setTradeItems(result)
    } catch (cause) {
      setTradeError(cause)
    } finally {
      setTradeLoading(false)
    }
  }, [token, tradeTab, user?.id])

  useEffect(() => {
    if (view === 'trades') loadTradeItems()
  }, [view, loadTradeItems])

  const reload = async () => {
    const data = await getShopData(token)
    setPacks(data.packs)
    setOwned(data.owned)
    setInventory(data.inventory)
    onBalance?.(data.inventory.cobaltShards)
  }

  const buy = async () => {
    if (!selected || busy) return
    setBusy(true)
    try {
      const result = await purchasePack(selected.id, quantity, token)
      setInventory((current) => ({
        ...current,
        cobaltShards: result.cobaltShards,
      }))
      onBalance?.(result.cobaltShards)
      await reload()
      setSelected(null)
      setQuantity(1)
    } catch (cause) {
      setError(cause)
    } finally {
      setBusy(false)
    }
  }

  const openOwned = async (item, amount = 1) => {
    if (busy) return
    setBusy(true)
    setShown([])
    try {
      const result = await openPacks(item.packId, amount, token)
      setOpening(result)
      await reload()
    } catch (cause) {
      setError(cause)
    } finally {
      setBusy(false)
    }
  }

  if (loading) return <main className="shop-loading panel"><RequestState status="loading" /></main>
  if (error && !inventory) return <main className="shop-loading panel"><RequestState status="error" error={error} retry={load} /></main>

  const previews = selected?.pack_description?.example_pull
    ? Object.values(selected.pack_description.example_pull).filter(Boolean)
    : []
  const ownedItem = (packId) => owned.find((item) => item.packId === packId)

  return (
    <main className="shop">
      <aside className="panel shop-side" aria-label="Sezioni del negozio">
        <nav>
          <button className={view === 'store' ? 'active' : ''} onClick={() => setView('store')}><ShoppingBag size={20} /> NEGOZIO</button>
          <button className={view === 'packs' ? 'active' : ''} onClick={() => setView('packs')}><Package size={20} /> I MIEI PACCHETTI {owned.length > 0 && <em>{owned.reduce((sum, item) => sum + item.quantity, 0)}</em>}</button>
          <button className={view === 'trades' ? 'active' : ''} onClick={() => setView('trades')}><Repeat2 size={20} /> SCAMBI</button>
        </nav>
        <div className="shop-balances">
          <span><Coins size={18} /> SCAGLIE</span><b>{inventory?.cobaltShards?.toLocaleString('it-IT') ?? 0}</b>
          <span>NUCLEI RIFT</span><b>{inventory?.riftCores?.toLocaleString('it-IT') ?? 0}</b>
          <span>ROTAMI</span><b>{inventory?.scraps?.toLocaleString('it-IT') ?? 0}</b>
        </div>
      </aside>

      <section className="shop-main">
        {error && <div className="shop-inline-error">{error.message}</div>}
        {view === 'store' ? (
          <>
            <header className="shop-head"><h1>NEGOZIO</h1><p>Pacchetti ufficiali collegati al catalogo e all’inventario di Cinder-Rift.</p></header>
            {packs.length === 0
              ? <div className="shop-empty"><Package size={44} /><p>Al momento non ci sono offerte acquistabili.</p></div>
              : <ul className="pack-grid">{packs.filter((pack) => pack.is_acquirable).map((pack) => (
                <li className="pack-card" key={pack.id}>
                  <button className="pack-open-area" onClick={() => { setSelected(pack); setQuantity(1) }} aria-label={`Dettagli ${pack.pack_name}`}><PackArt pack={pack} /></button>
                  <h3>{pack.pack_name}</h3>
                  <p className="pack-tag">{pack.pack_description?.pack_description || 'Pacchetto di carte'}</p>
                  <div className="pack-price"><Coins size={20} /><b>{pack.pack_price?.toLocaleString('it-IT')}</b></div>
                  <button className="pack-btn" onClick={() => { setSelected(pack); setQuantity(1) }}>VEDI DETTAGLI <ArrowRight size={16} /></button>
                </li>
              ))}</ul>}
          </>
        ) : view === 'packs' ? (
          <>
            <header className="shop-head"><h1>I MIEI PACCHETTI</h1><p>Pacchetti chiusi presenti nel tuo inventario.</p></header>
            {owned.length === 0
              ? <div className="shop-empty"><Package size={44} /><p>Non hai pacchetti da aprire.</p><button className="btn-outline" onClick={() => setView('store')}>VAI AL NEGOZIO</button></div>
              : <ul className="mypacks">{owned.map((item) => (
                <li className="mypack" key={item.packId}>
                  <PackArt pack={item.pack} size="sm" />
                  <div className="mypack-info"><h3>{item.pack.pack_name}</h3><p>{item.pack.pack_description?.pack_description}</p></div>
                  <span className="mypack-qty">× {item.quantity}</span>
                  <button className="btn-primary small" disabled={busy} onClick={() => openOwned(item, 1)}><PackageOpen size={18} /> APRI 1</button>
                </li>
              ))}</ul>}
          </>
        ) : (
          <section className="trades">
            <header className="shop-head">
              <h1>SCAMBI</h1>
              <p>Annunci, trattative e storico degli scambi F06.</p>
            </header>
            <nav className="trade-tabs" aria-label="Sezioni scambi">
              <button className={tradeTab === 'announcements' ? 'active' : ''} onClick={() => setTradeTab('announcements')}><Megaphone size={19} /> ANNUNCI</button>
              <button className={tradeTab === 'mine' ? 'active' : ''} onClick={() => setTradeTab('mine')}><Package size={19} /> I MIEI</button>
              <button className={tradeTab === 'requests' ? 'active' : ''} onClick={() => setTradeTab('requests')}><Clock3 size={19} /> RICHIESTE</button>
              <button className={tradeTab === 'history' ? 'active' : ''} onClick={() => setTradeTab('history')}><RefreshCw size={19} /> STORICO</button>
              <button className={tradeTab === 'publish' ? 'active' : ''} onClick={() => setTradeTab('publish')}><Send size={19} /> PUBBLICA</button>
            </nav>

            {tradeLoading && <RequestState status="loading" />}
            {tradeError && <div className="shop-inline-error">{tradeError.message}</div>}
            {!tradeLoading && !tradeError && tradeItems.length === 0 && (
              <div className="shop-empty">
                {tradeTab === 'publish' ? <Package size={36} /> : tradeTab === 'requests' ? <Clock3 size={36} /> : tradeTab === 'history' ? <RefreshCw size={36} /> : <Megaphone size={36} />}
                <p>{tradeTab === 'announcements'
                  ? 'Nessun annuncio disponibile nel marketplace.'
                  : tradeTab === 'mine'
                    ? 'Non hai annunci pubblicati.'
                    : tradeTab === 'requests'
                      ? 'Nessuna trattativa attiva.'
                      : tradeTab === 'history'
                        ? 'Nessuno scambio completato.'
                        : 'Non hai varianti scambiabili disponibili.'}</p>
              </div>
            )}
            {!tradeLoading && !tradeError && tradeItems.length > 0 && (
              <ul className={tradeTab === 'publish' ? 'trade-card-grid' : 'trade-data-list'}>
                {tradeItems.map((item, index) => (
                  <li key={item.id ?? item.announceId ?? item.negotiationId ?? item.tradeId ?? item.cardId ?? index}>
                    {tradeTab === 'publish' ? (
                      <button className="trade-card-option" type="button">
                        <strong>{item.name || item.cardName || `Carta ${item.cardId ?? index + 1}`}</strong>
                        <small>{item.availableQuantity != null ? `${item.availableQuantity} disponibili` : 'Variante scambiabile'}</small>
                      </button>
                    ) : (
                      <div>
                        <strong>{item.title || item.name || `Scambio ${item.id ?? item.tradeId ?? item.announceId ?? item.negotiationId ?? index + 1}`}</strong>
                        {item.status && <small>Stato: {item.status}</small>}
                        {item.expiresAt && <small>Scadenza: {new Date(item.expiresAt).toLocaleString('it-IT')}</small>}
                      </div>
                    )}
                  </li>
                ))}
              </ul>
            )}
            {tradeTab === 'publish' && (
              <aside className="trade-publish-note panel">
                <Send size={18} />
                <span>La pubblicazione richiede un payload F06 non ancora definito. Nessun annuncio viene creato da questa vista.</span>
              </aside>
            )}
          </section>
        )}
      </section>

      {selected && (
        <div className="shop-overlay" onMouseDown={(event) => event.target === event.currentTarget && setSelected(null)}>
          <div className="shop-modal" role="dialog" aria-modal="true" aria-label={selected.pack_name}>
            <button className="shop-close" onClick={() => setSelected(null)}><X size={22} /></button>
            <section className="modal-left">
              <PackArt pack={selected} size="lg" />
              <h2>{selected.pack_name}</h2>
              <p className="modal-desc">{selected.pack_description?.pack_description}</p>
              <label className="shop-quantity">Quantità
                <input type="number" min="1" max="2147483647" value={quantity} onChange={(event) => setQuantity(Number(event.target.value))} />
              </label>
              <button className="btn-primary buy-btn" disabled={busy || quantity < 1} onClick={buy}>
                <Coins size={20} /><b>{(selected.pack_price * (Number.isFinite(quantity) ? quantity : 0)).toLocaleString('it-IT')}</b><span className="grow">ACQUISTA</span><ArrowRight size={20} />
              </button>
            </section>
            <section className="modal-mid">
              <h3><Eye size={18} /> COSA PUOI TROVARE</h3>
              <p>Anteprima del contenuto configurato dal backoffice.</p>
              <div className="preview-grid">{previews.map((card, index) => <PreviewCard key={`${card.id || card.cardId}-${index}`} card={card} />)}</div>
            </section>
            <aside className="modal-right">
              <div className="shop-box"><h4>DETTAGLI</h4><ul className="detail-rows">
                <li><span>Carte per pacchetto</span><b>{selected.pack_description?.card_number ?? '—'}</b></li>
                <li><span>Prezzo unitario</span><b><Coins size={16} /> {selected.pack_price?.toLocaleString('it-IT')}</b></li>
                <li><span>Posseduti</span><b>{ownedItem(selected.id)?.quantity ?? 0}</b></li>
              </ul></div>
            </aside>
          </div>
        </div>
      )}

      {opening && (
        <div className="shop-overlay" onMouseDown={(event) => event.target === event.currentTarget && setOpening(null)}>
          <div className="opening-box" role="dialog" aria-modal="true" aria-label="Carte ottenute">
            <button className="shop-close" onClick={() => setOpening(null)}><X size={22} /></button>
            <h2>CARTE OTTENUTE</h2>
            <p>Risultato diretto dell’apertura appena completata.</p>
            <div className="reveal-row">{opening.packs.flatMap((pack) => pack.cards).map((card, index) => (
              <button key={`${card.cardId}-${card.cardArtId}-${index}`} className={`reveal-card ${shown.includes(index) ? 'shown' : ''}`} onClick={() => setShown((items) => items.includes(index) ? items : [...items, index])}>
                {shown.includes(index)
                  ? <div style={{ '--rarity': rarityColor(card.rarity) }}><strong>{card.name}</strong><small>{card.rarity?.name || card.rarity?.code}</small></div>
                  : <PackageOpen size={34} />}
              </button>
            ))}</div>
            <div className="opening-actions">
              <button className="btn-primary small" onClick={() => setShown(opening.packs.flatMap((pack) => pack.cards).map((_, index) => index))}><Eye size={18} /> RIVELA TUTTE</button>
              <button className="btn-outline" onClick={() => setOpening(null)}>CHIUDI</button>
            </div>
            {opening.mercy && <p className="mercy-state">Mercy: {opening.mercy.counter}/{opening.mercy.threshold} — prossima {opening.mercy.rarity?.name}</p>}
          </div>
        </div>
      )}
    </main>
  )
}
