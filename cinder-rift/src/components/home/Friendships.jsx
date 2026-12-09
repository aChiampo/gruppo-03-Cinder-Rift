import { useCallback, useEffect, useState } from 'react'
import { Check, UserMinus, UserPlus, Users, X } from 'lucide-react'
import Panel from '../ui/Panel.jsx'
import RequestState from '../ui/RequestState.jsx'
import { useAuth } from '../../context/AuthContext.jsx'
import {
  acceptFriendRequest,
  deleteFriendRequest,
  listFriendRequests,
  listFriends,
  removeFriend,
  sendFriendRequest,
} from '../../services/friendshipService.js'

const EMPTY = { friends: [], incoming: [], outgoing: [] }

function FriendRow({ person, children }) {
  return (
    <li className="friendship-row">
      <img className="avatar" src={person.iconUrl || '/img/avatar-cyborg.jpg'} alt="" />
      <div className="grow">
        <strong>{person.nickname}</strong>
        <small>ID {person.otherUserId}</small>
      </div>
      <div className="friendship-actions">{children}</div>
    </li>
  )
}

export default function Friendships() {
  const { token } = useAuth()
  const [revision, setRevision] = useState(0)
  const [data, setData] = useState({ ...EMPTY, status: 'loading', error: null })
  const [recipientNickname, setRecipientNickname] = useState('')
  const [busy, setBusy] = useState(false)
  const [actionError, setActionError] = useState(null)
  const [notice, setNotice] = useState('')

  const retry = useCallback(() => setRevision((value) => value + 1), [])

  useEffect(() => {
    const controller = new AbortController()
    setData((current) => ({ ...current, status: 'loading', error: null }))
    Promise.all([
      listFriends(token, controller.signal),
      listFriendRequests('incoming', token, controller.signal),
      listFriendRequests('outgoing', token, controller.signal),
    ]).then(([friends, incoming, outgoing]) => {
      if (!controller.signal.aborted) setData({ friends, incoming, outgoing, status: 'ready', error: null })
    }).catch((error) => {
      if (!controller.signal.aborted) setData((current) => ({ ...current, status: 'error', error }))
    })
    return () => controller.abort()
  }, [token, revision])

  const perform = async (action, successMessage) => {
    setBusy(true)
    setActionError(null)
    setNotice('')
    try {
      await action()
      setNotice(successMessage)
      retry()
      return true
    } catch (error) {
      setActionError(error)
      return false
    } finally {
      setBusy(false)
    }
  }

  const submitRequest = async (event) => {
    event.preventDefault()
    const sent = await perform(
      () => sendFriendRequest(recipientNickname, token),
      'Richiesta di amicizia inviata.',
    )
    if (sent) setRecipientNickname('')
  }

  const dateLabel = (value) => value
    ? new Date(value).toLocaleDateString('it-IT')
    : null

  return (
    <Panel icon={Users} title="AMICIZIE">
      <form className="friendship-form" onSubmit={submitRequest}>
        <label htmlFor="friendship-recipient-nickname">Invia una richiesta tramite nickname</label>
        <div>
          <input
            id="friendship-recipient-nickname"
            type="text"
            maxLength={50}
            required
            value={recipientNickname}
            onChange={(event) => setRecipientNickname(event.target.value)}
            placeholder="Nickname utente"
            disabled={busy}
          />
          <button className="btn-outline" type="submit" disabled={busy}>
            <UserPlus size={16} /> INVIA
          </button>
        </div>
      </form>

      {actionError && (
        <p className="friendship-message error" role="alert">
          {actionError.message}
          {actionError.status > 0 && ` (HTTP ${actionError.status})`}
        </p>
      )}
      {notice && <p className="friendship-message" role="status">{notice}</p>}
      <RequestState status={data.status} error={data.error} retry={retry} />

      {data.status === 'ready' && (
        <div className="friendship-groups">
          <section>
            <h3>RICHIESTE RICEVUTE</h3>
            <ul className="friendship-list">
              {data.incoming.length === 0 && <li className="empty">Nessuna richiesta ricevuta.</li>}
              {data.incoming.map((person) => (
                <FriendRow key={person.otherUserId} person={person}>
                  <button
                    className="friendship-icon-button"
                    type="button"
                    disabled={busy}
                    onClick={() => perform(
                      () => acceptFriendRequest(person.otherUserId, token),
                      `Richiesta di ${person.nickname} accettata.`,
                    )}
                    aria-label={`Accetta la richiesta di ${person.nickname}`}
                    title="Accetta"
                  >
                    <Check size={17} />
                  </button>
                  <button
                    className="friendship-icon-button danger"
                    type="button"
                    disabled={busy}
                    onClick={() => perform(
                      () => deleteFriendRequest(person.otherUserId, token),
                      `Richiesta di ${person.nickname} rifiutata.`,
                    )}
                    aria-label={`Rifiuta la richiesta di ${person.nickname}`}
                    title="Rifiuta"
                  >
                    <X size={17} />
                  </button>
                </FriendRow>
              ))}
            </ul>
          </section>

          <section>
            <h3>RICHIESTE INVIATE</h3>
            <ul className="friendship-list">
              {data.outgoing.length === 0 && <li className="empty">Nessuna richiesta inviata.</li>}
              {data.outgoing.map((person) => (
                <FriendRow key={person.otherUserId} person={person}>
                  <button
                    className="friendship-icon-button danger"
                    type="button"
                    disabled={busy}
                    onClick={() => perform(
                      () => deleteFriendRequest(person.otherUserId, token),
                      `Richiesta a ${person.nickname} annullata.`,
                    )}
                    aria-label={`Annulla la richiesta a ${person.nickname}`}
                    title="Annulla richiesta"
                  >
                    <X size={17} />
                  </button>
                </FriendRow>
              ))}
            </ul>
          </section>

          <section>
            <h3>I TUOI AMICI</h3>
            <ul className="friendship-list">
              {data.friends.length === 0 && <li className="empty">Non hai ancora amici.</li>}
              {data.friends.map((person) => (
                <FriendRow key={person.otherUserId} person={person}>
                  {dateLabel(person.acceptedAt) && <small className="friendship-date">{dateLabel(person.acceptedAt)}</small>}
                  <button
                    className="friendship-icon-button danger"
                    type="button"
                    disabled={busy}
                    onClick={() => perform(
                      () => removeFriend(person.otherUserId, token),
                      `${person.nickname} rimosso dagli amici.`,
                    )}
                    aria-label={`Rimuovi ${person.nickname} dagli amici`}
                    title="Rimuovi amico"
                  >
                    <UserMinus size={17} />
                  </button>
                </FriendRow>
              ))}
            </ul>
          </section>
        </div>
      )}
    </Panel>
  )
}
