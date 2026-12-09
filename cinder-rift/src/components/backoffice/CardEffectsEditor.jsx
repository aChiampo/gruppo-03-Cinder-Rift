import { ArrowDown, ArrowUp, Plus, Trash2 } from 'lucide-react'

function isFactionParameter(spec) {
  const type = String(spec.type || '').toLowerCase()
  return spec.name === 'factions' || type.includes('faction')
}

function isNumericParameter(spec) {
  const type = String(spec.type || '').toLowerCase()
  return type.includes('int') || type.includes('number') || type.includes('decimal')
}

function updateEntry(entries, index, update) {
  return entries.map((entry, entryIndex) => (entryIndex === index ? update(entry) : entry))
}

export function buildCardEffectsPayload(entries, definitions, factions) {
  const factionCodes = new Set(factions.map((faction) => faction.code))

  return entries.map((entry, index) => {
    const definition = definitions.find((effect) => Number(effect.id) === Number(entry.effectId))
    if (!definition) {
      throw new Error(`L’effetto #${entry.effectId} non è disponibile. Rimuovilo o seleziona un altro effetto.`)
    }

    const parameters = {}
    for (const spec of definition.parameterSpecs || []) {
      const value = entry.parameters?.[spec.name]
      const isRequired = Boolean(spec.required)

      if (isFactionParameter(spec)) {
        const selected = Array.isArray(value) ? value.filter(Boolean) : []
        if (isRequired && selected.length === 0) {
          throw new Error(`Seleziona almeno una fazione per l’effetto ${definition.code}.`)
        }
        if (selected.some((code) => !factionCodes.has(code))) {
          throw new Error(`L’effetto ${definition.code} contiene una fazione non valida.`)
        }
        if (selected.length > 0) parameters[spec.name] = [...new Set(selected)]
        continue
      }

      if (isNumericParameter(spec)) {
        if (value === '' || value === null || value === undefined) {
          if (isRequired) throw new Error(`Il parametro ${spec.name} è obbligatorio per l’effetto ${definition.code}.`)
          continue
        }
        const number = Number(value)
        const type = String(spec.type || '').toLowerCase()
        if (!Number.isFinite(number) || (type.includes('int') && !Number.isInteger(number))) {
          throw new Error(`Il parametro ${spec.name} deve essere ${type.includes('int') ? 'un intero' : 'un numero'} valido.`)
        }
        parameters[spec.name] = number
        continue
      }

      if (value === '' || value === null || value === undefined) {
        if (isRequired) throw new Error(`Il parametro ${spec.name} è obbligatorio per l’effetto ${definition.code}.`)
        continue
      }
      parameters[spec.name] = value
    }

    return {
      effectId: Number(entry.effectId),
      parameters,
      executionOrder: index + 1,
    }
  })
}

