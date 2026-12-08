import { useCallback, useEffect, useState } from 'react'
import { ShoppingBag, Package, Coins, ArrowRight, X, PackageOpen, Eye, RefreshCw, Repeat2 } from 'lucide-react'
import { useAuth } from '../context/AuthContext.jsx'
import { getShopData, purchasePack, openPacks } from '../services/shopService.js'
import RequestState from '../components/ui/RequestState.jsx'
import TradeMarket from '../components/shop/TradeMarket.jsx'

const rarityColor = (rarity) => ({
  COMMON: '#b6c2d0',
  RARE: '#3d9bff',
  EPIC: '#b34dff',
  LEGENDARY: '#ffb629',
}[rarity?.code] || '#44C3F4')

const packDescription = (pack) => {
  const description = pack?.pack_description?.pack_description
  return typeof description === 'string'
    ? description.replace(/\s*Disponibile solo con un pool completo\.$/i, '').trim()
    : ''
}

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
          <button className={`shop-trades-link ${view === 'trades' ? 'active' : ''}`} onClick={() => setView('trades')}><Repeat2 size={20} /> SCAMBI</button>
        </nav>
        <div className="shop-balances">
          <span><Coins size={18} /> SCAGLIE</span><b>{inventory?.cobaltShards?.toLocaleString('it-IT') ?? 0}</b>
          <span>NUCLEI RIFT</span><b>{inventory?.riftCores?.toLocaleString('it-IT') ?? 0}</b>
        </div>
      </aside>

      <section className="shop-main">
        {error && <div className="shop-inline-error">{error.message}</div>}
        {view === 'trades' ? <TradeMarket token={token} user={user} /> : view === 'store' ? (
          <>
            <header className="shop-head"><h1>NEGOZIO</h1><p>Pacchetti ufficiali collegati al catalogo e all’inventario di Cinder-Rift.</p></header>
            {packs.length === 0
              ? <div className="shop-empty"><Package size={44} /><p>Al momento non ci sono offerte acquistabili.</p></div>
              : <ul className="pack-grid">{packs.filter((pack) => pack.is_acquirable).map((pack) => (
                <li className="pack-card" key={pack.id}>
                  <button className="pack-open-area" onClick={() => { setSelected(pack); setQuantity(1) }} aria-label={`Dettagli ${pack.pack_name}`}><PackArt pack={pack} /></button>
                  <h3>{pack.pack_name}</h3>
                  <p className="pack-tag">{packDescription(pack) || 'Pacchetto di carte'}</p>
                  <div className="pack-price"><Coins size={20} /><b>{pack.pack_price?.toLocaleString('it-IT')}</b></div>
                  <button className="pack-btn" onClick={() => { setSelected(pack); setQuantity(1) }}>VEDI DETTAGLI <ArrowRight size={16} /></button>
                </li>
              ))}</ul>}
          </>
        ) : (
          <>
            <header className="shop-head"><h1>I MIEI PACCHETTI</h1><p>Pacchetti chiusi presenti nel tuo inventario.</p></header>
            {owned.length === 0
              ? <div className="shop-empty"><Package size={44} /><p>Non hai pacchetti da aprire.</p><button className="btn-outline" onClick={() => setView('store')}>VAI AL NEGOZIO</button></div>
              : <ul className="mypacks">{owned.map((item) => (
                <li className="mypack" key={item.packId}>
                  <PackArt pack={item.pack} size="sm" />
                  <div className="mypack-info"><h3>{item.pack.pack_name}</h3><p>{packDescription(item.pack)}</p></div>
                  <span className="mypack-qty">× {item.quantity}</span>
                  <button className="btn-primary small" disabled={busy} onClick={() => openOwned(item, 1)}><PackageOpen size={18} /> APRI 1</button>
                </li>
              ))}</ul>}
          </>
        )}
      </section>

      {selected && (
        <div className="shop-overlay" onMouseDown={(event) => event.target === event.currentTarget && setSelected(null)}>
          <div className="shop-modal" role="dialog" aria-modal="true" aria-label={selected.pack_name}>
            <button className="shop-close" onClick={() => setSelected(null)}><X size={22} /></button>
            <section className="modal-left">
              <PackArt pack={selected} size="lg" />
              <h2>{selected.pack_name}</h2>
              <p className="modal-desc">{packDescription(selected)}</p>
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
              <button
                key={`${card.cardId}-${card.cardArtId}-${index}`}
                className={`reveal-card ${shown.includes(index) ? 'shown' : ''}`}
                aria-label={shown.includes(index)
                  ? `${card.name}, ${card.rarity?.name || card.rarity?.code || 'Rarità non indicata'}`
                  : 'Scopri carta'}
                aria-pressed={shown.includes(index)}
                onClick={() => setShown((items) => items.includes(index) ? items : [...items, index])}
              >
                {shown.includes(index)
                  ? (
                    <div className="reveal-card-face" style={{ '--rarity': rarityColor(card.rarity) }}>
                      {card.imageUrl
                        ? <img className="reveal-card-image" src={card.imageUrl} alt={card.name} onError={(event) => { event.currentTarget.hidden = true }} />
                        : <span className="reveal-card-image-fallback">{card.name}</span>}
                      <span className="reveal-card-details">
                        <strong>{card.name}</strong>
                        <small>{card.rarity?.name || card.rarity?.code || 'Rarità non indicata'}</small>
                      </span>
                    </div>
                  )
                  : <img className="reveal-card-back" src="/img/cinder-rift-symbol.png" alt="Simbolo Cinder-Rift" />}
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
