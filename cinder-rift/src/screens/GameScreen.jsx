import { useEffect, useState } from 'react'
import ChallengeList from '../components/game/ChallengeList.jsx'
import NewChallenge from '../components/game/NewChallenge.jsx'
import ChallengeDetail from '../components/game/ChallengeDetail.jsx'
import { useAuth } from '../context/AuthContext.jsx'
import { getBattleHistory, acceptFriendlyChallenge, declineFriendlyChallenge, listPvpChallenges, toBattleResult } from '../services/pvpService.js'
import { getPublicProfile } from '../services/authService.js'
import { parseBattleReport } from '../models/battleReport.js'

/**
 * Sezione GIOCA: sfide ricevute / inviate / storico, nuova sfida, dettaglio, resoconto.
 * `initial` = { open: idSfida } | { view: 'new' } permette alla Home di aprire direttamente una vista.
 */
export default function GameScreen({ user, initial, go, toast, onResult }) {
  const { token } = useAuth()
  const [challenges, setChallenges] = useState([])
  const [history, setHistory] = useState([])
  const [historyStatus, setHistoryStatus] = useState('loading')
  const [historyError, setHistoryError] = useState(null)
  const [revision, setRevision] = useState(0)
  const [view, setView] = useState(() => {
    if (initial?.view === 'new') return { name: 'new' }
    if (initial?.open) return { name: 'detail', id: initial.open }
    return { name: 'list' }
  })

  useEffect(() => {
    const prev = document.title
    document.title = 'Sfide — Cinder-Rift'
    return () => { document.title = prev }
  }, [])

  useEffect(() => {
    if (!token) return
    const controller = new AbortController()
    setChallenges([])
    listPvpChallenges(token, controller.signal).then((lists) => {
      if (controller.signal.aborted) return
      const incoming = lists.incoming.filter((challenge) => challenge.status === 'PENDING').map((challenge) => ({
        id: challenge.id,
        direction: 'received',
        mode: 'friendly',
        opponent: { name: challenge.challengerNickname, avatar: '/img/avatar-cyborg.jpg', faction: null },
        status: 'pending',
        createdAt: new Date(challenge.createdAt).getTime(),
      }))
      const outgoing = lists.outgoing.filter((challenge) => challenge.status === 'PENDING').map((challenge) => ({
        id: challenge.id,
        direction: 'sent',
        mode: 'friendly',
        opponent: { name: challenge.opponentNickname, avatar: '/img/avatar-cyborg.jpg', faction: null },
        status: 'pending',
        createdAt: new Date(challenge.createdAt).getTime(),
      }))
      setChallenges([...incoming, ...outgoing])
    }).catch((error) => {
      if (!controller.signal.aborted) toast(error.message)
    })
    return () => controller.abort()
  }, [token, revision, toast])

  useEffect(() => {
    if (!token || !user?.id) return
    const controller = new AbortController()
    setHistory([])
    setHistoryStatus('loading')
    setHistoryError(null)
    getBattleHistory(token, controller.signal).then(async (records) => {
      const items = await Promise.all(records.map(async (record) => {
        let opponentName = record.mode === 'PVE' ? 'Campagna' : 'Avversario non disponibile'
        let opponentAvatar = null
        if (record.mode !== 'PVE') {
          const opponentId = record.playerAId === user.id ? record.playerBId : record.playerAId
          if (Number.isInteger(opponentId) && opponentId > 0) {
            try {
              const profile = await getPublicProfile(opponentId, token, controller.signal)
              opponentName = profile.nickname
              opponentAvatar = profile.iconUrl
            } catch {
              if (controller.signal.aborted) return null
            }
          }
        }
        const battleResult = toBattleResult(record, user, opponentName, opponentAvatar)
        const parsed = parseBattleReport(battleResult)
        const outcome = {
          VICTORY: 'win',
          DEFEAT: 'loss',
          DRAW: 'draw',
        }[battleResult.outcome] ?? 'unknown'
        const timestamp = Date.parse(record.createdAt)
        return {
          id: record.id,
          mode: record.mode,
          opponent: { name: opponentName, avatar: opponentAvatar || '/img/avatar-cyborg.jpg' },
          status: 'completed',
          outcome,
          score: parsed.score,
          createdAt: Number.isFinite(timestamp) ? timestamp : null,
          battleResult,
        }
      }))
      if (controller.signal.aborted) return
      setHistory(items.filter(Boolean))
      setHistoryStatus('ready')
    }).catch((error) => {
      if (controller.signal.aborted) return
      setHistoryError(error)
      setHistoryStatus('error')
    })
    return () => controller.abort()
  }, [token, user?.id, revision])

  const list = () => setView({ name: 'list' })
  const current = view.id != null ? challenges.find((c) => c.id === view.id) : null

  const accept = async (c, deck) => {
    const response = await acceptFriendlyChallenge(c.id, deck.id, token)
    toast('Sfida amichevole completata.')
    if (response.battle) onResult?.(toBattleResult(response.battle, user, c.opponent.name, c.opponent.avatar))
    setRevision((value) => value + 1)
    list()
  }
  const decline = async (c) => {
    await declineFriendlyChallenge(c.id, token)
    toast(`Sfida con ${c.opponent.name} aggiornata.`)
    setRevision((value) => value + 1)
    list()
  }
  const send = () => setRevision((value) => value + 1)

  return (
    <main className="gp">
      {view.name === 'list' && (
        <ChallengeList
          challenges={challenges}
          history={history}
          historyStatus={historyStatus}
          historyError={historyError}
          onRetryHistory={() => setRevision((value) => value + 1)}
          onNew={() => setView({ name: 'new' })}
          onOpen={(c) => {
            if (c.battleResult) onResult?.(c.battleResult)
            else setView({ name: 'detail', id: c.id })
          }}
          onCancel={async (c) => {
            await declineFriendlyChallenge(c.id, token)
            toast(`Sfida a ${c.opponent.name} annullata.`)
            setRevision((value) => value + 1)
          }}
        />
      )}
      {view.name === 'new' && (
        <NewChallenge
          onSend={send}
          onBack={list}
          toast={toast}
          onResult={onResult}
        />
      )}
      {view.name === 'detail' && current?.status === 'pending' && (
        <ChallengeDetail
          challenge={current}
          user={user}
          onAccept={accept}
          onDecline={decline}
          onBack={list}
        />
      )}
      {view.name === 'detail' && current?.status !== 'pending' ? (
        <section className="gp-panel gp-empty"><p>Questa sfida non è più disponibile.</p><button className="btn-outline" onClick={list}>TORNA ALLE SFIDE</button></section>
      ) : null}
    </main>
  )
}
