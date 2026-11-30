# Cinder-Rift — Frontend (collegato al backend Spring Boot)

Il frontend comunica con il backend del gruppo (`gruppo-03-Cinder-Rift`) tramite le stesse chiamate API del frontend di riferimento.
Non esiste più la modalità "mock": per accedere serve il backend acceso.

## Avvio con Docker (consigliato, come da `guida-avvio.md` del repository)
1. Nel repository `gruppo-03-Cinder-Rift` sostituisci la cartella `cinder-rift/` con questa.
2. Dalla radice del repository: `docker compose --file compose.yaml up --build --wait`
3. Apri **http://localhost:8082**

## Avvio in sviluppo (frontend da solo)
1. Avvia backend e database con Docker (come sopra) oppure Spring Boot su `http://localhost:8081`.
2. In questa cartella: `npm install` e poi `npm run dev` → **http://localhost:5173**
   Vite inoltra `/api` al backend (`API_PROXY_TARGET`, di default `http://localhost:8081`, vedi `.env`).

## Accesso
Account di prova del backend: **test@email.com** / **Megapassword1** (30 carte nella collezione).
Oppure registrane uno nuovo dalla schermata di accesso.

## Chiamate API usate (prefisso `/api`)
| Funzione | Chiamata | Dove |
|---|---|---|
| Token CSRF | `GET /auth/csrf-tokens` | prima di ogni scrittura di autenticazione |
| Registrazione | `POST /auth/signin` | Login → "Registrati" |
| Accesso | `POST /auth/login` | Login |
| Ripristino sessione | `POST /auth/session-renewals` | ricarica pagina / token scaduto |
| Utente corrente | `GET /auth/user/me` | sessione |
| Uscita | `POST /auth/logout` | icona logout |
| Modifica profilo | `PATCH /users/me` | Profilo / Impostazioni |
| Collezione | `GET /users/me/collections` | Collezione, Deck builder |
| Catalogo | `GET /cards` | Collezione → "Vai al catalogo" |
| Mazzi | `GET`/`POST /users/me/decks`, `GET`/`PUT`/`DELETE /decks/{id}` | Home, Deck |
| Battaglia PvE | `POST /battle/pve/{stageId}` | Home → Campagna |

Il token di accesso (JWT) resta solo in memoria; il rinnovo usa il cookie HttpOnly del backend.
I file dei servizi sono in `src/services/` (endpoint in `endpoints.js`).

## Parti ancora locali (nessuna API nel backend)
- **Gioca** (sfide tra giocatori, storico, resoconti) e le novità/ultima sfida della Home usano dati simulati nel browser.
- **Negozio** è un segnaposto.
- Il saldo crediti dell'header parte da 0: il backend non lo restituisce nell'utente.

## File obsoleti
`server/` (mock del vecchio contratto), `src/mocks/` e `docs/API-COLLEZIONE.md` non sono più usati dall'applicazione.
