import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  ArrowLeft, ArrowRight, Bell, Check, ChevronLeft, ChevronRight,
  Clock3, FileText, Megaphone, RefreshCw, Search, Trash2, UserRound, Users, X,
} from 'lucide-react'
import { getPublicProfile } from '../../services/authService.js'
import { ApiError } from '../../services/api.js'
import {
  acceptNegotiation, cancelAnnouncement, getFullCardCatalog, getMarketplaceAnnouncements, getMyAnnouncements,
  getMyNegotiations, getNegotiation, getOwnTradableCards,
  publishPublicAnnouncement, rejectNegotiation, replaceNegotiationOffer,
  startPublicNegotiation,
} from '../../services/tradeService.js'
import RequestState from '../ui/RequestState.jsx'

const rarityColor = (rarity) => ({
  COMMON: '#b6c2d0',
  RARE: '#3d9bff',
  EPIC: '#b34dff',
  LEGENDARY: '#ffb629',
}[rarity?.code] || '#44C3F4')

const cardKey = (cardId, cardArtId) => `${cardId}:${cardArtId}`

async function getProfiles(ids, token, signal) {
  const profiles = await Promise.all([...new Set(ids)].map(async (id) => {
    const profile = await getPublicProfile(id, token, signal)
    if (profile?.id !== id || typeof profile.nickname !== 'string' ||
      !Number.isInteger(profile.rankingPoints) ||
      !(profile.iconUrl === null || typeof profile.iconUrl === 'string')) {
      throw new ApiError('Profilo pubblico del server non valido.', 502)
    }
    return [id, profile]
  }))
  return Object.fromEntries(profiles)
}

function UserIdentity({ profile }) {
  return (
    <div className="trade-user">
      {profile?.iconUrl
        ? <img src={profile.iconUrl} alt="" onError={(event) => { event.currentTarget.hidden = true }} />
        : <span className="trade-user-fallback"><UserRound size={23} /></span>}
      <strong>{profile?.nickname || 'Controparte'}</strong>
    </div>
  )
}

function CardBadge({ card }) {
  return (
    <span className="trade-card-badge" style={{ '--rarity': rarityColor(card.rarity) }}>
      {card.imageUrl
        ? <img src={card.imageUrl} alt="" onError={(event) => { event.currentTarget.hidden = true }} />
        : <span className="trade-card-fallback"><Megaphone size={18} /></span>}
      <span className="trade-card-badge__text">
        <strong>{card.name}</strong>
        <small>{card.rarity?.name || card.rarity?.code || 'Rarità non indicata'}</small>
      </span>
    </span>
  )
}

