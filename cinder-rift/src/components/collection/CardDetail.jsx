import { useState } from 'react'
import { Check, Swords, Shield, Gem, Zap, Sparkles, Timer, Layers, Repeat2 } from 'lucide-react'
import Hex from '../ui/Hex.jsx'
import FactionIcon from '../ui/FactionIcon.jsx'
import CardArt from './CardArt.jsx'
import { cardColor } from './CardTile.jsx'
import { factionById, NEUTRAL } from '../../data/factions.js'
import { rarityById } from '../../models/cards.js'

function Row({ icon, label, children }) {
  return (
    <li><span className="row-label">{icon} {label}</span><b className="row-value">{children}</b></li>
  )
}

function TradableCopiesControl({ card, onSave }) {
  const [value, setValue] = useState(String(card.tradable))
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const numericValue = Number(value)
  const valid = /^\d+$/.test(value) && Number.isSafeInteger(numericValue) &&
    numericValue >= 0 && numericValue <= card.owned
  const changed = valid && numericValue !== card.tradable

  const submit = async (event) => {
    event.preventDefault()
    if (!changed || busy) return
    setBusy(true)
    setError('')
    setNotice('')
    try {
      const updated = await onSave(card, numericValue)
      setValue(String(updated.tradable))
      setNotice('Copie scambiabili aggiornate.')
    } catch (cause) {
      setError(cause?.message || 'Impossibile aggiornare le copie scambiabili.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="tradability-control" onSubmit={submit}>
      <label htmlFor={`tradable-copies-${card.id}`}>Copie da rendere scambiabili</label>
      <div className="tradability-control__actions">
        <input
          id={`tradable-copies-${card.id}`}
          type="number"
          min="0"
          max={card.owned}
          step="1"
          inputMode="numeric"
          value={value}
          disabled={busy}
          aria-describedby={`tradable-hint-${card.id}`}
          onChange={(event) => {
            setValue(event.target.value)
            setError('')
            setNotice('')
          }}
        />
        <button type="submit" className="btn-primary small" disabled={!changed || busy}>
          <Check size={16} /> {busy ? 'SALVATAGGIO…' : 'SALVA'}
        </button>
      </div>
      <small id={`tradable-hint-${card.id}`}>
        Da 0 a {card.owned}. Le copie già riservate in uno scambio non possono essere rimosse dalla disponibilità.
      </small>
      {error && <p className="tradability-control__error" role="alert">{error}</p>}
      {notice && <p className="tradability-control__notice" role="status">{notice}</p>}
    </form>
  )
}

export default function CardDetail({ card, onUpdateTradability }) {
  const color = cardColor(card)
  const rarity = rarityById[card.rarity]
  const isCreature = card.type === 'creature'
  const faction = (isCreature && factionById[card.faction]) || NEUTRAL
  const hasFaction = isCreature && Boolean(factionById[card.faction])

  return (
    <div className="detail" style={{ '--c': color }}>
      <div className="detail-card">
        <div className="detail-art">
          <CardArt card={card} />
          <span className="detail-energy"><Hex color={color} size={44} filled><b>{card.energy}</b></Hex></span>
        </div>
        <div className="detail-plate">
          <h3>{card.name}</h3>
          <span className="detail-faction" style={isCreature ? { color } : undefined}>
            {hasFaction && <FactionIcon faction={card.faction} size={18} />} {faction.singular}
          </span>
          <span className="detail-rarity" style={{ color: rarity.color }}>{rarity.label}</span>
        </div>
        {isCreature ? (
          <div className="detail-stats">
            <span><Swords size={22} color={color} /> <b>{card.attack}</b></span>
            <span><Shield size={22} /> <b>{card.defense}</b></span>
          </div>
        ) : (
          <div className="detail-stats single"><Timer size={18} /> DURATA: {card.duration.toUpperCase()}</div>
        )}
      </div>

      <h3 className="detail-title">DETTAGLI CARTA</h3>
      <ul className="detail-rows">
        <Row icon={hasFaction ? <FactionIcon faction={card.faction} size={20} /> : <Hex color={color} size={18} glow={false} />} label="Fazione">
          <span style={isCreature ? { color } : undefined}>{faction.label}</span>
        </Row>
        <Row icon={<Gem size={17} />} label="Rarità"><span style={{ color: rarity.color }}>{rarity.label}</span></Row>
        <Row icon={<Zap size={17} />} label="Costo energia">{card.energy}</Row>
        <Row icon={<Sparkles size={17} />} label="Punti potenza">{card.power}</Row>
        {card.owned !== undefined && <Row icon={<Layers size={17} />} label="Copie possedute">{card.owned}</Row>}
        {card.tradable !== undefined && <Row icon={<Repeat2 size={17} />} label="Copie scambiabili">{card.tradable}</Row>}
        {isCreature ? (
          <>
            <Row icon={<Swords size={17} />} label="Attacco">{card.attack}</Row>
            <Row icon={<Shield size={17} />} label="Difesa">{card.defense}</Row>
          </>
        ) : (
          <Row icon={<Timer size={17} />} label="Durata">{card.duration}</Row>
        )}
      </ul>

      {card.owned !== undefined && onUpdateTradability && (
        <TradableCopiesControl key={card.id} card={card} onSave={onUpdateTradability} />
      )}

      {(isCreature ? card.flavor || card.lore : card.effect || card.flavor) && (
      <blockquote className="detail-quote">
        {isCreature ? (
          <>
            <p>{card.flavor}</p>
            {card.lore && <p className="lore">{card.lore}</p>}
          </>
        ) : (
          <>
            <p className="effect">{card.effect}</p>
            <p className="lore">{card.flavor}</p>
          </>
        )}
      </blockquote>
      )}
    </div>
  )
}
