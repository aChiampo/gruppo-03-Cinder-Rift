export function canAccessBackoffice(user) {
  return user?.role === 'ADMIN'
}
