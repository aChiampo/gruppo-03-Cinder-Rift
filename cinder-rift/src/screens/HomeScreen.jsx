import Campaign from '../components/home/Campaign.jsx'
import PendingChallenges from '../components/home/PendingChallenges.jsx'
import LastMatch from '../components/home/LastMatch.jsx'
import NewChallengeBanner from '../components/home/NewChallengeBanner.jsx'
import News from '../components/home/News.jsx'
import Decks from '../components/home/Decks.jsx'
import { lastMatch as demoLastMatch } from '../data/challenges.js'
import { decks } from '../data/decks.js'
import { useChallenges } from '../hooks/useChallenges.js'
import { acceptChallenge, timeAgo, formatDate, modeLabel } from '../services/challengeStore.js'
import { isPlayable } from '../models/battle.js'
import { getMyDeck } from '../data/playableDecks.js'
import { useAuth } from '../context/AuthContext.jsx'

const RESULT = { win: 'VITTORIA', loss: 'SCONFITTA', draw: 'PAREGGIO' }

export default function HomeScreen({ go, toast, activeDeck, setActiveDeck }) {
  const { user } = useAuth()
  const { challenges } = useChallenges()
  const deckName = getMyDeck(activeDeck)?.name ?? decks.find((d) => d.id === activeDeck)?.name

  // Sfide ricevute ancora senza risposta (stesso archivio della pagina Gioca)
  const pending = challenges
    .filter((c) => c.direction === 'received' && c.status === 'pending')
    .map((c) => ({ id: c.id, from: c.opponent.name, avatar: c.opponent.avatar, type: `Sfida ${c.mode === 'ranked' ? 'classificata' : 'amichevole'}`, ago: timeAgo(c.createdAt) }))

  // "Accetta" dalla Home gioca subito col mazzo in uso e apre il resoconto
  const accept = (c) => {
    if (!isPlayable(getMyDeck(activeDeck))) {
      toast(`${deckName} non è completo: scegli un altro mazzo.`)
      go('gioca', { open: c.id })
      return
    }
    const closed = acceptChallenge(c.id, activeDeck)
    if (closed) go('gioca', { open: closed.id })
  }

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
        <Campaign onStart={() => go('campagna')} />
        <div className="two">
          <PendingChallenges items={pending} onAccept={accept} onAll={() => go('gioca')} />
          <LastMatch match={match} onDetails={() => go('gioca', last ? { open: last.id } : null)} />
        </div>
        <NewChallengeBanner onClick={() => go('gioca', { view: 'new' })} />
      </div>
      <aside className="col-side">
        <News onAll={() => toast('Pagina novità non ancora disponibile.')} />
        <Decks onManage={() => go('deck')} onEdit={(deckId) => go('deck', { editDeckId: deckId })} />
      </aside>
    </main>
  )
}
