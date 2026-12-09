import { useEffect, useState } from 'react'
import Campaign from '../components/home/Campaign.jsx'
import PendingChallenges from '../components/home/PendingChallenges.jsx'
import LastMatch from '../components/home/LastMatch.jsx'
import NewChallengeBanner from '../components/home/NewChallengeBanner.jsx'
import Friendships from '../components/home/Friendships.jsx'
import Decks from '../components/home/Decks.jsx'
import { getBattleHistory, listPvpChallenges, toBattleResult } from '../services/pvpService.js'
import { getPublicProfile } from '../services/authService.js'
import { useAuth } from '../context/AuthContext.jsx'
import { parseBattleReport } from '../models/battleReport.js'

function formatChallengeTime(value) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return 'Data non disponibile'
  const minutes = Math.max(0, Math.round((Date.now() - date.getTime()) / 60000))
  if (minutes < 1) return 'adesso'
  if (minutes < 60) return `${minutes} min fa`
  const hours = Math.round(minutes / 60)
  if (hours < 24) return `${hours} h fa`
  return date.toLocaleDateString('it-IT')
}

function formatMatchDate(value) {
  const date = new Date(value)
  return Number.isNaN(date.getTime())
    ? 'Data non disponibile'
    : date.toLocaleDateString('it-IT', { day: 'numeric', month: 'short', year: 'numeric' })
}

function resultFor(record, userId) {
  if (record.mode === 'PVE') {
    if (record.outcome === 'VICTORY') return 'VITTORIA'
    if (record.outcome === 'DEFEAT') return 'SCONFITTA'
    return record.outcome === 'DRAW' ? 'PAREGGIO' : 'RISULTATO NON DISPONIBILE'
  }
  if (record.outcome === 'DRAW') return 'PAREGGIO'
  const isPlayerA = record.playerAId === userId
  const won = (isPlayerA && record.outcome === 'PLAYER_A_WIN')
    || (!isPlayerA && record.outcome === 'PLAYER_B_WIN')
  if (won) return 'VITTORIA'
  if (record.outcome === 'PLAYER_A_WIN' || record.outcome === 'PLAYER_B_WIN') return 'SCONFITTA'
  return 'RISULTATO NON DISPONIBILE'
}

function matchingCurrentPveStage(record, recentBattle) {
  if (record.mode !== 'PVE' || !recentBattle?.stageId ||
    typeof recentBattle.stageTitle !== 'string' || !recentBattle.stageTitle.trim() ||
    !Array.isArray(record.battleLog) || !Array.isArray(recentBattle.battleLog) ||
    record.battleLog.length !== recentBattle.battleLog.length) return null
  return record.battleLog.every((line, index) => line === recentBattle.battleLog[index])
    ? recentBattle.stageTitle.trim()
    : null
}

export default function HomeScreen({ go, onResult, recentBattle }) {
  const { user, token } = useAuth()
  const [pending, setPending] = useState([])
  const [match, setMatch] = useState(undefined)
  const [challengeError, setChallengeError] = useState(null)
  const [historyError, setHistoryError] = useState(null)

  useEffect(() => {
    if (!token) return
    const controller = new AbortController()
    setChallengeError(null)
    setHistoryError(null)

    listPvpChallenges(token, controller.signal).then(async ({ incoming }) => {
      if (!controller.signal.aborted) {
        const items = await Promise.all(incoming.map(async (challenge) => {
          let avatar = '/img/avatar-cyborg.jpg'
          try {
            const profile = await getPublicProfile(challenge.challengerId, token, controller.signal)
            if (profile.iconUrl) avatar = profile.iconUrl
          } catch { /* The real nickname remains available in the challenge payload. */ }
          return {
            id: challenge.id,
            from: challenge.challengerNickname,
            avatar,
            type: 'Sfida amichevole',
            ago: formatChallengeTime(challenge.createdAt),
          }
        }))
        if (!controller.signal.aborted) setPending(items)
      }
    }).catch((error) => {
      if (!controller.signal.aborted) setChallengeError(error)
    })

    getBattleHistory(token, controller.signal).then(async (history) => {
      if (controller.signal.aborted) return
      const last = history[0]
      if (!last) {
        setMatch(null)
        return
      }
      let opponent = null
      if (last.mode !== 'PVE') {
        const opponentId = last.playerAId === user.id ? last.playerBId : last.playerAId
        if (Number.isInteger(opponentId) && opponentId > 0) {
          try { opponent = await getPublicProfile(opponentId, token, controller.signal) } catch { /* Profile absence must not fabricate data. */ }
        }
      }
      const battleResult = toBattleResult(last, user, opponent?.nickname || (last.mode === 'PVE' ? 'Avversario PvE' : 'Avversario'), opponent?.iconUrl)
      const stageTitle = matchingCurrentPveStage(last, recentBattle)
      if (stageTitle) {
        battleResult.stageId = recentBattle.stageId
        battleResult.stageTitle = stageTitle
      }
      const report = parseBattleReport(battleResult)
      const campaignLabel = stageTitle ? `Campagna - ${stageTitle}` : 'Campagna'
      if (!controller.signal.aborted) setMatch({
        me: { name: user.name, avatar: user.avatar || '/img/avatar-cyborg.jpg' },
        opponent: opponent
          ? { name: opponent.nickname, avatar: opponent.iconUrl || '/img/avatar-cyborg.jpg' }
          : { name: last.mode === 'PVE' ? campaignLabel : 'Avversario non disponibile', avatar: '/img/avatar-cyborg.jpg' },
        result: resultFor(last, user.id),
        date: formatMatchDate(last.createdAt),
        mode: last.mode === 'RANKED' ? 'PVP' : last.mode === 'FRIENDLY' ? 'Amichevole' : campaignLabel,
        score: report.score ? `${report.score[0]} - ${report.score[1]}` : null,
        rounds: report.score ? null : null,
        battleResult,
      })
    }).catch((error) => {
      if (!controller.signal.aborted) setHistoryError(error)
    })

    return () => controller.abort()
  }, [token, user?.id, user?.name, user?.avatar, recentBattle])

  return (
    <main className="grid">
      <div className="col-main">
        <NewChallengeBanner onClick={() => go('gioca', { view: 'new' })} />
        <div className="two">
          <PendingChallenges items={pending} error={challengeError} onAccept={(challenge) => go('gioca', { open: challenge.id })} onAll={() => go('gioca')} />
          <LastMatch match={match} error={historyError} onDetails={() => match?.battleResult && onResult?.(match.battleResult)} />
        </div>
        <Campaign onStart={() => go('campagna')} />
      </div>
      <aside className="col-side">
        <Friendships />
        <Decks onManage={() => go('deck')} onEdit={(deckId) => go('deck', { editDeckId: deckId })} />
      </aside>
    </main>
  )
}
