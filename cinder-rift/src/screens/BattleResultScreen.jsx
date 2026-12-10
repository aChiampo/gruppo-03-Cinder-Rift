import { useEffect, useMemo, useState } from 'react'
import { ChevronLeft, ChevronRight, Flag, Heart, Home, Pause, Play, RotateCcw, ScrollText, Shield, SkipBack, SkipForward, Swords, Trophy, UserRound } from 'lucide-react'
import { useAuth } from '../context/AuthContext.jsx'
import BattleCreature from '../components/battle/BattleCreature.jsx'
import { battleLocation, battleSelection, moveBattleSelection, parseBattleReport } from '../models/battleReport.js'

const labels = { VICTORY: 'Vittoria', DEFEAT: 'Sconfitta', DRAW: 'Pareggio', UNKNOWN: 'Non riportato' }
const headlines = { VICTORY: 'VITTORIA!', DEFEAT: 'SCONFITTA', DRAW: 'PAREGGIO', UNKNOWN: 'RISULTATO NON DISPONIBILE' }
const subtitles = { VICTORY: 'Hai conquistato la vittoria nella sfida!', DEFEAT: 'La sfida si conclude a favore del tuo avversario.', DRAW: 'La sfida si conclude senza un vincitore.', UNKNOWN: 'Il resoconto non contiene un esito riconosciuto.' }
const sameSelection = (first, second) => first.roundIndex === second.roundIndex && first.frameIndex === second.frameIndex

function Participant({ name, score, hp, enemy, avatar }) {
  const [failedAvatar, setFailedAvatar] = useState(null)
  return <div className={`rp-side ${enemy ? 'right' : 'left'}`}>
    {enemy && <div className="rp-info"><div className="rp-name">{name}</div>
      <div className={`rp-pill ${score === null ? 'dim' : ''}`}><Trophy size={16} /> {score ?? '—'} Round</div>
      <div className="rp-life"><span><small>Ultimi PV riportati</small><b>{hp ?? '—'}</b></span><Heart size={22} fill="#3d9bff" color="#3d9bff" /></div>
    </div>}
    <div className={`rp-avatar ${enemy ? 'foe' : 'me'}`} aria-hidden="true">{avatar && failedAvatar !== avatar
      ? <img src={avatar} alt="" onError={() => setFailedAvatar(avatar)} />
      : enemy ? <Swords strokeWidth={1} /> : <UserRound strokeWidth={1} />}</div>
    {!enemy && <div className="rp-info"><div className="rp-name">{name}</div>
      <div className={`rp-pill ${score === null ? 'dim' : ''}`}><Trophy size={16} /> {score ?? '—'} Round</div>
      <div className="rp-life"><Heart size={22} fill="#ff4b57" color="#ff4b57" /><span><small>Ultimi PV riportati</small><b>{hp ?? '—'}</b></span></div>
    </div>}
  </div>
}

export default function BattleResultScreen({ result, go }) {
  if (!result) return <main className="page-stack"><section className="panel request-state">
    <ScrollText size={36} /><h1>Nessun risultato disponibile</h1><p>Il risultato resta disponibile durante questa sessione. Avvia una battaglia per consultarne il resoconto.</p>
    <button className="btn-outline" onClick={() => go('campagna')}>VAI ALLA CAMPAGNA</button>
  </section></main>
  return <BattleReport result={result} go={go} />
}