function TradeOfferSummary({ title, offer, cardsByArt }) {
  return (
    <section className="trade-offer-summary">
      <h3>{title}</h3>
      {offer.cards.length > 0
        ? <div className="trade-offer-summary__cards">{offer.cards.map((entry) => {
          const card = cardsByArt.get(cardKey(entry.cardId, entry.cardArtId))
          return (
            <div className="trade-offer-summary__card" key={cardKey(entry.cardId, entry.cardArtId)}>
              {card
                ? <CardBadge card={card} />
                : <span className="trade-card-missing">Carta #{entry.cardId} · variante #{entry.cardArtId}</span>}
              <strong>× {entry.quantity}</strong>
            </div>
          )
        })}</div>
        : <p className="trade-offer-summary__empty">Nessuna carta</p>}
      <p className="trade-offer-summary__currency">Scaglie: <strong>{Number(offer.scaglie).toLocaleString('it-IT')}</strong></p>
    </section>
  )
}

function offerSelection(offer) {
  return Object.fromEntries(offer.cards.map((card) => [
    cardKey(card.cardId, card.cardArtId),
    { ...card, maximum: card.quantity },
  ]))
}

function offerPayload(selection, scaglie) {
  return {
    cards: Object.values(selection).map(({ cardId, cardArtId, quantity }) => ({ cardId, cardArtId, quantity })),
    scaglie,
  }
}

function PageControls({ data, onPageChange, pageSize = 20 }) {
  if (!data || data.totalPages <= 1) return null
  return (
    <nav className="trade-pages" aria-label="Paginazione scambi">
      <button className="btn-outline" disabled={data.page <= 0} onClick={() => onPageChange(data.page - 1)}>
        <ChevronLeft size={17} /> Precedente
      </button>
      <span>Pagina {data.page + 1} di {data.totalPages}</span>
      <button className="btn-outline" disabled={data.page + 1 >= data.totalPages} onClick={() => onPageChange(data.page + 1)}>
        Successiva <ChevronRight size={17} />
      </button>
      <small>{data.totalElements.toLocaleString('it-IT')} risultati · {pageSize} per pagina</small>
    </nav>
  )
}

function TradeCardOption({ card, selected, maximum, onToggle, onQuantityChange }) {
  const key = cardKey(card.cardId, card.cardArtId)
  return (
    <article className={`trade-card-option ${selected ? 'selected' : ''}`} style={{ '--rarity': rarityColor(card.rarity) }}>
      <button
        type="button"
        className="trade-card-option__select"
        aria-pressed={Boolean(selected)}
        disabled={!card.cardArtId}
        onClick={() => onToggle(card)}
      >
        {card.imageUrl
          ? <img src={card.imageUrl} alt="" onError={(event) => { event.currentTarget.hidden = true }} />
          : <span className="trade-card-option__fallback"><Megaphone size={25} /></span>}
        <strong>{card.name}</strong>
        <small>{card.rarity?.name || card.rarity?.code || 'Rarità non indicata'}</small>
        <small>{card.artCode || 'Variante non disponibile'}</small>
      </button>
      {selected && (
        <label className="trade-card-quantity">
          Copie
          <input
            type="number"
            min="1"
            max={maximum}
            value={selected.quantity}
            onChange={(event) => onQuantityChange(key, Number(event.target.value), maximum)}
          />
        </label>
      )}
    </article>
  )
}

function negotiationDirection(negotiation, userId) {
  const initiatorId = negotiation.isPrivate ? negotiation.publisherId : negotiation.responderId
  return initiatorId === userId ? 'Inviata da te' : 'Ricevuta'
}

function currentAcceptance(negotiation, userId) {
  return negotiation.publisherId === userId
    ? negotiation.publisherAccepted
    : negotiation.responderAccepted
}

function counterpartyId(negotiation, userId) {
  return negotiation.publisherId === userId ? negotiation.responderId : negotiation.publisherId
}

function requestStatus(negotiation, userId) {
  const mine = currentAcceptance(negotiation, userId)
  const theirs = negotiation.publisherId === userId
    ? negotiation.responderAccepted
    : negotiation.publisherAccepted
  if (!mine) return 'In attesa della tua risposta'
  if (!theirs) return 'In attesa dell’altro partecipante'
  return 'Consensi registrati'
}

function announcementStatusLabel(status) {
  return {
    PUBLISHED: 'Pubblicato',
    PENDING: 'In trattativa',
    EXPIRED: 'Scaduto',
    COMPLETED: 'Completato',
    CANCELLED: 'Annullato',
  }[status] || status
}

export default function TradeMarket({ token, user }) {
  const [section, setSection] = useState('announcements')
  const [marketPage, setMarketPage] = useState(0)
  const [myAnnouncementPage, setMyAnnouncementPage] = useState(0)
  const [requestPage, setRequestPage] = useState(0)
  const [requestFilter, setRequestFilter] = useState('all')
  const [marketReload, setMarketReload] = useState(0)
  const [myAnnouncementReload, setMyAnnouncementReload] = useState(0)
  const [requestReload, setRequestReload] = useState(0)
  const [resourceReload, setResourceReload] = useState(0)
  const [detailReload, setDetailReload] = useState(0)
  const [selectedNegotiationId, setSelectedNegotiationId] = useState(null)
  const [detailState, setDetailState] = useState({ status: 'idle', negotiation: null, trade: null, error: null })
  const [catalogState, setCatalogState] = useState({ status: 'loading', cards: [], error: null })
  const [tradableState, setTradableState] = useState({ status: 'loading', cards: [], error: null })
  const [marketState, setMarketState] = useState({ status: 'idle', data: null, profiles: {}, error: null })
  const [myAnnouncementState, setMyAnnouncementState] = useState({ status: 'idle', data: null, error: null })
  const [requestState, setRequestState] = useState({ status: 'idle', data: null, profiles: {}, error: null })
  const [offered, setOffered] = useState({})
  const [requested, setRequested] = useState({})
  const [counterOffer, setCounterOffer] = useState(null)
  const [counterSearch, setCounterSearch] = useState('')
  const [search, setSearch] = useState('')
  const [isNegotiable, setIsNegotiable] = useState(false)
  const [actionError, setActionError] = useState(null)
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(null)

  const loadResources = useCallback(() => setResourceReload((value) => value + 1), [])

  useEffect(() => {
    const controller = new AbortController()
    setCatalogState({ status: 'loading', cards: [], error: null })
    setTradableState({ status: 'loading', cards: [], error: null })
    getFullCardCatalog(token, controller.signal)
      .then((cards) => {
        if (!controller.signal.aborted) setCatalogState({ status: 'ready', cards, error: null })
      })
      .catch((error) => {
        if (!controller.signal.aborted) setCatalogState({ status: 'error', cards: [], error })
      })
    getOwnTradableCards(user.id, token, controller.signal)
      .then((cards) => {
        if (!controller.signal.aborted) setTradableState({ status: 'ready', cards, error: null })
      })
      .catch((error) => {
        if (!controller.signal.aborted) setTradableState({ status: 'error', cards: [], error })
      })
    return () => controller.abort()
  }, [token, user.id, resourceReload])

  useEffect(() => {
    if (section !== 'announcements') return undefined
    const controller = new AbortController()
    setMarketState((current) => ({ ...current, status: 'loading', error: null }))
    getMarketplaceAnnouncements(token, marketPage, controller.signal)
      .then(async (data) => {
        const profiles = await getProfiles(data.items.map((item) => item.publisherId), token, controller.signal)
        if (!controller.signal.aborted) setMarketState({ status: 'ready', data, profiles, error: null })
      })
      .catch((error) => {
        if (!controller.signal.aborted) setMarketState((current) => ({ ...current, status: 'error', error }))
      })
    return () => controller.abort()
  }, [section, token, marketPage, marketReload])

  useEffect(() => {
    if (section !== 'my-announcements') return undefined
    const controller = new AbortController()
    setMyAnnouncementState((current) => ({ ...current, status: 'loading', error: null }))
    getMyAnnouncements(token, myAnnouncementPage, controller.signal)
      .then((data) => {
        if (!controller.signal.aborted) setMyAnnouncementState({ status: 'ready', data, error: null })
      })
      .catch((error) => {
        if (!controller.signal.aborted) setMyAnnouncementState((current) => ({ ...current, status: 'error', error }))
      })
    return () => controller.abort()
  }, [section, token, myAnnouncementPage, myAnnouncementReload])

  useEffect(() => {
    if (section !== 'requests') return undefined
    const controller = new AbortController()
    setRequestState((current) => ({ ...current, status: 'loading', error: null }))
    const awaitingMyAcceptance = requestFilter === 'answer' ? true : requestFilter === 'waiting' ? false : undefined
    const role = requestFilter === 'sent' ? 'responder' : undefined
    const isPrivate = requestFilter === 'sent' ? false : undefined
    getMyNegotiations(token, { page: requestPage, role, isPrivate, awaitingMyAcceptance, signal: controller.signal })
      .then(async (data) => {
        const ids = data.items.map((item) => counterpartyId(item, user.id))
        const profiles = await getProfiles(ids, token, controller.signal)
        if (!controller.signal.aborted) setRequestState({ status: 'ready', data, profiles, error: null })
      })
      .catch((error) => {
        if (!controller.signal.aborted) setRequestState((current) => ({ ...current, status: 'error', error }))
      })
    return () => controller.abort()
  }, [section, token, user.id, requestPage, requestFilter, requestReload])

  useEffect(() => {
    if (section !== 'requests' || selectedNegotiationId === null) return undefined
    const controller = new AbortController()
    setDetailState({ status: 'loading', negotiation: null, trade: null, error: null })
    getNegotiation(selectedNegotiationId, token, controller.signal)
      .then((negotiation) => {
        if (!controller.signal.aborted) {
          setDetailState({ status: 'ready', negotiation, trade: null, error: null })
          setActionError(null)
        }
      })
      .catch((error) => {
        if (!controller.signal.aborted) setDetailState({ status: 'error', negotiation: null, trade: null, error })
      })
    return () => controller.abort()
  }, [section, selectedNegotiationId, token, detailReload])

  const cardsByArt = useMemo(() => {
    const cards = new Map()
    for (const card of catalogState.cards) {
      for (const artwork of card.artworks) {
        cards.set(cardKey(card.id, artwork.cardArtId), {
          cardId: card.id,
          cardArtId: artwork.cardArtId,
          artCode: artwork.artCode,
          imageUrl: artwork.imageUrl,
          name: card.name,
          rarity: card.rarity,
        })
      }
    }
    return cards
  }, [catalogState.cards])

  const catalogOptions = useMemo(() => catalogState.cards.flatMap((card) => {
    const variants = card.artworks.length > 0
      ? card.artworks.map((artwork) => ({
        cardId: card.id,
        cardArtId: artwork.cardArtId,
        artCode: artwork.artCode,
        imageUrl: artwork.imageUrl,
        name: card.name,
        rarity: card.rarity,
      }))
      : [{ cardId: card.id, cardArtId: null, artCode: '', imageUrl: null, name: card.name, rarity: card.rarity }]
    return variants.filter((variant) =>
      !search.trim() || variant.name.toLocaleLowerCase('it-IT').includes(search.trim().toLocaleLowerCase('it-IT'))
    )
  }), [catalogState.cards, search])

  const toggleSelection = (setter, selection, card, maximum = 99) => {
    if (!card.cardArtId) return
    const key = cardKey(card.cardId, card.cardArtId)
    if (selection[key]) {
      setter((current) => {
        const next = { ...current }
        delete next[key]
        return next
      })
      setNotice('')
      return
    }
    if (Object.keys(selection).length >= 30) {
      setActionError('Puoi selezionare al massimo 30 varianti per ogni lato dello scambio.')
      return
    }
    setActionError(null)
    setNotice('')
    setter((current) => ({ ...current, [key]: { cardId: card.cardId, cardArtId: card.cardArtId, quantity: 1, maximum } }))
  }

  const changeQuantity = (setter, key, quantity, maximum) => {
    const nextQuantity = Number.isFinite(quantity) && quantity > 0
      ? Math.min(Math.floor(quantity), maximum, 99)
      : 1
    setter((current) => ({ ...current, [key]: { ...current[key], quantity: nextQuantity } }))
  }

  const submitAnnouncement = async () => {
    if (busy) return
    if (Object.keys(requested).length === 0) {
      setActionError('Seleziona almeno una carta che vuoi ricevere.')
      return
    }
    setBusy('publish')
    setActionError(null)
    setNotice('')
    try {
      const result = await publishPublicAnnouncement({
        isNegotiable,
        publisherOffer: {
          cards: Object.values(offered).map(({ cardId, cardArtId, quantity }) => ({ cardId, cardArtId, quantity })),
          scaglie: '0',
        },
        responderOffer: {
          cards: Object.values(requested).map(({ cardId, cardArtId, quantity }) => ({ cardId, cardArtId, quantity })),
          scaglie: '0',
        },
      }, token)
      setOffered({})
      setRequested({})
      setNotice(`Annuncio #${result.announcement.id} pubblicato. Scade il ${new Date(result.announcement.expiresAt).toLocaleString('it-IT')}.`)
    } catch (error) {
      setActionError(error)
    } finally {
      setBusy(null)
    }
  }

  const beginNegotiation = async (announcement) => {
    if (busy) return
    setBusy(`announcement-${announcement.id}`)
    setActionError(null)
    setNotice('')
    try {
      const result = await startPublicNegotiation(announcement.id, token)
      setRequestFilter('sent')
      setRequestPage(0)
      setRequestReload((value) => value + 1)
      setSelectedNegotiationId(result.negotiation.id)
      setDetailState({ status: 'loading', negotiation: null, trade: null, error: null })
      setCounterOffer(null)
      setNotice('Richiesta inviata: la trattativa è visibile nella sezione Richieste.')
      setSection('requests')
    } catch (error) {
      setActionError(error)
    } finally {
      setBusy(null)
    }
  }

  const cancelOwnAnnouncement = async (announcement) => {
    if (busy || !['PUBLISHED', 'PENDING'].includes(announcement.status)) return
    if (!window.confirm(`Annullare l’annuncio #${announcement.id}? Non sarà più visibile nel marketplace.`)) return
    setBusy(`cancel-announcement-${announcement.id}`)
    setActionError(null)
    setNotice('')
    try {
      const result = await cancelAnnouncement(announcement.id, token)
      setMyAnnouncementReload((value) => value + 1)
      setMarketReload((value) => value + 1)
      setRequestReload((value) => value + 1)
      if (announcement.negotiationId === selectedNegotiationId ||
        detailState.negotiation?.announcementId === announcement.id) {
        setSelectedNegotiationId(null)
        setDetailState({ status: 'idle', negotiation: null, trade: null, error: null })
      }
      setNotice(result.announcement.status === 'CANCELLED'
        ? 'Annuncio annullato.'
        : 'L’annuncio era già scaduto; lo stato è stato aggiornato.')
    } catch (error) {
      setActionError(error)
    } finally {
      setBusy(null)
    }
  }

  const openNegotiation = (negotiationId) => {
    setSelectedNegotiationId(negotiationId)
    setDetailState({ status: 'loading', negotiation: null, trade: null, error: null })
    setCounterOffer(null)
    setCounterSearch('')
    setActionError(null)
  }

  const closeNegotiation = () => {
    setSelectedNegotiationId(null)
    setCounterOffer(null)
    setCounterSearch('')
    setActionError(null)
  }

  const acceptCurrentOffer = async () => {
    const negotiation = detailState.negotiation
    if (!negotiation || busy) return
    setBusy('accept')
    setActionError(null)
    setNotice('')
    try {
      const result = await acceptNegotiation(negotiation.id, negotiation.offerVersion, token)
      if (result.trade) {
        setDetailState({ status: 'completed', negotiation: null, trade: result.trade, error: null })
        setNotice('Scambio completato.')
      } else {
        setDetailState({ status: 'ready', negotiation: result.negotiation, trade: null, error: null })
        setNotice('Consenso registrato per la proposta corrente.')
      }
      setRequestReload((value) => value + 1)
      setMarketReload((value) => value + 1)
    } catch (error) {
      setActionError(error)
      if (error.status === 409) setDetailReload((value) => value + 1)
    } finally {
      setBusy(null)
    }
  }

  const rejectCurrentOffer = async () => {
    const negotiation = detailState.negotiation
    if (!negotiation || busy) return
    setBusy('reject')
    setActionError(null)
    setNotice('')
    try {
      const result = await rejectNegotiation(negotiation.id, negotiation.offerVersion, token)
      setDetailState({
        status: 'rejected',
        negotiation: null,
        trade: null,
        error: null,
        announcement: result.announcement,
      })
      setCounterOffer(null)
      setNotice(result.announcement.status === 'PUBLISHED'
        ? 'Trattativa rifiutata. L’annuncio pubblico è stato ripubblicato.'
        : `Trattativa chiusa. Stato annuncio: ${result.announcement.status}.`)
      setRequestReload((value) => value + 1)
      setMarketReload((value) => value + 1)
    } catch (error) {
      setActionError(error)
      if (error.status === 409) setDetailReload((value) => value + 1)
    } finally {
      setBusy(null)
    }
  }

  const beginCounterOffer = () => {
    const negotiation = detailState.negotiation
    if (!negotiation || !negotiation.isNegotiable) return
    setCounterOffer({
      publisher: offerSelection(negotiation.publisherOffer),
      responder: offerSelection(negotiation.responderOffer),
      publisherScaglie: negotiation.publisherOffer.scaglie,
      responderScaglie: negotiation.responderOffer.scaglie,
    })
    setCounterSearch('')
    setActionError(null)
    setNotice('')
  }

  const toggleCounterCard = (side, card, maximum) => {
    if (!counterOffer || !card.cardArtId) return
    const key = cardKey(card.cardId, card.cardArtId)
    const selection = counterOffer[side]
    if (!selection[key] && Object.keys(selection).length >= 30) {
      setActionError('Puoi selezionare al massimo 30 varianti per ogni lato dello scambio.')
      return
    }
    setCounterOffer((current) => {
      const next = { ...current[side] }
      if (next[key]) delete next[key]
      else next[key] = { cardId: card.cardId, cardArtId: card.cardArtId, quantity: 1, maximum }
      return { ...current, [side]: next }
    })
    setActionError(null)
  }

  const changeCounterQuantity = (side, key, quantity, maximum) => {
    const nextQuantity = Number.isFinite(quantity) && quantity > 0
      ? Math.min(Math.floor(quantity), maximum, 99)
      : 1
    setCounterOffer((current) => ({
      ...current,
      [side]: { ...current[side], [key]: { ...current[side][key], quantity: nextQuantity } },
    }))
  }

  const submitCounterOffer = async () => {
    const negotiation = detailState.negotiation
    if (!negotiation || !counterOffer || busy) return
    const validScaglie = (value) => /^(0|[1-9]\d*)$/.test(value) && Number(value) <= 2147483647
    if (!validScaglie(counterOffer.publisherScaglie) || !validScaglie(counterOffer.responderScaglie)) {
      setActionError('Inserisci Scaglie valide: un intero da 0 a 2147483647 per ogni lato.')
      return
    }
    setBusy('counter')
    setActionError(null)
    setNotice('')
    try {
      const result = await replaceNegotiationOffer(negotiation.id, {
        expectedOfferVersion: negotiation.offerVersion,
        publisherOffer: offerPayload(counterOffer.publisher, counterOffer.publisherScaglie),
        responderOffer: offerPayload(counterOffer.responder, counterOffer.responderScaglie),
      }, token)
      setDetailState({ status: 'ready', negotiation: result.negotiation, trade: null, error: null })
      setCounterOffer(null)
      setNotice(`Controproposta inviata. Versione proposta ${result.negotiation.offerVersion}; i consensi devono essere rinnovati.`)
      setRequestReload((value) => value + 1)
      setMarketReload((value) => value + 1)
    } catch (error) {
      setActionError(error)
      if (error.status === 409) setDetailReload((value) => value + 1)
    } finally {
      setBusy(null)
    }
  }

  const setRequestView = (filter) => {
    closeNegotiation()
    setRequestFilter(filter)
    setRequestPage(0)
  }

  const visibleRequests = requestState.data?.items ?? []
  const currentNegotiation = detailState.negotiation
  const proposalCards = (side) => {
    if (!counterOffer || !currentNegotiation) return []
    const isOwnSide = side === 'publisher'
      ? currentNegotiation.publisherId === user.id
      : currentNegotiation.responderId === user.id
    const available = isOwnSide
      ? tradableState.cards.map((item) => cardsByArt.get(cardKey(item.cardId, item.cardArtId)) || item)
      : [...cardsByArt.values()]
    const selected = counterOffer[side]
    const options = new Map(available.map((card) => [cardKey(card.cardId, card.cardArtId), card]))
    for (const [key] of Object.entries(selected)) {
      if (!options.has(key)) {
        options.set(key, cardsByArt.get(key) || {
          cardId: Number(key.split(':')[0]),
          cardArtId: Number(key.split(':')[1]),
          name: `Carta #${key.split(':')[0]}`,
          rarity: null,
          imageUrl: null,
        })
      }
    }
    return [...options.values()]
      .filter((card) => !counterSearch.trim() ||
        card.name.toLocaleLowerCase('it-IT').includes(counterSearch.trim().toLocaleLowerCase('it-IT')))
      .map((card) => {
        const key = cardKey(card.cardId, card.cardArtId)
        const selectedCard = selected[key]
        const owned = isOwnSide
          ? tradableState.cards.find((item) => cardKey(item.cardId, item.cardArtId) === key)
          : null
        const maximum = isOwnSide
          ? Math.max(owned?.availableQuantity || 0, selectedCard?.quantity || 0)
          : 99
        return { ...card, maximum, selectedCard }
      })
      .filter((card) => card.maximum > 0)
  }

  return (
    <section className="shop-trades">
      <header className="shop-head trade-head">
        <div>
          <h1>SCAMBI</h1>
          <p>Scambia carte con altri giocatori o pubblica un annuncio.</p>
        </div>
        <button className="btn-outline trade-refresh" onClick={() => {
          if (section === 'announcements') setMarketReload((value) => value + 1)
          if (section === 'my-announcements') setMyAnnouncementReload((value) => value + 1)
          if (section === 'requests') {
            setRequestReload((value) => value + 1)
            if (selectedNegotiationId !== null) setDetailReload((value) => value + 1)
          }
          if (section === 'publish') loadResources()
        }}>
          <RefreshCw size={17} /> Aggiorna
        </button>
      </header>

      <nav className="trade-tabs" aria-label="Sezioni scambi">
        <button className={section === 'announcements' ? 'active' : ''} aria-pressed={section === 'announcements'} onClick={() => setSection('announcements')}>
          <Users size={20} /> Annunci
        </button>
        <button className={section === 'my-announcements' ? 'active' : ''} aria-pressed={section === 'my-announcements'} onClick={() => setSection('my-announcements')}>
          <FileText size={20} /> I miei annunci
        </button>
        <button className={section === 'publish' ? 'active' : ''} aria-pressed={section === 'publish'} onClick={() => setSection('publish')}>
          <Megaphone size={20} /> Pubblica
        </button>
        <button className={section === 'requests' ? 'active' : ''} aria-pressed={section === 'requests'} onClick={() => setSection('requests')}>
          <Bell size={20} /> Richieste
        </button>
      </nav>

      {actionError && <div className="shop-inline-error" role="alert">{actionError.message || actionError}</div>}
      {notice && <p className="trade-notice" role="status">{notice}</p>}

      {section === 'announcements' && (
        <section className="trade-panel" aria-label="Annunci disponibili">
          <div className="trade-panel__heading"><h2>ANNUNCI DISPONIBILI</h2></div>
          {marketState.status !== 'ready'
            ? <RequestState status={marketState.status === 'idle' ? 'loading' : marketState.status} error={marketState.error} retry={() => setMarketReload((value) => value + 1)} />
            : catalogState.status !== 'ready'
              ? <RequestState status={catalogState.status} error={catalogState.error} retry={loadResources} />
              : (
                <>
                  {marketState.data.items.filter((item) => item.publisherId !== user.id).length === 0
                    ? <RequestState empty emptyMessage="Nessun annuncio di altri giocatori in questa pagina." />
                    : <ul className="trade-announcement-list">
                      {marketState.data.items.filter((item) => item.publisherId !== user.id).map((announcement) => {
                        const profile = marketState.profiles[announcement.publisherId]
                        const cards = announcement.originalResponderOffer.cards.slice(0, 5)
                        return (
                          <li className="trade-announcement" key={announcement.id}>
                            <UserIdentity profile={profile} />
                            <div className="trade-requested-cards">
                              <strong>Carte richieste</strong>
                              {cards.length > 0
                                ? <div className="trade-card-badges">{cards.map((entry) => {
                                  const card = cardsByArt.get(cardKey(entry.cardId, entry.cardArtId))
                                  return card
                                    ? <CardBadge key={cardKey(entry.cardId, entry.cardArtId)} card={card} />
                                    : <span className="trade-card-missing" key={cardKey(entry.cardId, entry.cardArtId)}>Carta non presente nel catalogo</span>
                                })}</div>
                                : <small>Nessuna carta richiesta</small>}
                              {announcement.originalResponderOffer.cards.length > 5 &&
                                <small>+{announcement.originalResponderOffer.cards.length - 5} altre carte richieste</small>}
                            </div>
                            <div className="trade-announcement-meta">
                              <span><Clock3 size={16} /> Scade {new Date(announcement.expiresAt).toLocaleDateString('it-IT')}</span>
                              {announcement.isNegotiable && <small>Controproposte accettate</small>}
                            </div>
                            <button
                              className="btn-primary small trade-start"
                              disabled={busy !== null}
                              onClick={() => beginNegotiation(announcement)}
                            >
                              SCAMBIA <ArrowRight size={17} />
                            </button>
                          </li>
                        )
                      })}
                    </ul>}
                  <PageControls data={marketState.data} onPageChange={setMarketPage} />
                </>
              )}
        </section>
      )}

      {section === 'my-announcements' && (
        <section className="trade-panel" aria-label="I miei annunci">
          <div className="trade-panel__heading">
            <h2>I MIEI ANNUNCI</h2>
            <p>Le tue pubblicazioni e il loro stato aggiornato dal server.</p>
          </div>
          {myAnnouncementState.status !== 'ready'
            ? <RequestState
              status={myAnnouncementState.status === 'idle' ? 'loading' : myAnnouncementState.status}
              error={myAnnouncementState.error}
              retry={() => setMyAnnouncementReload((value) => value + 1)}
            />
            : catalogState.status !== 'ready'
              ? <RequestState status={catalogState.status} error={catalogState.error} retry={loadResources} />
              : myAnnouncementState.data.items.length === 0
                ? <RequestState empty emptyMessage="Non hai ancora pubblicato annunci." />
                : <>
                  <ul className="trade-own-announcement-list">
                    {myAnnouncementState.data.items.map((announcement) => {
                      const canCancel = ['PUBLISHED', 'PENDING'].includes(announcement.status)
                      const cancelBusy = busy === `cancel-announcement-${announcement.id}`
                      return (
                        <li className="trade-own-announcement" key={announcement.id}>
                          <header className="trade-own-announcement__header">
                            <div>
                              <strong>Annuncio #{announcement.id}</strong>
                              <span className={`trade-own-announcement__status status-${announcement.status.toLowerCase()}`}>
                                {announcementStatusLabel(announcement.status)}
                              </span>
                            </div>
                            <div className="trade-own-announcement__facts">
                              <span>{announcement.isPrivate ? 'Privato' : 'Pubblico'}</span>
                              <span><Clock3 size={15} /> Scade {new Date(announcement.expiresAt).toLocaleString('it-IT')}</span>
                            </div>
                          </header>
                          <div className="trade-own-announcement__offers">
                            <TradeOfferSummary title="La tua offerta" offer={announcement.originalPublisherOffer} cardsByArt={cardsByArt} />
                            <TradeOfferSummary title="Carte richieste" offer={announcement.originalResponderOffer} cardsByArt={cardsByArt} />
                          </div>
                          <footer className="trade-own-announcement__footer">
                            <small>
                              Pubblicato il {new Date(announcement.createdAt).toLocaleString('it-IT')}
                              {announcement.isNegotiable ? ' · Controproposte accettate' : ''}
                            </small>
                            {canCancel && (
                              <button
                                type="button"
                                className="btn-outline trade-announcement-cancel"
                                disabled={busy !== null}
                                onClick={() => cancelOwnAnnouncement(announcement)}
                              >
                                {cancelBusy ? 'ANNULLAMENTO…' : <><Trash2 size={16} /> ANNULLA ANNUNCIO</>}
                              </button>
                            )}
                          </footer>
                        </li>
                      )
                    })}
                  </ul>
                  <PageControls data={myAnnouncementState.data} onPageChange={setMyAnnouncementPage} />
                </>}
        </section>
      )}

      {section === 'publish' && (
        <section className="trade-panel trade-publish" aria-label="Pubblica un annuncio">
          {catalogState.status !== 'ready' || tradableState.status !== 'ready'
            ? <RequestState
              status={catalogState.status === 'error' || tradableState.status === 'error' ? 'error' : 'loading'}
              error={catalogState.error || tradableState.error}
              retry={loadResources}
            />
            : <>
              <div className="trade-panel__heading"><h2>PUBBLICA UN ANNUNCIO</h2><p>Le offerte sono validate dal servizio scambi; la disponibilità può cambiare prima della risposta.</p></div>
              <section className="trade-selection-group">
                <div className="trade-selection-heading">
                  <h3>Carte che offri</h3>
                  <small>{Object.keys(offered).length}/30 varianti selezionate · puoi lasciare vuota l’offerta</small>
                </div>
                {tradableState.cards.length === 0
                  ? <RequestState empty emptyMessage="Non hai carte scambiabili disponibili." />
                  : <div className="trade-catalog-grid">
                    {tradableState.cards.map((item) => {
                      const card = cardsByArt.get(cardKey(item.cardId, item.cardArtId)) || item
                      const key = cardKey(item.cardId, item.cardArtId)
                      const maxQuantity = Math.min(99, item.availableQuantity)
                      return <TradeCardOption
                        key={key}
                        card={card}
                        selected={offered[key]}
                        maximum={maxQuantity}
                        onToggle={(value) => toggleSelection(setOffered, offered, value, maxQuantity)}
                        onQuantityChange={(selectionKey, quantity) => changeQuantity(setOffered, selectionKey, quantity, maxQuantity)}
                      />
                    })}
                  </div>}
              </section>

              <section className="trade-selection-group">
                <div className="trade-selection-heading">
                  <h3>Carte che richiedi</h3>
                  <small>{Object.keys(requested).length}/30 varianti selezionate · catalogo completo</small>
                </div>
                <label className="trade-search"><Search size={18} /><input type="search" value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Cerca nel catalogo" /></label>
                {catalogOptions.length === 0
                  ? <RequestState empty emptyMessage="Nessuna carta corrisponde alla ricerca." />
                  : <div className="trade-catalog-grid">
                    {catalogOptions.map((card) => {
                      const key = cardKey(card.cardId, card.cardArtId)
                      return <TradeCardOption
                        key={key}
                        card={card}
                        selected={requested[key]}
                        maximum={99}
                        onToggle={(value) => toggleSelection(setRequested, requested, value)}
                        onQuantityChange={(selectionKey, quantity, maximum) => changeQuantity(setRequested, selectionKey, quantity, maximum)}
                      />
                    })}
                  </div>}
              </section>

              <label className="trade-negotiable">
                <input type="checkbox" checked={isNegotiable} onChange={(event) => setIsNegotiable(event.target.checked)} />
                Accetta controproposte
              </label>
              <button className="btn-primary trade-publish-button" disabled={busy !== null || Object.keys(requested).length === 0} onClick={submitAnnouncement}>
                {busy === 'publish' ? 'PUBBLICAZIONE…' : 'ANNUNCIA SCAMBIO'} <ArrowRight size={18} />
              </button>
            </>}
        </section>
      )}

      {section === 'requests' && (
        <section className="trade-panel" aria-label="Richieste di scambio">
          <div className="trade-panel__heading">
            <h2>{selectedNegotiationId === null ? 'LE TUE RICHIESTE' : 'DETTAGLIO TRATTATIVA'}</h2>
            <p>{selectedNegotiationId === null
              ? 'Le richieste mostrate sono le trattative ancora attive restituite dal server.'
              : 'Proposta corrente, consensi e scadenza provengono dalla trattativa F06.'}</p>
          </div>

          {selectedNegotiationId === null ? (
            <>
              <nav className="trade-request-filters" aria-label="Filtra richieste">
                {[
                  ['all', 'Tutte'],
                  ['sent', 'Inviate'],
                  ['answer', 'Da rispondere'],
                  ['waiting', 'In attesa'],
                ].map(([filter, label]) => (
                  <button key={filter} className={requestFilter === filter ? 'active' : ''} aria-pressed={requestFilter === filter} onClick={() => setRequestView(filter)}>
                    {label}
                  </button>
                ))}
              </nav>
              {requestState.status !== 'ready'
                ? <RequestState status={requestState.status === 'idle' ? 'loading' : requestState.status} error={requestState.error} retry={() => setRequestReload((value) => value + 1)} />
                : visibleRequests.length === 0
                  ? <RequestState empty emptyMessage={requestFilter === 'sent' ? 'Non hai richieste inviate in questa pagina.' : 'Nessuna richiesta attiva in questa categoria.'} />
                  : <ul className="trade-request-list">
                    {visibleRequests.map((negotiation) => {
                      const other = requestState.profiles[counterpartyId(negotiation, user.id)]
                      return (
                        <li className="trade-request" key={negotiation.id}>
                          <UserIdentity profile={other} />
                          <span className="trade-request-direction">{negotiationDirection(negotiation, user.id)}</span>
                          <div className="trade-request-status">
                            <strong>{requestStatus(negotiation, user.id)}</strong>
                            <small>Stato annuncio: {negotiation.announcementStatus}</small>
                          </div>
                          <span className="trade-request-expiry"><Clock3 size={16} /> Scade {new Date(negotiation.expiresAt).toLocaleDateString('it-IT')}</span>
                          <button className="btn-outline trade-detail-open" onClick={() => openNegotiation(negotiation.id)}>
                            DETTAGLI <ArrowRight size={16} />
                          </button>
                        </li>
                      )
                    })}
                  </ul>}
              {requestState.data && <PageControls data={requestState.data} onPageChange={setRequestPage} />}
              <p className="trade-api-limit">F06 non conserva uno storico delle trattative rifiutate: qui compaiono solo quelle attive.</p>
            </>
          ) : (
            <div className="trade-detail">
              <button className="btn-outline trade-detail-back" onClick={closeNegotiation}>
                <ArrowLeft size={17} /> TORNA ALLE RICHIESTE
              </button>
              {detailState.status === 'loading' || detailState.status === 'idle'
                ? <RequestState status="loading" />
                : detailState.status === 'error'
                  ? <RequestState status="error" error={detailState.error} retry={() => setDetailReload((value) => value + 1)} />
                  : detailState.status === 'completed' && detailState.trade
                    ? (
                      <div className="trade-detail-result">
                        <h3><Check size={21} /> SCAMBIO COMPLETATO</h3>
                        <p>Completato il {new Date(detailState.trade.completedAt).toLocaleString('it-IT')} · trattativa #{detailState.trade.id}</p>
                        <TradeOfferSummary title="Offerta del pubblicatore trasferita" offer={detailState.trade.publisherOffer} cardsByArt={cardsByArt} />
                        <TradeOfferSummary title="Offerta del rispondente trasferita" offer={detailState.trade.responderOffer} cardsByArt={cardsByArt} />
                      </div>
                    )
                    : detailState.status === 'rejected'
                      ? (
                        <div className="trade-detail-result">
                          <h3><X size={21} /> TRATTATIVA CHIUSA</h3>
                          <p>Stato annuncio restituito dal server: {detailState.announcement?.status || 'non disponibile'}.</p>
                        </div>
                      )
                      : currentNegotiation && (
                        <>
                          <div className="trade-detail-overview">
                            <div>
                              <span className="trade-detail-label">Controparte</span>
                              <UserIdentity profile={requestState.profiles[counterpartyId(currentNegotiation, user.id)]} />
                            </div>
                            <div className="trade-detail-facts">
                              <span>Trattativa #{currentNegotiation.id}</span>
                              <span>Versione proposta {currentNegotiation.offerVersion}</span>
                              <span><Clock3 size={16} /> Scade {new Date(currentNegotiation.expiresAt).toLocaleString('it-IT')}</span>
                            </div>
                          </div>
                          <div className="trade-detail-status">
                            <strong>{requestStatus(currentNegotiation, user.id)}</strong>
                            <span>Pubblicatore: {currentNegotiation.publisherAccepted ? 'consenso registrato' : 'in attesa'}</span>
                            <span>Rispondente: {currentNegotiation.responderAccepted ? 'consenso registrato' : 'in attesa'}</span>
                          </div>
                          <div className="trade-detail-offers">
                            <TradeOfferSummary title="Offerta del pubblicatore" offer={currentNegotiation.publisherOffer} cardsByArt={cardsByArt} />
                            <TradeOfferSummary title="Offerta del rispondente" offer={currentNegotiation.responderOffer} cardsByArt={cardsByArt} />
                          </div>
                          {currentNegotiation.announcementStatus === 'PENDING' ? (
                            <>
                              <div className="trade-detail-actions">
                                <button
                                  className="btn-primary small"
                                  disabled={busy !== null || currentAcceptance(currentNegotiation, user.id)}
                                  onClick={acceptCurrentOffer}
                                >
                                  <Check size={17} /> {currentAcceptance(currentNegotiation, user.id) ? 'CONSENSO GIÀ REGISTRATO' : 'ACCETTA PROPOSTA'}
                                </button>
                                <button className="btn-outline trade-reject" disabled={busy !== null} onClick={rejectCurrentOffer}>
                                  <X size={17} /> RIFIUTA
                                </button>
                                {currentNegotiation.isNegotiable && !counterOffer && (
                                  <button className="btn-outline trade-counter" disabled={busy !== null} onClick={beginCounterOffer}>
                                    MODIFICA PROPOSTA
                                  </button>
                                )}
                              </div>

                              {counterOffer && (
                                <div className="trade-counter-editor">
                                  <div className="trade-panel__heading">
                                    <h3>NUOVA CONTROPROPOSTA</h3>
                                    <p>La modifica sostituisce entrambi i lati e azzera i consensi correnti.</p>
                                  </div>
                                  {catalogState.status !== 'ready' || tradableState.status !== 'ready'
                                    ? <RequestState
                                      status={catalogState.status === 'error' || tradableState.status === 'error' ? 'error' : 'loading'}
                                      error={catalogState.error || tradableState.error}
                                      retry={loadResources}
                                    />
                                    : <>
                                      {['publisher', 'responder'].map((side) => {
                                        const sideLabel = side === 'publisher' ? 'Pubblicatore' : 'Rispondente'
                                        const isOwnSide = side === 'publisher'
                                          ? currentNegotiation.publisherId === user.id
                                          : currentNegotiation.responderId === user.id
                                        const cards = proposalCards(side)
                                        return (
                                          <section className="trade-counter-side" key={side}>
                                            <div className="trade-selection-heading">
                                              <h4>Carte offerte dal {sideLabel.toLocaleLowerCase('it-IT')}</h4>
                                              <small>{isOwnSide ? 'Selezione dalle tue carte scambiabili' : 'Selezione dal catalogo; la disponibilità sarà verificata dal server'}</small>
                                            </div>
                                            <label className="trade-search">
                                              <Search size={18} />
                                              <input type="search" value={counterSearch} onChange={(event) => setCounterSearch(event.target.value)} placeholder="Cerca carta o variante" />
                                            </label>
                                            {cards.length === 0
                                              ? <RequestState empty emptyMessage="Nessuna variante disponibile per questa selezione." />
                                              : <div className="trade-catalog-grid">
                                                {cards.map((card) => (
                                                  <TradeCardOption
                                                    key={cardKey(card.cardId, card.cardArtId)}
                                                    card={card}
                                                    selected={counterOffer[side][cardKey(card.cardId, card.cardArtId)]}
                                                    maximum={card.maximum}
                                                    onToggle={(value) => toggleCounterCard(side, value, card.maximum)}
                                                    onQuantityChange={(key, quantity) => changeCounterQuantity(side, key, quantity, card.maximum)}
                                                  />
                                                ))}
                                              </div>}
                                            <label className="trade-counter-currency">
                                              Scaglie offerte dal {sideLabel.toLocaleLowerCase('it-IT')}
                                              <input
                                                type="number"
                                                min="0"
                                                max="2147483647"
                                                step="1"
                                                value={counterOffer[`${side}Scaglie`]}
                                                onChange={(event) => setCounterOffer((current) => ({ ...current, [`${side}Scaglie`]: event.target.value }))}
                                              />
                                            </label>
                                          </section>
                                        )
                                      })}
                                      <div className="trade-detail-actions">
                                        <button className="btn-primary small" disabled={busy !== null} onClick={submitCounterOffer}>
                                          {busy === 'counter' ? 'INVIO…' : 'INVIA CONTROPROPOSTA'} <ArrowRight size={17} />
                                        </button>
                                        <button className="btn-outline" disabled={busy !== null} onClick={() => setCounterOffer(null)}>ANNULLA MODIFICHE</button>
                                      </div>
                                    </>}
                                </div>
                              )}
                            </>
                          ) : (
                            <p className="trade-detail-closed">La trattativa non è più attiva. Stato annuncio: {currentNegotiation.announcementStatus}.</p>
                          )}
                        </>
                      )}
            </div>
          )}
        </section>
      )}
    </section>
  )
}
