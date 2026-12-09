import { useId, useRef, useState } from 'react'
import { Download, Upload } from 'lucide-react'
import { importCardsCsv, validateCardImportFile } from '../../services/cardImportService.js'
import AdminErrorBanner from './AdminErrorBanner.jsx'

/** File selection and atomic CSV import within the card management tab. */
export default function CardImportPanel({ id, open, token, onImported }) {
  const inputId = useId()
  const fileInput = useRef(null)
  const submitting = useRef(false)
  const [file, setFile] = useState(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)
  const [result, setResult] = useState(null)
  const [refreshError, setRefreshError] = useState(false)

  const selectFile = (event) => {
    const selected = event.target.files?.[0]
    setError(null)
    setResult(null)
    setRefreshError(false)
    setFile(null)
    if (!selected) return
    try {
      validateCardImportFile(selected)
      setFile(selected)
    } catch (cause) {
      setError(cause)
      event.target.value = ''
    }
  }

  const submit = async (event) => {
    event.preventDefault()
    if (!file || submitting.current) return
    submitting.current = true
    setBusy(true)
    setError(null)
    setResult(null)
    setRefreshError(false)
    try {
      const imported = await importCardsCsv(file, token)
      setResult(imported)
      setFile(null)
      if (fileInput.current) fileInput.current.value = ''
      // Refresh failures must not suggest that the already committed import failed.
      try { await onImported?.(imported) } catch { setRefreshError(true) }
    } catch (cause) {
      setError(cause)
    } finally {
      submitting.current = false
      setBusy(false)
    }
  }

  return (
    <section id={id} className="panel bo-import-panel" hidden={!open} aria-label="Importazione carte da CSV">
      <form className="bo-import-form" onSubmit={submit} aria-busy={busy}>
        <p id={`${inputId}-help`}>
          Massimo 1 MiB e 1.000 carte. Scarica il modello e sostituisci le carte di esempio. Gli URL delle immagini devono essere univoci.
        </p>
        <a className="btn-outline bo-btn-sm" href={`${import.meta.env?.BASE_URL || '/'}templates/cards-import.csv`} download>
          <Download size={16} aria-hidden="true" /> Scarica modello CSV
        </a>
        <p className="bo-section-hint">
          La colonna effects è facoltativa. Il modello mostra come associare effetti esistenti alle carte.
        </p>
        <div className="bo-field">
          <label htmlFor={inputId}>File CSV delle nuove carte</label>
          <input ref={fileInput} id={inputId} type="file" accept=".csv,text/csv"
            onChange={selectFile} disabled={busy} aria-describedby={`${inputId}-help`} />
        </div>
        {file && <p className="bo-section-hint">{file.name} · {(file.size / 1024).toFixed(1)} KiB</p>}
        <p className="bo-section-hint">
          Il lotto viene salvato interamente oppure annullato. Un nuovo invio riuscito crea altre carte.
          Dopo un timeout o un errore di rete controlla il catalogo prima di riprovare.
        </p>
        <AdminErrorBanner error={error} />
        {error?.data?.record && (
          <p role="note">Record CSV: {error.data.record}{error.data.field ? ` · Campo: ${error.data.field}` : ''}.</p>
        )}
        {result && <p role="status">Importazione completata: {result.importedCount} carte create nel catalogo.</p>}
        {refreshError && <p role="alert">Carte salvate. Aggiorna il catalogo per visualizzarle.</p>}
        <button type="submit" className="btn-primary bo-btn-create" disabled={!file || busy}>
          <Upload size={17} aria-hidden="true" /> {busy ? 'IMPORTAZIONE IN CORSO…' : 'IMPORTA NUOVE CARTE'}
        </button>
      </form>
    </section>
  )
}
