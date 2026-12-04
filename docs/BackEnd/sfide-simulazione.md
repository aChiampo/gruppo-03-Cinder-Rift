# Sfide e simulazione

ID: F07 · Perimetro: confermato; specifica in approfondimento.
Implementazione: PvE applicativo e client React disponibili; API backend Ranked e Sfide Amichevoli PvP disponibili; punti ranking Ranked implementati in `PvpQueueService`; interfaccia React PvP e endpoint leaderboard non implementati. Responsabile: DA DEFINIRE (Software Developer).
Ultimo aggiornamento significativo: **2026-12-02**, aggiunta assegnazione/detrazione punti ranking per le partite `RANKED` (migrazione V19).
Il regolamento Versione 2.1 resta una proposta per il prototipo e il bilanciamento; le regole definitive devono essere confermate.
Decisione F06 del **2026-11-30**: le copie prenotate restano giocabili; il controllo usa il possesso senza sottrarre hold o scambiabilità. Il guard catalogo comune protegge la preparazione breve PvE. [Protocollo comune](Database/database-schema-v1.1.md#protocollo-transazionale-comune) · [Contratto F06](scambi-mercato.md#operazioni-esterne-e-invalidazione-forzata).

## Architettura e responsabilità

Il flusso PvP separa calcolo e orchestrazione:

1. `game_engine` espone `POST /api/battle/pvp`: riceve i due partecipanti e gli snapshot dei mazzi, esegue il calcolo e restituisce l'esito e il log. È stateless e non accede al database applicativo, non autentica gli utenti e non persiste la partita.
2. `springboot_app/app` autentica l'utente, ricava la sua identità dal Bearer JWT, verifica amicizia e proprietà del mazzo, valida e fotografa i mazzi tramite `BattleSnapshotService`, orchestra la coda o la sfida, protegge le operazioni concorrenti con `PostgresBattleGuard` e registra il risultato in PostgreSQL.
3. La chiamata HTTP al motore avviene fuori dalla transazione DB. Dopo il report valido, Ranked salva storico, premi, accrediti e stato `MATCHED` nella stessa transazione; PvE salva storico, premio e accredito in una transazione successiva e restituisce il risultato solo dopo il commit.

`BattleEngineClient.executePvp` invia al motore `Content-Type`, `Accept` e `X-Battle-Deadline`; non inoltra il JWT dell'utente e non invia un token di servizio. Il controller PvP del motore non richiede autenticazione. Compose colloca applicazione e motore sulla rete interna, ma pubblica anche la porta del motore su loopback per debug: la rete non equivale a un'autenticazione del servizio. **Un token interno tra app e motore non è implementato**; va trattato come limite di sicurezza, non come requisito già soddisfatto. Il motore usa `X-Battle-Deadline` per la deadline cooperativa (8 secondi nel flusso applicativo).

Gli endpoint `/api/pvp/**` e `/api/battles/history` richiedono un Bearer JWT valido e i ruoli `USER` o `ADMIN`. Il backend autorizza l'accesso alle proprie risorse; non presume una gerarchia tra i ruoli. Non sono implementati WebSocket o SSE.

## Endpoint PvP stateless del motore

`POST /api/battle/pvp` accetta una richiesta interna con i quattro oggetti non null `playerA`, `deckA`, `playerB`, `deckB` e il campo stringa `mode`. `playerA` e `playerB` hanno i campi stringa `userId`, `username` e `displayName`; `deckA` e `deckB` contengono `entries`, un array di carte dello snapshot. Ogni voce ha i campi `cardId`, `artworkId`, `destination`, `name`, `faction`, `energyCost`, `powerPoints`, `baseAtk`, `initialDef` ed `effects`; gli elementi `effects` hanno `effectId`, `code` e `parameters`. Gli ID e i valori numerici sono forniti come interi, i campi stringa come stringhe e `parameters` come JSON. Il motore usa i dati ricevuti e non effettua lookup nel database. `mode` ammette `RANKED` o `FRIENDLY` (normalizzato con trim e maiuscole); se assente o nullo il default è `RANKED`. Gli ID dei due giocatori non possono coincidere quando sono presenti.

In caso di successo il motore restituisce `200` e `mode`, `outcome` (`PLAYER_A_WIN`, `PLAYER_B_WIN` o `DRAW`), `winnerUserId`, `winnerUsername` e `battleLog`. Il controller non applica autenticazione Spring Security. Gli errori verificati dal contratto del motore comprendono `400` per richiesta/deadline non valide, `422` per dati di battaglia non validi e `504` per deadline esaurita; l'applicazione tratta una risposta non valida come errore d'integrazione.

## Coda Ranked

Il polling REST è il meccanismo di consultazione: l'intervallo tra le richieste non è fissato dal backend.

| Metodo e percorso | Richiesta | Esito |
| --- | --- | --- |
| `POST /api/pvp/queue` | `{"deckId": 17}` | `202` e ticket `WAITING` se accodato; `200` e ticket `MATCHED` con report se il match è completato nella stessa richiesta. |
| `GET /api/pvp/queue/{ticketId}` | Nessun body | `200` con stato del ticket; solo il proprietario può leggerlo. |
| `DELETE /api/pvp/queue/{ticketId}` | Nessun body | `200` con stato `CANCELLED`, se il ticket è ancora `WAITING`. |

Il body di risposta è `{ "ticketId", "status", "battle" }`; `battle` è omesso quando non esiste ancora un report. Gli stati esposti sono `WAITING`, `MATCHED` e `CANCELLED`. Lo stato persistito `MATCHING` è restituito come `WAITING`.

I body pubblici sono oggetti JSON rigorosi: la coda accetta solo `deckId`, la creazione sfida solo `opponentUserId` e `deckId`, l'accettazione solo `deckId`. Gli ID devono essere interi JSON positivi nel range `int`; campi mancanti, extra, nulli, stringhe o valori non integrali producono `400`.

La selezione del ticket avversario usa una transazione breve e `FOR UPDATE ... SKIP LOCKED`; un indice univoco parziale ammette un solo ticket attivo (`WAITING` o `MATCHING`) per utente. Validazione e snapshot usano `BattleSnapshotService`; il motore viene invocato fuori dalla transazione. Una risposta valida aggiorna atomicamente i punti ranking dei partecipanti (vedi sotto), crea lo storico `RANKED` con `rankingDelta = 0` e i due delta effettivi (`playerARankingDelta`, `playerBRankingDelta`), registra un premio per ciascun partecipante secondo l'esito, accredita le Scaglie e porta i ticket a `MATCHED` nello stesso commit. La risposta `battle` espone l'array opzionale `rewards` e i campi `playerARankingDelta`/`playerBRankingDelta`. Se l'esecuzione o la transazione di completamento fallisce, l'aggiornamento viene annullato, il ticket dell'avversario torna `WAITING` e quello del chiamante diventa `CANCELLED`, senza storico, delta ranking o premi.

### Punti ranking Ranked (V19)

Solo le partite `RANKED` completate in `PvpQueueService.completeMatch` modificano `users.ranking_points` (mai `FRIENDLY` o `PVE`). Nella stessa transazione di completamento, prima di `battleHistory.recordBattle(...)`:

1. Le due righe `users` vengono bloccate in ordine crescente di `userId` (`SELECT id, ranking_points FROM users WHERE id IN (...) ORDER BY id FOR UPDATE`), coerente con l'ordine usato da `BattleRewardService`/`CreditService`.
2. Vengono calcolati e salvati i nuovi punteggi su `users`:
   - Vittoria: `+350` (`actualDelta = +350`).
   - Sconfitta: `-100` con pavimento a `0` (`newPoints = Math.max(0, currentPoints - 100)`), salvando in storico il delta effettivo `actualDelta = newPoints - currentPoints` (es. da `40` a `0` salva `-40`; da `0` a `0` salva `0`).
   - Pareggio (`DRAW`): `newPoints = currentPoints`, `actualDelta = 0` per entrambi.
3. Il vincolo SQL `users_ranking_points_check` (`CHECK (ranking_points >= 0)`, aggiunto da `V19__add_ranked_points_constraints_and_history_deltas.sql`) impedisce valori negativi su `users.ranking_points`.

I due delta effettivi sono salvati nelle colonne `battle_history.player_a_ranking_delta` e `battle_history.player_b_ranking_delta`, lasciando invariata `ranking_delta` (`0`). Nessun endpoint leaderboard è implementato.

Codici rilevanti: `400` per body non valido, `401` per autenticazione assente/non valida, `403` per ticket non proprio, `404` per ticket non trovato, `409` per utente già in coda, battaglia in corso o cancellazione di ticket non più `WAITING`, `422` per mazzo non giocabile; gli errori d'integrazione/indisponibilità/timeout del motore sono restituiti dal backend come errori di servizio. Un ticket `MATCHED` non è annullabile.

## Sfide Amichevoli dirette

La creazione richiede che challenger e avversario abbiano un'amicizia accettata: nel database F13 il valore è `accepted` e il servizio espone l'elenco `friends`. La verifica usa `FriendshipService`/`FriendshipRepository`. L'auto-sfida è rifiutata. Gli snapshot dei mazzi sono prodotti dal backend e non accettati dal client.

| Metodo e percorso | Richiesta | Esito |
| --- | --- | --- |
| `POST /api/pvp/challenges` | `{"opponentUserId": 24, "deckId": 17}` | `201` con sfida `PENDING`; il target deve essere un amico con relazione accettata. |
| `GET /api/pvp/challenges` | Nessun body | `200` con `incoming` e `outgoing`, contenenti le sfide `PENDING` dell'utente. |
| `GET /api/pvp/challenges/{challengeId}` | Nessun body | `200` per uno dei due partecipanti; consente il polling e include il report quando completata. |
| `POST /api/pvp/challenges/{challengeId}/accept` | `{"deckId": 31}` | `200` con sfida `COMPLETED` e report `FRIENDLY`; solo l'opponent può accettare. |
| `POST /api/pvp/challenges/{challengeId}/decline` | Nessun body | `200`; opponent → `DECLINED`, challenger → `CANCELLED`. |

La risposta della sfida contiene `id`, `challengerId`, `challengerNickname`, `opponentId`, `opponentNickname`, `challengerDeckId`, `opponentDeckId`, `status`, `battleHistoryId`, `createdAt`, `respondedAt` e, quando disponibile, `battle`. Le proprietà nullable assenti sono omesse. La lista è `{ "incoming": [...], "outgoing": [...] }`.

Codici rilevanti: creazione `400` per payload non valido o auto-sfida, `403` se non c'è un'amicizia accettata, `404` per mazzo non disponibile e `422` per mazzo non giocabile. Le letture restituiscono `404` per ID inesistente e `403` a un non partecipante. L'accettazione restituisce `403` se chiamata da un utente diverso dall'opponent, `404` per sfida/mazzo non trovato, `409` se non è più `PENDING`, il challenger non è attivo o c'è un conflitto di battaglia, `422` per mazzo non giocabile. Il rifiuto/annullamento è limitato ai partecipanti e allo stato `PENDING` (`403`, `404` o `409` negli altri casi).

`PostgresBattleGuard` e il locking/aggiornamento condizionale del repository impediscono doppie accettazioni. Il mazzo dell'opponent viene validato e fotografato; l'app invoca `executePvp(..., "FRIENDLY")` fuori dalla transazione DB. Dopo un report valido, salva una riga `battle_history` con `rankingDelta = 0` e completa la sfida, senza invocare le policy o accreditare Scaglie. Se il motore fallisce, la sfida resta `PENDING`, così l'opponent può riprovare.

## Persistenza e storico (F08)

La migrazione V12 crea `battle_history`, `pvp_matchmaking_queue` e `pvp_challenges`; schema e azioni FK sono descritti in [Storico delle partite](storico-partite.md). Ranked, Friendly e PvE persistono le battaglie completate. Una simulazione PvE salva lo snapshot del mazzo utente e il log, con `player_b_id` e `deck_b_snapshot` null; `winner_id` è l'utente solo in caso di `VICTORY`.

`GET /api/battles/history` restituisce un array per l'utente autenticato. Il parametro facoltativo `mode` filtra per modalità (`RANKED`, `FRIENDLY`, `PVE`); il valore è ripulito dagli spazi e confrontato senza distinzione di maiuscole/minuscole. Non ci sono parametri di paginazione. L'ordine è `created_at DESC, id DESC`. Ogni elemento mantiene i campi `id`, `mode`, `playerAId`, `playerBId`, `winnerId`, `outcome`, `deckASnapshot`, `deckBSnapshot`, `battleLog`, `rankingDelta` (`0`) e `createdAt`; per la sola modalità `RANKED` include `playerARankingDelta` e `playerBRankingDelta` (omessi nel JSON per `FRIENDLY` e `PVE`); `rewards` è presente solo per record premiati e contiene `userId`, `policyCode`, `resourceType` e `amount`. Non è implementato alcun endpoint leaderboard.

## Nucleo premi F07

Decisione dell’utente del **2026-11-30**: una vittoria assegna 35 Scaglie, una sconfitta 10 e un pareggio 10 a ciascun partecipante. Sono premiate solo `RANKED_PVP` (entrambi i giocatori secondo l’esito) e `PVE` (solo l’utente); `FRIENDLY`, battaglie fallite e annullate non assegnano premi. Non è prevista un’esclusione per ruolo `ADMIN`.

`BattleRewardPolicy` separa la produzione dei `BattleRewardGrant` dal meccanismo di accredito: le policy Ranked PvP e PvE sono distinte e restituiscono, al momento, soltanto `COBALT_SHARDS`. `CreditService` incrementa `inventory.cobalt_shards` con lock pessimista e controllo di overflow; non legge né modifica gli hold F06, quindi l’accredito non consuma le Scaglie prenotate.

V15 crea `battle_rewards`, collegata a `battle_history` e `users`; la chiave univoca `(battle_history_id, user_id, resource_type)` impedisce un secondo premio della stessa risorsa per partecipante e partita. `PvpQueueService` salva report Ranked, ledger, accrediti e stato `MATCHED` nella medesima transazione. `BattleService` chiama il motore fuori transazione e, dopo un esito valido, salva una nuova riga `PVE`, ledger e accredito in un'unica transazione; ogni POST PvE completato genera un nuovo storico e un nuovo premio, senza chiave di idempotenza client. Gli errori e i timeout non persistono storico o premi.

## Regole di gioco e limiti

Il server usa la simulazione automatica; non sono previste scelte interattive durante il combattimento. La specifica del [contratto PvE](app-battaglie-api.md) e l'orchestrazione sono separate dal protocollo PvP descritto qui. Stato e decisioni della proposta di regolamento restano nelle pagine [Digital](../Digital/regolamento-base.md).

## Collegamenti

- [Interfaccia sfide](../FrontEnd/sfide-simulazione.md)
- [Storico e ledger premi](storico-partite.md)
- [Amicizie F13](amicizie.md)
- [Mazzi F05](gestione-mazzi.md)
- [API PvE](app-battaglie-api.md)
- [Indice BackEnd](README.md)