export default function CardEffectsEditor({ effects, entries, factions, onChange }) {
  const selectedIds = new Set(entries.map((entry) => Number(entry.effectId)))
  const availableEffects = effects.filter((effect) => !selectedIds.has(Number(effect.id)))

  const addEffect = (event) => {
    const effectId = Number(event.target.value)
    if (!effectId) return
    onChange([...entries, { effectId, parameters: {} }])
    event.target.value = ''
  }

  const setEffect = (index, effectId) => {
    onChange(updateEntry(entries, index, (entry) => ({ ...entry, effectId: Number(effectId), parameters: {} })))
  }

  const setParameter = (index, name, value) => {
    onChange(updateEntry(entries, index, (entry) => ({
      ...entry,
      parameters: { ...entry.parameters, [name]: value },
    })))
  }

  const moveEntry = (index, direction) => {
    const targetIndex = index + direction
    if (targetIndex < 0 || targetIndex >= entries.length) return
    const next = [...entries]
    const current = next[index]
    next[index] = next[targetIndex]
    next[targetIndex] = current
    onChange(next)
  }

  return (
    <div className="bo-effects-editor">
      <label className="bo-effect-add bo-field">
        Aggiungi effetto
        <select value="" onChange={addEffect} disabled={availableEffects.length === 0}>
          <option value="">
            {availableEffects.length > 0 ? 'Seleziona dal catalogo…' : 'Nessun altro effetto disponibile'}
          </option>
          {availableEffects.map((effect) => (
            <option key={effect.id} value={effect.id}>
              {effect.code} · {effect.description}
            </option>
          ))}
        </select>
      </label>

      {entries.length === 0 ? (
        <p className="bo-empty-inline">Nessun effetto associato alla carta.</p>
      ) : (
        <div className="bo-effect-list">
          {entries.map((entry, index) => {
            const definition = effects.find((effect) => Number(effect.id) === Number(entry.effectId))
            return (
              <article key={`${entry.effectId}-${index}`} className="bo-effect-item">
                <div className="bo-effect-item-head">
                  <div>
                    <strong>{definition?.code || `Effetto #${entry.effectId}`}</strong>
                    <p>{definition?.description || 'Effetto non disponibile nel catalogo.'}</p>
                    <small>Ordine di esecuzione: {index + 1}</small>
                  </div>
                  <div className="bo-effect-item-actions">
                    <button
                      type="button"
                      className="btn-outline bo-btn-sm"
                      disabled={index === 0}
                      onClick={() => moveEntry(index, -1)}
                      aria-label={`Sposta effetto ${index + 1} in alto`}
                    >
                      <ArrowUp size={15} />
                    </button>
                    <button
                      type="button"
                      className="btn-outline bo-btn-sm"
                      disabled={index === entries.length - 1}
                      onClick={() => moveEntry(index, 1)}
                      aria-label={`Sposta effetto ${index + 1} in basso`}
                    >
                      <ArrowDown size={15} />
                    </button>
                    <button
                      type="button"
                      className="bo-btn-danger-outline bo-btn-sm"
                      onClick={() => onChange(entries.filter((_, entryIndex) => entryIndex !== index))}
                      aria-label={`Rimuovi effetto ${definition?.code || entry.effectId}`}
                    >
                      <Trash2 size={15} />
                    </button>
                  </div>
                </div>

                {definition?.parameterSpecs?.length > 0 && (
                  <div className="bo-effect-parameters">
                    {definition.parameterSpecs.map((spec) => {
                      const value = entry.parameters?.[spec.name]
                      const id = `bo-effect-${index}-${spec.name}`
                      return (
                        <div className="bo-field" key={spec.name}>
                          <label htmlFor={id}>
                            {spec.name}{spec.required ? ' *' : ''}
                            {spec.description && <small>{spec.description}</small>}
                          </label>
                          {isFactionParameter(spec) ? (
                            <div className="bo-effect-factions">
                              {factions.map((faction) => (
                                <label
                                  key={faction.code}
                                  className={`bo-check-pill ${Array.isArray(value) && value.includes(faction.code) ? 'checked' : ''}`}
                                >
                                  <input
                                    id={`${id}-${faction.id}`}
                                    type="checkbox"
                                    checked={Array.isArray(value) && value.includes(faction.code)}
                                    onChange={(event) => {
                                      const current = Array.isArray(value) ? value : []
                                      const next = event.target.checked
                                        ? [...current, faction.code]
                                        : current.filter((code) => code !== faction.code)
                                      setParameter(index, spec.name, next)
                                    }}
                                  />
                                  <span>{faction.name}</span>
                                  <small>{faction.code}</small>
                                </label>
                              ))}
                              {factions.length === 0 && <span className="bo-empty-inline">Nessuna fazione attiva disponibile.</span>}
                            </div>
                          ) : (
                            <input
                              id={id}
                              type={isNumericParameter(spec) ? 'number' : 'text'}
                              step={String(spec.type || '').toLowerCase().includes('int') ? '1' : 'any'}
                              value={value ?? ''}
                              required={Boolean(spec.required)}
                              onChange={(event) => setParameter(index, spec.name, event.target.value)}
                            />
                          )}
                        </div>
                      )
                    })}
                  </div>
                )}
              </article>
            )
          })}
        </div>
      )}
    </div>
  )
}
