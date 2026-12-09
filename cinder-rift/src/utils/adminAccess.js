const PREVIEW_STORAGE_KEY = 'cinder-rift-admin-preview'

function readPreviewParam() {
  if (typeof window === 'undefined') return null
  const searchParam = new URLSearchParams(window.location.search).get('adminPreview')
  if (searchParam !== null) return searchParam
  const hashQuery = window.location.hash.split('?')[1]
  return hashQuery ? new URLSearchParams(hashQuery).get('adminPreview') : null
}

/**
 * Returns true when dev-only admin preview mode (?adminPreview=1) is enabled
 * for the current browser tab session. Always false in production builds.
 */
export function isDevPreviewFlagActive() {
  if (!import.meta.env.DEV) return false
  const param = readPreviewParam()
  try {
    if (param === '1') {
      sessionStorage.setItem(PREVIEW_STORAGE_KEY, '1')
      return true
    }
    if (param === '0') {
      sessionStorage.removeItem(PREVIEW_STORAGE_KEY)
      return false
    }
    return sessionStorage.getItem(PREVIEW_STORAGE_KEY) === '1'
  } catch {
    return param === '1'
  }
}

/**
 * Checks whether the current user may view and navigate to #backoffice.
 * Real admin authorization is always enforced server-side on /api/admin/**.
 */
export function canAccessBackoffice(user) {
  if (user?.role === 'ADMIN') return true
  return isDevPreviewFlagActive()
}

/**
 * Returns true when #backoffice is accessed in dev preview mode without a real ADMIN role.
 */
export function isDevAdminPreview(user) {
  return user?.role !== 'ADMIN' && isDevPreviewFlagActive()
}
