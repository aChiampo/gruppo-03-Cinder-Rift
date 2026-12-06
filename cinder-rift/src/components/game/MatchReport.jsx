import { useEffect, useMemo, useRef, useState } from 'react'
import { Swords, Home, Heart, Trophy, Star, Flag, Play, Square, ArrowRight, ChevronLeft, ChevronRight, Zap } from 'lucide-react'
import { matchOf, modeLabel } from '../../services/challengeStore.js'
import { START_LIFE, ROUNDS, ROUNDS_TO_WIN, effectOf } from '../../models/battle.js'

const HEAD = {
  win: { title: 'VITTORIA!', sub: 'Hai conquistato il round e vinto la sfida!' },
  loss: { title: 'SCONFITTA', sub: 'L’avversario ha prevalso. Cambia mazzo e riprova!' },
  draw: { title: 'PAREGGIO', sub: 'Nessuno dei due ha avuto la meglio.' },
}
const WORD = { a: 'Vittoria', b: 'Sconfitto', draw: 'Pareggio' }
const CLS = { a: 'win', b: 'loss', draw: 'draw' }

function BattleCard({ stats, side }) {
  const { card, atk, def, atkBonus, defBonus } = stats
  return (
    <div className="rp-card-wrap">
      <article className={`rp-card ${side}`}>
        <span className="rp-energy">{card.energy}</span>
        <img src={card.image} alt="" />
        <strong>{card.name}</strong>
      </article>
      <dl className="rp-stats">
        <div><dt>Attacco:</dt><dd>{atk}{atkBonus > 0 && <em> (+{atkBonus})</em>}</dd></div>
        <div><dt>Difesa:</dt><dd>{def}{defBonus > 0 && <em> (+{defBonus})</em>}</dd></div>
      </dl>
    </div>
  )
}

