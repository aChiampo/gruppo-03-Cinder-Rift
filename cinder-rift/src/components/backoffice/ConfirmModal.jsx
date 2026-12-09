import { useEffect } from 'react'
import { AlertTriangle, X } from 'lucide-react'
import AdminErrorBanner from './AdminErrorBanner.jsx'

export default function ConfirmModal({
  title,
  message,
  warning,
  confirmLabel = 'CONFERMA',
  cancelLabel = 'ANNULLA',
  danger = true,
  busy = false,
  error = null,
  onConfirm,
  onCancel,
}) {
  useEffect(() => {
    const onKeyDown = (event) => {
      if (event.key === 'Escape' && !busy) onCancel()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [busy, onCancel])

  return (
    <div
      className="bo-overlay"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget && !busy) onCancel()
      }}
    >
      <div className="bo-modal bo-confirm-modal" role="dialog" aria-modal="true" aria-labelledby="bo-confirm-title">
        <div className="bo-modal-head">
          <h2 id="bo-confirm-title">
            <AlertTriangle size={22} className={danger ? 'bo-icon-danger' : 'bo-icon-warn'} />
            {title}
          </h2>
          <button type="button" className="bo-close-btn" disabled={busy} onClick={onCancel} aria-label="Chiudi">
            <X size={20} />
          </button>
        </div>

        <div className="bo-confirm-body">
          <p>{message}</p>
          {warning && <div className={`bo-notice ${danger ? 'bo-notice-danger' : 'bo-notice-warn'}`}>{warning}</div>}
          <AdminErrorBanner error={error} />
        </div>

        <div className="bo-modal-foot">
          <button type="button" className="btn-outline" disabled={busy} onClick={onCancel}>
            {cancelLabel}
          </button>
          <button
            type="button"
            className={danger ? 'bo-btn-danger' : 'btn-primary'}
            disabled={busy}
            onClick={onConfirm}
          >
            {busy ? 'Operazione in corso…' : confirmLabel}
          </button>
        </div>
      </div>
    </div>
  )
}
