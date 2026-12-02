// Paths are relative to the API base, which already includes /api.
export const ENDPOINTS = {
  auth: {
    csrfTokens: '/auth/csrf-tokens', signin: '/auth/signin', login: '/auth/login',
    me: '/auth/user/me', renewal: '/auth/session-renewals', logout: '/auth/logout',
    account: (id) => `/auth/users/${encodeURIComponent(id)}`,
  },
  decks: '/users/me/decks',
  deck: (id) => `/decks/${encodeURIComponent(id)}`,
  publicProfile: (id) => `/users/${encodeURIComponent(id)}`,
  pve: (stageId) => `/battle/pve/${encodeURIComponent(stageId)}`,
  profile: '/users/me',
  cards: '/cards',
  collection: '/users/me/collections',
  packs: '/packs',
  packInventory: '/users/me/inventory',
  ownedPacks: '/users/me/inventory/packs',
  packPurchases: '/users/me/pack-purchases',
  packOpenings: '/users/me/pack-openings',
}
