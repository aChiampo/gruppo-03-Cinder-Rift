import Campaign from '../components/home/Campaign.jsx'
import PendingChallenges from '../components/home/PendingChallenges.jsx'
import LastMatch from '../components/home/LastMatch.jsx'
import NewChallengeBanner from '../components/home/NewChallengeBanner.jsx'
import Friendships from '../components/home/Friendships.jsx'
import Decks from '../components/home/Decks.jsx'
import { lastMatch as demoLastMatch } from '../data/challenges.js'
import { useChallenges } from '../hooks/useChallenges.js'
import { timeAgo, formatDate, modeLabel } from '../services/challengeStore.js'
import { useAuth } from '../context/AuthContext.jsx'

const RESULT = { win: 'VITTORIA', loss: 'SCONFITTA', draw: 'PAREGGIO' }

export default function HomeScreen({ go }) {
  const { user } = useAuth()
  const { challenges } = useChallenges()

  // Sfide ricevute ancora senza risposta (stesso archivio della pagina Gioca)
  const pending = challenges
    .filter((c) => c.direction === 'received' && c.status === 'pending')
    .map((c) => ({ id: c.id, from: c.opponent.name, avatar: c.opponent.avatar, type: `Sfida ${c.mode === 'ranked' ? 'classificata' : 'amichevole'}`, ago: timeAgo(c.createdAt) }))

  // Ultima sfida giocata (se non ce n'è ancora, l'esempio del prototipo)
  const last = challenges.filter((c) => c.status === 'completed').sort((a, b) => b.resolvedAt - a.resolvedAt)[0]
  const match = last
    ? {
        me: { name: user.name, avatar: user.avatar || '/img/avatar-cyborg.jpg' },
        opponent: { name: last.opponent.name, avatar: last.opponent.avatar },
        result: RESULT[last.result.outcome], score: `${last.result.wins.a} - ${last.result.wins.b}`, rounds: last.result.rounds,
        date: formatDate(last.resolvedAt), duration: `${last.result.rounds} round`, mode: modeLabel(last.mode),
      }
    : demoLastMatch

  return (
    <main className="grid">
      <div className="col-main">
        <NewChallengeBanner onClick={() => go('gioca', { view: 'new' })} />
        <div className="two">
          <PendingChallenges items={pending} onAccept={(challenge) => go('gioca', { open: challenge.id })} onAll={() => go('gioca')} />
          <LastMatch match={match} onDetails={() => go('gioca', last ? { open: last.id } : null)} />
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
