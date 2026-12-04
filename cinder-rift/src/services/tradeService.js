import { apiFetch } from './api.js'
import { ENDPOINTS } from './endpoints.js'

const listItems = (data) => Array.isArray(data)
  ? data
  : Array.isArray(data?.items)
    ? data.items
    : []

export const getMarketplaceAnnouncements = (token, signal) =>
  apiFetch(`${ENDPOINTS.announcements}?scope=marketplace`, { token, signal }).then(listItems)

export const getMyAnnouncements = (token, signal) =>
  apiFetch(`${ENDPOINTS.announcements}?scope=mine`, { token, signal }).then(listItems)

export const getMyNegotiations = (token, signal) =>
  apiFetch(`${ENDPOINTS.negotiations}?scope=mine`, { token, signal }).then(listItems)

export const getMyTrades = (token, signal) =>
  apiFetch(`${ENDPOINTS.trades}?scope=mine`, { token, signal }).then(listItems)

export const getTradableCards = (userId, token, signal) =>
  apiFetch(ENDPOINTS.tradableCards(userId), { token, signal }).then(listItems)
