import { useEffect, useRef, useState } from 'react'
import { Send, ArrowLeft, UserX, Flame, Handshake, Search, X } from 'lucide-react'
import DeckPicker from './DeckPicker.jsx'
import { useChallengeableDecks } from '../../hooks/useChallengeableDecks.js'
import { useAuth } from '../../context/AuthContext.jsx'
import { listFriends } from '../../services/friendshipService.js'
import { createFriendlyChallenge, enqueuePvp, getPvpTicket, cancelPvpTicket, toBattleResult } from '../../services/pvpService.js'
import { getPublicProfile } from '../../services/authService.js'
import RequestState from '../ui/RequestState.jsx'

export default function NewChallenge({ onBack, toast, onResult }) {
  const { user, token } = useAuth()
  const deckOptions = useChallengeableDecks()
  const [query, setQuery] = useState('')
  const [target, setTarget] = useState(null)
  const [mode, setMode] = useState('friendly')
  const [deckId, setDeckId] = useState(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [friends, setFriends] = useState([])
  const [friendsStatus, setFriendsStatus] = useState('loading')
  const [friendsError, setFriendsError] = useState(null)
  const [friendRevision, setFriendRevision] = useState(0)
  const [ticket, setTicket] = useState(null)
  const [opponent, setOpponent] = useState(null)
  const polling = useRef(null)

  useEffect(() => {
    if (deckOptions.status !== 'ready') return
    setDeckId((current) => deckOptions.decks.some((deck) => deck.id === current)
      ? current
      : deckOptions.decks[0]?.id ?? null)
  }, [deckOptions.status, deckOptions.decks])

  useEffect(() => {
    if (!token) return
    const controller = new AbortController()
    setFriendsStatus('loading')
    setFriendsError(null)
    listFriends(token, controller.signal).then((items) => {
      if (!controller.signal.aborted) {
        setFriends(items)
        setFriendsStatus('ready')
      }
    }).catch((cause) => {
      if (!controller.signal.aborted) {
        setFriendsStatus('error')
        setFriendsError(cause)
      }
    })
    return () => controller.abort()
  }, [token, friendRevision])

  useEffect(() => () => {
    clearInterval(polling.current)
  }, [])

  const q = query.trim().toLowerCase()
  const results = q ? friends.filter((p) => p.nickname.toLowerCase().includes(q)) : friends

  const stopPolling = () => {
    clearInterval(polling.current)
    polling.current = null
  }

  const loadOpponent = async (battle, signal) => {
    if (!battle || !user?.id) return
    const opponentId = battle.playerAId === user.id ? battle.playerBId : battle.playerAId
    if (!Number.isInteger(opponentId) || opponentId < 1) return
    try {
      const profile = await getPublicProfile(opponentId, token, signal)
      setOpponent(profile)
      onResult?.(toBattleResult(battle, user, profile.nickname, profile.iconUrl))
    } catch (cause) {
      setError(cause.message || 'Profilo dell’avversario non disponibile.')
      onResult?.(toBattleResult(battle, user, 'Avversario'))
    }
  }

  const send = async () => {
    if (!deckId || busy) return
    if (mode === 'friendly' && !target) return
    setBusy(true)
    setError('')
    try {
      if (mode === 'friendly') {
        await createFriendlyChallenge(target.otherUserId, deckId, token)
        toast?.(`Sfida amichevole inviata a ${target.nickname}: in attesa di risposta.`)
        onBack()
        return
      }
      stopPolling()
      setOpponent(null)
      const response = await enqueuePvp(deckId, token)
      setTicket(response)
      if (response.status === 'MATCHED') {
        await loadOpponent(response.battle)
        toast?.('Match PVP trovato.')
        return
      }
      polling.current = setInterval(async () => {
        try {
          const status = await getPvpTicket(response.ticketId, token)
          setTicket(status)
          if (status.status === 'MATCHED') {
            stopPolling()
            await loadOpponent(status.battle)
            toast?.('Match PVP trovato.')
          } else if (status.status === 'CANCELLED') {
            stopPolling()
          }
        } catch (cause) {
          stopPolling()
          setError(cause.message || 'Impossibile verificare lo stato del matchmaking.')
        }
      }, 1500)
    } catch (cause) {
      setError(cause.message || 'Impossibile avviare la sfida.')
    } finally {
      setBusy(false)
    }
  }

  const cancel = async () => {
    if (!ticket || busy) return
    setBusy(true)
    setError('')
    try {
      const response = await cancelPvpTicket(ticket.ticketId, token)
      setTicket(response)
      stopPolling()
      toast?.('Ricerca PVP annullata.')
    } catch (cause) {
      setError(cause.message || 'Impossibile annullare la ricerca PVP.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="gp-panel">
      <button className="gp-back" onClick={onBack}><ArrowLeft size={16} /> TORNA ALLE SFIDE</button>
      <h2 className="gp-h">Nuova sfida</h2>
      <p className="gp-sub">Scegli la modalità e il mazzo con cui giocare.</p>

      <div className="gp-new-grid">
        <div>
          <h3 className="gp-h3">1 · Avversario</h3>
          {mode === 'friendly' ? (
            <>
              <label className="gp-search">
                <Search size={18} />
                <input value={query} onChange={(e) => { setQuery(e.target.value); setError('') }} placeholder="Cerca tra i tuoi amici" aria-label="Cerca amico" />
              </label>
              <RequestState status={friendsStatus === 'loading' ? 'loading' : friendsStatus === 'error' ? 'error' : 'ready'} error={friendsError} retry={() => setFriendRevision((value) => value + 1)} />
              {friendsStatus === 'ready' && (
                <ul className="gp-players">
                  {results.map((p) => (
                    <li key={p.otherUserId}>
                      <button className={`gp-player ${target?.otherUserId === p.otherUserId ? 'on' : ''}`} onClick={() => { setTarget(p); setError('') }}>
                        <img className="avatar" src={p.iconUrl || '/img/avatar-cyborg.jpg'} alt="" />
                        <span className="grow"><strong>{p.nickname}</strong><small>ID {p.otherUserId}</small></span>
                      </button>
                    </li>
                  ))}
                  {results.length === 0 && (
                    <li className="gp-nores"><UserX size={20} /> {friends.length === 0 ? 'Non hai ancora amici. Accetta una richiesta di amicizia per iniziare.' : `Nessun amico con il nome «${query.trim()}».`}</li>
                  )}
                </ul>
              )}
            </>
          ) : (
            <div className="gp-versus gp-pvp-versus">
              <div className="gp-who"><img className="avatar lg cyan" src={user.avatar || '/img/avatar-cyborg.jpg'} alt="" /><strong>{user.name}</strong><small>{user.rankingPoints ?? 0} punti</small></div>
              <div className="gp-vs">VS</div>
              <div className="gp-who">
                {opponent ? <><img className="avatar lg red" src={opponent.iconUrl || '/img/avatar-cyborg.jpg'} alt="" /><strong>{opponent.nickname}</strong><small>Avversario trovato</small></>
                  : <><div className="gp-opponent-placeholder"><UserX size={32} /></div><strong>{ticket?.status === 'WAITING' ? 'Ricerca in corso…' : ticket?.status === 'CANCELLED' ? 'Ricerca annullata' : 'In attesa del match'}</strong><small>Nessun avversario inventato</small></>}
              </div>
            </div>
          )}
        </div>

        <div>
          <h3 className="gp-h3">2 · Modalità</h3>
          <div className="gp-modes">
            <button className={mode === 'friendly' ? 'on' : ''} onClick={() => setMode('friendly')}>
              <Handshake size={22} /><span><strong>Amichevole</strong><small>Nessun punto classifica</small></span>
            </button>
            <button className={mode === 'ranked' ? 'on' : ''} onClick={() => { setMode('ranked'); setTarget(null); stopPolling(); setTicket(null); setOpponent(null); }}>
              <Flame size={22} /><span><strong>PVP</strong><small>Matchmaking classificato</small></span>
            </button>
          </div>

          <h3 className="gp-h3">3 · Il tuo mazzo</h3>
          <DeckPicker
            decks={deckOptions.decks}
            status={deckOptions.status}
            error={deckOptions.error}
            retry={deckOptions.retry}
            value={deckId}
            onChange={setDeckId}
          />
        </div>
      </div>

      {error && <p className="gp-error" role="alert">{error}</p>}
      <div className="gp-actions">
        {mode === 'friendly' ? (
          <button className="btn-primary" disabled={!target || !deckId || busy || deckOptions.status !== 'ready'} onClick={send}>
            <Send size={20} /> {busy ? 'CARICAMENTO…' : target ? `INVIA SFIDA A ${target.nickname.toUpperCase()}` : 'SCEGLI UN AMICO'}
          </button>
        ) : (
          <>
            {ticket?.status === 'WAITING' && <button className="btn-outline danger" disabled={busy} onClick={cancel}><X size={18} /> ANNULLA RICERCA</button>}
            <button className="btn-primary" disabled={!deckId || busy || ticket?.status === 'WAITING' || ticket?.status === 'MATCHED' || deckOptions.status !== 'ready'} onClick={send}>
              <Send size={20} /> {busy ? 'RICERCA…' : ticket?.status === 'MATCHED' ? 'MATCH TROVATO' : ticket?.status === 'WAITING' ? 'RICERCA IN CORSO…' : 'CERCA SFIDA'}
            </button>
          </>
        )}
      </div>
    </section>
  )
}