function BattleReport({ result, go }) {
  const { user } = useAuth()
  const report = useMemo(() => parseBattleReport(result), [result])
  const [selection, setSelection] = useState({ roundIndex: 0, frameIndex: 0 })
  const [playing, setPlaying] = useState(false)
  const [replayComplete, setReplayComplete] = useState(!report.exchangeCount)
  const { roundIndex, frameIndex } = selection
  const round = report.rounds[roundIndex]
  const frame = round?.frames[frameIndex]
  const previous = moveBattleSelection(report, selection, -1)
  const next = moveBattleSelection(report, selection, 1)
  const atStart = sameSelection(previous, selection)
  const atEnd = sameSelection(next, selection)
  const lastHp = report.rounds.at(-1)?.hp ?? [null, null]
  const navigate = (target, automatic = false) => {
    if (!automatic) setPlaying(false)
    setSelection(target)
    const hash = `#${battleLocation(report, target)}`
    if (automatic) window.history.replaceState(null, '', hash)
    else if (window.location.hash !== hash) window.location.hash = hash
  }
  const finishReplay = () => {
    const lastRoundIndex = report.rounds.length - 1
    if (lastRoundIndex >= 0) {
      const lastRound = report.rounds[lastRoundIndex]
      navigate({ roundIndex: lastRoundIndex, frameIndex: Math.max(0, lastRound.frames.length - 1) }, true)
    }
    setPlaying(false)
    setReplayComplete(true)
  }
  useEffect(() => {
    const change = () => { setSelection(battleSelection(report, window.location.hash)); setPlaying(false) }
    window.addEventListener('hashchange', change)
    return () => window.removeEventListener('hashchange', change)
  }, [report])
  useEffect(() => {
    if (!report.exchangeCount) {
      setReplayComplete(true)
      return
    }
    setSelection({ roundIndex: 0, frameIndex: 0 })
    setReplayComplete(false)
    setPlaying(true)
  }, [report])
  useEffect(() => {
    if (!playing) return
    if (atEnd) {
      const timer = window.setTimeout(() => {
        setPlaying(false)
        setReplayComplete(true)
      }, 2200)
      return () => window.clearTimeout(timer)
    }
    const timer = window.setTimeout(() => navigate(next, true), 2200)
    return () => window.clearTimeout(timer)
  }, [playing, roundIndex, frameIndex, report])
  useEffect(() => {
    const visibility = () => { if (document.hidden) setPlaying(false) }
    document.addEventListener('visibilitychange', visibility)
    return () => document.removeEventListener('visibilitychange', visibility)
  }, [])
  const replay = () => {
    if (playing) { setPlaying(false); return }
    if (atEnd) navigate({ roundIndex: 0, frameIndex: 0 }, true)
    setReplayComplete(false)
    setPlaying(true)
  }
  const advance = () => {
    if (atEnd && !replayComplete) finishReplay()
    else navigate(next)
  }
  const roundState = round?.outcome ?? 'UNKNOWN'
  const outcomeStyle = { VICTORY: 'win', DEFEAT: 'loss', DRAW: 'draw', UNKNOWN: 'unknown' }[result.outcome]
  return <main className={`rp rp-${outcomeStyle}`}>
    {replayComplete && <section className="rp-hero" aria-labelledby="battle-title">
      <div className="rp-hero-text"><h1 id="battle-title">{headlines[result.outcome]}</h1><p>{subtitles[result.outcome]}</p></div>
      <div className="rp-hero-row">
        <Participant name={report.names[0]} score={report.score?.[0] ?? null} hp={lastHp[0]} avatar={user?.avatar} />
        <span className="rp-vs" aria-hidden="true">VS</span>
        <Participant name={report.names[1]} score={report.score?.[1] ?? null} hp={lastHp[1]} enemy avatar={result.enemyAvatar} />
      </div>
      <button className="rp-home" onClick={() => go('home')}><Home size={16} /> Torna alla Home</button>
    </section>}

    <section className="rp-details" aria-labelledby="battle-details-title">
      <header className="rp-details-head"><h2 id="battle-details-title"><Swords size={22} /> {replayComplete ? 'Dettagli della Sfida' : 'Replay della Battaglia'}</h2>
        <button className="rp-replay" onClick={replay} disabled={!report.exchangeCount} aria-pressed={playing}>{playing ? <Pause size={14} /> : <Play size={14} />} {playing ? 'Pausa replay' : 'Replay Partita'}</button>
      </header>
      {round ? <div className="rp-body">
        <div className="rp-duel">
          <div className="rp-duel-titles"><span>Il tuo mazzo</span><span className="t-mid">Round {round.number}</span><span>Mazzo avversario</span></div>
          <div className="rp-duel-main">
            <BattleCreature creature={frame?.creatures[0]} defeated={frame?.deaths[0]} />
            <div className="rp-mid"><Swords size={46} className="rp-swords" />
              <span className={`rp-result ${roundState.toLowerCase()}`}>{labels[roundState]}</span>
              <b className="rp-dmg">{round.score ? `${round.score[0]} : ${round.score[1]}` : '—'}</b>
              <small className="rp-dmg-sub">{frame ? `Scambio ${frame.number} · ${frameIndex + 1} di ${round.frames.length}` : 'Nessuno scambio riconosciuto'}</small>
            </div>
            <BattleCreature creature={frame?.creatures[1]} defeated={frame?.deaths[1]} enemy />
          </div>
          <div className="rp-equip">{round.equipment.map((equipment, slot) => <div className={slot ? 'r' : ''} key={slot}><Shield size={14} /><b>{equipment ?? 'Non riportato'}</b></div>)}</div>
          <div className="battle-playback__buttons rp-playback">
            <button className="battle-control" aria-label="Inizio partita" disabled={atStart} onClick={() => navigate({ roundIndex: 0, frameIndex: 0 })}><SkipBack size={18} /></button>
            <button className="battle-control" aria-label="Scambio precedente" disabled={atStart} onClick={() => navigate(previous)}><ChevronLeft size={20} /></button>
            <button className="battle-control battle-control--play" aria-label={playing ? 'Pausa replay' : 'Riproduci scambi'} disabled={!report.exchangeCount} aria-pressed={playing} onClick={replay}>{playing ? <Pause size={19} /> : <Play size={19} />}</button>
            <button className="battle-control" aria-label={atEnd && !replayComplete ? 'Mostra il risultato finale' : 'Scambio successivo'} disabled={!report.exchangeCount || (atEnd && replayComplete)} onClick={advance}><ChevronRight size={20} /></button>
            <button className="battle-control" aria-label="Salta al risultato finale" disabled={!report.exchangeCount || (atEnd && replayComplete)} onClick={finishReplay}><SkipForward size={18} /></button>
          </div>
          {round.frames.length > 1 && <label className="battle-seek"><span className="sr-only">Seleziona scambio del round</span><input aria-label="Seleziona scambio del round" aria-valuetext={`Scambio ${frame.number}`} type="range" min="0" max={round.frames.length - 1} value={frameIndex} onChange={(event) => navigate({ roundIndex, frameIndex: Number(event.target.value) })} /></label>}
          <section className="battle-events" aria-label="Eventi dello scambio">
            <h3><ScrollText size={18} /> {frame ? 'Cosa è successo' : 'Resoconto del round'}</h3>
            {frame && <p className="battle-events__hint">Le statistiche mostrano l’inizio dello scambio. Eliminazioni, effetti e danni sono riportati qui sotto.</p>}
            <ol>{(frame?.lines ?? round.lines).map((line, index) => <li key={index} className={line.includes('[EFFECT]') ? 'battle-event--effect' : ''}>{line}</li>)}</ol>
            {frame && <div className="battle-events__hp">{frame.hp.map((hp, slot) => <span key={slot}><Heart size={16} /> {slot ? 'Avversario' : 'Tu'}: <b>{hp ?? '—'} PV</b></span>)}</div>}
          </section>
        </div>
        {replayComplete && <nav className="rp-rounds" aria-label="Round della battaglia">{Array.from({ length: 5 }, (_, index) => {
          const target = report.rounds.findIndex((item) => item.number === index + 1)
          const item = report.rounds[target]
          return <button key={index} className={target === roundIndex ? 'on' : ''} disabled={!item} aria-current={target === roundIndex ? 'step' : undefined} onClick={() => navigate({ roundIndex: target, frameIndex: 0 })}>
            <i className={`dot ${item?.outcome.toLowerCase() ?? ''}`} /><span>Round {index + 1}</span><em className={item?.outcome.toLowerCase() ?? 'none'}>{item ? labels[item.outcome] : '—'}</em>
          </button>
        })}</nav>}
      </div> : <div className="battle-empty"><ScrollText size={32} /><h3>Dettaglio dei round non disponibile</h3><p>Questo resoconto non contiene round riconoscibili. Puoi consultare il log completo qui sotto.</p></div>}
      {replayComplete && <footer className="rp-rewards">
        <div><Trophy size={25} /><span><small>Round nel report</small><b>{report.rounds.length}</b></span></div>
        <div><Swords size={25} /><span><small>Scambi riconosciuti</small><b>{report.exchangeCount}</b></span></div>
        <div><Flag size={25} /><span><small>Modalità</small><b>{result.stageTitle || 'Battaglia'}</b></span></div>
      </footer>}
    </section>
    {replayComplete && <details className="battle-raw"><summary><ScrollText size={19} /> Resoconto completo <span>{result.battleLog.length} voci</span></summary><ol className="battle-log">{result.battleLog.map((line, index) => <li key={index}>{line}</li>)}</ol></details>}
    {replayComplete && <div className="battle-page__footer"><p>Il risultato resta disponibile durante questa sessione. I valori non riportati sono indicati con —.</p><button className="battle-button" onClick={() => go('campagna')}><RotateCcw size={16} /> Nuova battaglia</button></div>}
  </main>
}
