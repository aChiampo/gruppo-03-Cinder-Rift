import { useEffect, useState } from 'react'
import ChallengeList from '../components/game/ChallengeList.jsx'
import NewChallenge from '../components/game/NewChallenge.jsx'
import ChallengeDetail from '../components/game/ChallengeDetail.jsx'
import MatchReport from '../components/game/MatchReport.jsx'
import { useChallenges } from '../hooks/useChallenges.js'
import * as store from '../services/challengeStore.js'
import { playerByName } from '../data/playableDecks.js'

/**
 * Sezione GIOCA: sfide ricevute / inviate / storico, nuova sfida, dettaglio, resoconto.
 * `initial` = { open: idSfida } | { view: 'new' } permette alla Home di aprire direttamente una vista.
 */
export default function GameScreen({ user, initial, go, toast }) {
  const { challenges } = useChallenges()
  const [view, setView] = useState(() => {
    if (initial?.view === 'new') return { name: 'new' }
    if (initial?.open) {
      const c = store.getChallenge(initial.open)
      if (c) return { name: c.status === 'completed' ? 'report' : 'detail', id: c.id }
    }
    return { name: 'list' }
  })

  useEffect(() => {
    const prev = document.title
    document.title = 'Sfide — Cinder-Rift'
    return () => { document.title = prev }
  }, [])

  const list = () => setView({ name: 'list' })
  const current = view.id != null ? challenges.find((c) => c.id === view.id) : null

  const accept = (c, deck) => {
    const closed = store.acceptChallenge(c.id, deck)
    if (closed) setView({ name: 'report', id: closed.id })
  }
  const decline = (c) => { store.declineChallenge(c.id); toast(`Hai rifiutato la sfida di ${c.opponent.name}.`); list() }
  const send = ({ name, mode, deck }) => {
    store.sendChallenge({ name, mode, deck }) // lancia un errore se il nome non esiste o c'è già una sfida in attesa
    toast(`Sfida inviata a ${playerByName(name).name}: in attesa di risposta.`)
    list()
  }

  return (
    <main className="gp">
      {view.name === 'list' && (
        <ChallengeList
          challenges={challenges}
          onNew={() => setView({ name: 'new' })}
          onOpen={(c) => setView({ name: c.status === 'completed' ? 'report' : 'detail', id: c.id })}
          onCancel={(c) => { store.declineChallenge(c.id); toast(`Sfida a ${c.opponent.name} annullata.`) }}
          onSimulate={() => { const c = store.simulateIncoming(); toast(c ? `Nuova sfida da ${c.opponent.name}!` : 'Hai già una sfida in attesa da ogni giocatore.') }}
          onReset={() => { store.resetDemo(); toast('Dati demo ripristinati.') }}
        />
      )}
      {view.name === 'new' && (
        <NewChallenge
          onSend={send}
          onBack={list}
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
      {view.name === 'report' && current?.status === 'completed' && (
        <MatchReport key={current.id} challenge={current} user={user} onHome={() => go('home')} onBack={list} />
      )}
      {(view.name === 'detail' && current?.status !== 'pending') || (view.name === 'report' && current?.status !== 'completed') ? (
        <section className="gp-panel gp-empty"><p>Questa sfida non è più disponibile.</p><button className="btn-outline" onClick={list}>TORNA ALLE SFIDE</button></section>
      ) : null}
    </main>
  )
}
