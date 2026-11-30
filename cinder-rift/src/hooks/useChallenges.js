import { useSyncExternalStore } from 'react'
import { getState, subscribe } from '../services/challengeStore.js'

/** Stato condiviso delle sfide: si aggiorna in Home, nella pagina Gioca e nell'intestazione. */
export const useChallenges = () => useSyncExternalStore(subscribe, getState)
