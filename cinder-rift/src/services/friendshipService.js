import { apiFetch } from './api.js'
import { ENDPOINTS } from './endpoints.js'

export const sendFriendRequest = (recipientId, token) => apiFetch(
  ENDPOINTS.friendRequests,
  { method: 'POST', body: { recipientId }, token },
)

export const listFriendRequests = (direction, token, signal) => apiFetch(
  `${ENDPOINTS.incomingFriendRequests}?direction=${encodeURIComponent(direction)}`,
  { token, signal },
)

export const acceptFriendRequest = (otherUserId, token) => apiFetch(
  ENDPOINTS.friendRequest(otherUserId),
  { method: 'PATCH', body: { status: 'accepted' }, token },
)

export const deleteFriendRequest = (otherUserId, token) => apiFetch(
  ENDPOINTS.friendRequest(otherUserId),
  { method: 'DELETE', token },
)

export const listFriends = (token, signal) => apiFetch(
  ENDPOINTS.friends,
  { token, signal },
)

export const deleteFriend = (otherUserId, token) => apiFetch(
  ENDPOINTS.friend(otherUserId),
  { method: 'DELETE', token },
)

export const getFriendship = (otherUserId, token, signal) => apiFetch(
  ENDPOINTS.friendship(otherUserId),
  { token, signal },
)