export default function MatchReport({ challenge: c, user, onHome, onBack }) {
  const match = useMemo(() => matchOf(c), [c])
  const total = match.steps.length
  const [cursor, setCursor] = useState(0) // quanti scontri sono "già successi" (replay)
  const [playing, setPlaying] = useState(total > 0)
  const [sel, setSel] = useState({ round: 1, duel: 0 })
  const timer = useRef(null)

  // Replay: mostra uno scontro alla volta e segue la selezione
  useEffect(() => {
    if (!playing) return
    timer.current = setInterval(() => {
      setCursor((cur) => {
        const next = cur + 1
        const s = match.steps[next - 1]
        if (s) setSel({ round: s.round, duel: s.index })
        if (next >= total) setPlaying(false)
        return next
      })
    }, 1100)
    return () => clearInterval(timer.current)
  }, [playing, match, total])

  useEffect(() => {
    setCursor(0)
    setSel({ round: 1, duel: 0 })
    setPlaying(total > 0)
  }, [c.id, total])

  const startReplay = () => {
    if (playing) { setPlaying(false); setCursor(total); return }
    setCursor(0); setSel({ round: 1, duel: 0 }); setPlaying(true)
  }

  const replaying = playing || cursor < total
  const at = cursor === 0 ? null : match.steps[cursor - 1]
  const life = at ? at.lifeAfter : { a: START_LIFE, b: START_LIFE }
  const wins = at ? at.winsAfter : { a: 0, b: 0 }

  // Un round è "concluso" (e mostra l'esito nella lista) quando tutti i suoi scontri sono stati rivelati
  const lastIdx = (r) => match.steps.map((s) => s.round).lastIndexOf(r)
  const roundDone = (r) => {
    const round = match.rounds[r - 1]
    return round && (round.duels.length === 0 || cursor > lastIdx(r))
  }

  const round = match.rounds[sel.round - 1]
  const duel = round?.duels[sel.duel] ?? round?.duels[0]
  const mine = round?.equipment.a
  const theirs = round?.equipment.b

  const rewards = c.result.rewards
  const head = HEAD[c.result.outcome]
  const finalView = !replaying

  const goDuel = (delta) => {
    const flat = match.steps
    const i = flat.findIndex((s) => s.round === duel.round && s.index === duel.index)
    const n = flat[i + delta]
    if (n) setSel({ round: n.round, duel: n.index })
  }

  return (
    <div className={`rp rp-${c.result.outcome}`}>
      {/* ---- Intestazione: esito, giocatori, vita ---- */}
      <section className="rp-hero">
        <div className="rp-hero-text">
          <h1>{finalView ? head.title : 'REPLAY'}</h1>
          <p>{finalView ? head.sub : `Round ${sel.round} · scontro ${sel.duel + 1} di 5`}</p>
        </div>

        <div className="rp-hero-row">
          <div className="rp-side left">
            <img className="rp-avatar me" src={user.avatar || '/img/avatar-cyborg.jpg'} alt="" />
            <div className="rp-info">
              <div className="rp-name">{user.name}</div>
              <div className={`rp-pill ${wins.a >= ROUNDS_TO_WIN ? 'gold' : ''}`}><Trophy size={16} /> {wins.a} / {ROUNDS_TO_WIN} Round</div>
              <div className="rp-life"><Heart size={22} fill="#ff4b57" color="#ff4b57" /><span><small>Vita residua</small><b>{life.a}</b></span></div>
            </div>
          </div>

          <div className="rp-vs">VS</div>

          <div className="rp-side right">
            <div className="rp-info">
              <div className="rp-name">{c.opponent.name}</div>
              <div className={`rp-pill ${wins.b >= ROUNDS_TO_WIN ? 'gold' : 'dim'}`}><Trophy size={16} /> {wins.b} / {ROUNDS_TO_WIN} Round</div>
              <div className="rp-life"><span><small>Vita residua</small><b>{life.b}</b></span><Heart size={22} fill="#3d9bff" color="#3d9bff" /></div>
            </div>
            <img className="rp-avatar foe" src={c.opponent.avatar} alt="" />
          </div>
        </div>

        <button className="rp-home" onClick={onHome}><Home size={16} /> Torna alla Home</button>
      </section>

      {/* ---- Dettagli della sfida ---- */}
      <section className="rp-details">
        <header className="rp-details-head">
          <h2><Swords size={22} /> Dettagli della Sfida</h2>
          <div className="rp-head-actions">
            <button className="rp-link" onClick={onBack}><ChevronLeft size={15} /> Tutte le sfide</button>
            <button className="rp-replay" onClick={startReplay}>{playing ? <><Square size={14} /> Ferma replay</> : <><Play size={14} /> Replay Partita</>}</button>
          </div>
        </header>

        <div className="rp-body">
          <div className="rp-duel">
            <div className="rp-duel-titles">
              <span className="t-left">Il tuo mazzo</span>
              <span className="t-mid">Round {sel.round}</span>
              <span className="t-right">Mazzo avversario</span>
            </div>

            {duel ? (
              <>
                <div className="rp-duel-main">
                  <BattleCard stats={duel.a} side="me" />
                  <div className="rp-mid">
                    <Swords size={46} className="rp-swords" />
                    <span className={`rp-result ${CLS[duel.winner]}`}>{WORD[duel.winner]}</span>
                    <b className="rp-dmg">
                      {duel.winner === 'a' ? `-${duel.dmgToB} PV` : duel.winner === 'b' ? `-${duel.dmgToA} PV` : '0 PV'}
                    </b>
                    <small className="rp-dmg-sub">Tu −{duel.dmgToA} · Avv. −{duel.dmgToB}</small>
                    <ArrowRight size={22} className="rp-arrow" />
                  </div>
                  <BattleCard stats={duel.b} side="foe" />
                </div>

                <div className="rp-nav">
                  <button onClick={() => goDuel(-1)} aria-label="Scontro precedente"><ChevronLeft size={16} /></button>
                  {round.duels.map((d, i) => {
                    const shown = !replaying || match.steps.indexOf(d) < cursor // durante il replay niente spoiler
                    return (
                      <button key={i} disabled={!shown} className={`${i === duel.index ? 'on' : ''} ${shown ? CLS[d.winner] : ''}`} onClick={() => setSel({ round: sel.round, duel: i })} aria-label={`Scontro ${i + 1}`}>{i + 1}</button>
                    )
                  })}
                  <button onClick={() => goDuel(1)} aria-label="Scontro successivo"><ChevronRight size={16} /></button>
                </div>

                <div className="rp-equip">
                  <div><Zap size={14} /> <b>{mine ? mine.name : 'Nessun equipaggiamento'}</b>{mine && <small>{effectOf(mine)?.label}</small>}</div>
                  <div className="r"><Zap size={14} /> <b>{theirs ? theirs.name : 'Nessun equipaggiamento'}</b>{theirs && <small>{effectOf(theirs)?.label}</small>}</div>
                </div>
              </>
            ) : (
              <p className="rp-noduel">Round deciso dagli effetti a inizio round: nessuno scontro.</p>
            )}
          </div>

          <ol className="rp-rounds">
            {Array.from({ length: ROUNDS }, (_, i) => i + 1).map((r) => {
              const done = roundDone(r)
              const res = match.rounds[r - 1]
              const key = done ? res.winner : null
              return (
                <li key={r}>
                  <button className={`${sel.round === r ? 'on' : ''}`} disabled={!res || (replaying && !at) || (replaying && r > (at?.round ?? 1))} onClick={() => setSel({ round: r, duel: 0 })}>
                    <i className={`dot ${key ? CLS[key] : ''}`} />
                    <span>Round {r}</span>
                    <em className={key ? CLS[key] : 'none'}>{key ? WORD[key] : '-'}</em>
                  </button>
                </li>
              )
            })}
          </ol>
        </div>

        <footer className="rp-rewards">
          <div><Star size={30} /><span><small>Punti ottenuti</small><b>+{rewards.points}</b></span></div>
          <div><Trophy size={30} /><span><small>Ricompensa</small><b>+{rewards.credits} crediti</b></span></div>
          <div><Flag size={30} /><span><small>Evento</small><b>Sfida giocatore · {modeLabel(c.mode)}</b></span></div>
        </footer>
      </section>
    </div>
  )
}
