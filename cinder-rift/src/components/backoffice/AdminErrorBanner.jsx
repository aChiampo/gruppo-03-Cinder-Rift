import { AlertTriangle } from 'lucide-react'
import { formatAdminError } from '../../services/adminService.js'

export default function AdminErrorBanner({ error, onDismiss }) {
  if (!error) return null
  const formatted = formatAdminError(error)
  const violations = Array.isArray(error?.data?.violations) ? error.data.violations : []
  const errors = Array.isArray(error?.data?.errors)
    ? error.data.errors.map((item) => (typeof item === 'string' ? item : item?.message || item?.defaultMessage)).filter(Boolean)
    : []
  const details = [...violations, ...errors]

  return (
    <div className="bo-error-banner" role="alert">
      <AlertTriangle size={20} className="bo-error-icon" />
      <div className="bo-error-content">
        <strong>{formatted.title}</strong>
        {formatted.detail && <p>{formatted.detail}</p>}
        {details.length > 0 && (
          <ul>
            {details.map((item, idx) => (
              <li key={`${idx}-${item}`}>{item}</li>
            ))}
          </ul>
        )}
      </div>
      {onDismiss && (
        <button type="button" className="bo-error-close" onClick={onDismiss} aria-label="Chiudi messaggio di errore">
          ×
        </button>
      )}
    </div>
  )
}
