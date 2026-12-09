import { AlertTriangle, Loader2, PackageOpen } from 'lucide-react'
export default function RequestState({ status, error, retry, empty, emptyMessage = 'Nessun risultato.' }) {
  if (status === 'loading') return <div className="request-state" role="status"><Loader2 className="spinner" size={26} /><p>Caricamento…</p></div>
  if (status === 'error' || error) {
    const violations = Array.isArray(error?.data?.violations)
      ? error.data.violations
      : []
    const errors = Array.isArray(error?.data?.errors)
      ? error.data.errors.map((item) => typeof item === 'string' ? item : item?.message).filter(Boolean)
      : []
    const details = [...violations, ...errors]
    return (
      <div className="request-state error" role="alert">
        <AlertTriangle size={28} />
        <p>{error?.message || 'Operazione non riuscita.'}</p>
        {error?.status > 0 && <small>HTTP {error.status}</small>}
        {details.length > 0 && <ul>{details.map((item, index) => <li key={`${index}-${item}`}>{item}</li>)}</ul>}
        {retry && <button className="btn-outline" onClick={retry}>RIPROVA</button>}
      </div>
    )
  }
  if (empty) return <div className="request-state"><PackageOpen size={28} /><p>{emptyMessage}</p></div>
  return null
}
