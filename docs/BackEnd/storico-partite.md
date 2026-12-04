# Storico delle partite

ID: F08 · Perimetro: confermato; specifica tecnica backend approfondita, presentazione frontend da completare.
Implementazione: persistenza e lettura Ranked/Friendly/PvE implementate in `springboot_app/app`; Ranked aggiorna i punti ranking (V19) e Ranked/PvE collegano il ledger premi. Interfaccia storico ed endpoint leaderboard non implementati. Responsabile: DA DEFINIRE (Software Developer).
Ultimo aggiornamento significativo: **2026-12-02**, estensione V19 con `player_a_ranking_delta` e `player_b_ranking_delta` su `battle_history` e `CHECK (ranking_points >= 0)` su `users`.

## Persistenza V12

`V12__create_pvp_and_battle_history.sql` introduce tre tabelle PostgreSQL:

- `battle_history`: ID identity, modalità, partecipanti, vincitore nullable, esito, snapshot JSONB dei mazzi, log JSONB, `ranking_delta` obbligatorio con default `0` e `created_at` con default `now()`. `player_a_id` è obbligatorio e ha FK `ON DELETE CASCADE`; `player_b_id` e `winner_id` sono nullable con `ON DELETE SET NULL`. `deck_a_snapshot` e `battle_log` sono obbligatori; `deck_b_snapshot` è nullable.
- `pvp_matchmaking_queue`: ticket, utente, mazzo, snapshot JSONB, stato, riferimento facoltativo allo storico e timestamp. Gli stati ammessi dal vincolo sono `WAITING`, `MATCHING`, `MATCHED`, `CANCELLED`. Un indice univoco parziale consente un solo ticket attivo per utente tra `WAITING` e `MATCHING`. Utente e mazzo sono rimossi a cancellazione fisica; il riferimento allo storico diventa nullo.
- `pvp_challenges`: challenger, opponent, mazzo e snapshot del challenger, mazzo nullable dell'opponent, stato, riferimento facoltativo allo storico e timestamp di creazione/risposta. Il vincolo esclude l'auto-sfida; gli stati ammessi sono `PENDING`, `COMPLETED`, `DECLINED`, `CANCELLED`. Gli utenti e il mazzo challenger hanno FK `ON DELETE CASCADE`; il mazzo opponent e il riferimento allo storico usano `ON DELETE SET NULL`. Indici per partecipante, stato e data supportano le letture.

Le sfide completate, i match Ranked e le simulazioni PvE completate persistono il report; `ranking_delta` resta `0`. La migrazione `V19__add_ranked_points_constraints_and_history_deltas.sql` aggiunge `users_ranking_points_check` (`CHECK (ranking_points >= 0)`) su `users` e le colonne `player_a_ranking_delta` e `player_b_ranking_delta` (`integer NOT NULL DEFAULT 0`) su `battle_history`, valorizzate con i delta effettivi per le sole partite `RANKED` (`+350` vittoria, `-100` sconfitta con pavimento `0`, `0` pareggio). Per PvE `player_a_id` è l'utente, mentre `player_b_id` e `deck_b_snapshot` sono null; `winner_id` è valorizzato solo per `VICTORY`. Snapshot e log conservano il risultato senza dipendere dalla successiva composizione dei mazzi o dal log di sessione del client.

La cancellazione account applicativa è un soft delete: conserva la riga utente, quindi le FK della V12 non eliminano automaticamente righe PvP. Il cleanup F01/F13 elimina amicizie, non sfide o storico. Le azioni `CASCADE`/`SET NULL` descritte sopra si applicano a una cancellazione fisica, non all'endpoint di cancellazione logica.

## Ledger premi V15

`V15__create_battle_rewards.sql` crea `battle_rewards` con FK a `battle_history(id)` e `users(id)`, entrambe `ON DELETE CASCADE`, `policy_code` (`RANKED_PVP` o `PVE`), `resource_type` (`COBALT_SHARDS`), `amount` positivo e `created_at`. Il vincolo univoco su `(battle_history_id, user_id, resource_type)` impedisce duplicati per partita, partecipante e risorsa. Una cancellazione fisica pulisce il ledger tramite le FK; il soft delete F01 rimuove invece esplicitamente le righe del destinatario nella propria transazione, conservando lo storico battaglie.

Gli importi e l’ambito dei premi sono definiti nel [contratto F07](sfide-simulazione.md#nucleo-premi-f07). Le policy producono grant separati dal servizio che incrementa l’inventario. Ranked registra i due premi e accredita i partecipanti nella transazione che salva il report e porta i ticket a `MATCHED`; PvE salva un nuovo report, un premio e il credito nella stessa transazione successiva alla chiamata HTTP al motore.

## API di consultazione

`GET /api/battles/history` richiede un Bearer JWT e ruolo `USER` o `ADMIN`. Il risultato è un array JSON dei record in cui l'utente autenticato è `playerA` o `playerB`; l'identità non è selezionabile tramite parametri.

| Parametro | Comportamento |
| --- | --- |
| `mode` (facoltativo) | Filtro per modalità; gli spazi esterni sono rimossi e il confronto non distingue maiuscole/minuscole. Modalità persistite: `RANKED`, `FRIENDLY` e `PVE`. |

Non sono implementati parametri di pagina, dimensione o offset. L'ordinamento è `created_at DESC, id DESC`. Ogni elemento restituisce:

| Campo | Tipo/semantica |
| --- | --- |
| `id` | ID del record |
| `mode` | Modalità (`RANKED`, `FRIENDLY` o `PVE`) |
| `playerAId`, `playerBId` | ID partecipanti; il secondo può essere `null` dopo cancellazione fisica |
| `winnerId` | ID vincitore o `null` |
| `outcome` | Esito prodotto dal motore |
| `deckASnapshot`, `deckBSnapshot` | Snapshot JSON dei mazzi; il secondo può essere `null` |
| `battleLog` | Array di righe di log |
| `rankingDelta` | Intero, `0` (mantenuto per retrocompatibilità) |
| `playerARankingDelta`, `playerBRankingDelta` | Facoltativi (`@JsonInclude(NON_NULL)`); interi con i delta effettivi di `users.ranking_points` presenti solo per `RANKED`, omessi per `FRIENDLY` e `PVE` |
| `createdAt` | Data/ora di creazione |
| `rewards` | Facoltativo; array di `{userId, policyCode, resourceType, amount}` per ogni premio assegnato. Assente per Friendly. |

Il servizio non applica paginazione. La risposta HTTP di successo è `200`; l'autenticazione e le politiche di accesso seguono F01 e Spring Security.

## Limiti e punti aperti

- Non è implementato alcun endpoint leaderboard; `rankingDelta` resta `0` per retrocompatibilità, mentre `playerARankingDelta` e `playerBRankingDelta` espongono le variazioni effettive dei punti ranking per `RANKED`. Il ledger `battle_rewards` contiene solo i premi `COBALT_SHARDS` Ranked/PvE (non i punti ranking).
- La schermata React F08 e le chiamate client allo storico non sono implementate.
- Retention, esportazione e ulteriori filtri non sono definiti.
- Il dettaglio delle regole e del report di combattimento resta coordinato con [F07](sfide-simulazione.md) e con la [proposta Digital](../Digital/regolamento-base.md#14-resoconto-della-partita).

## Collegamenti

- [Interfaccia storico](../FrontEnd/storico-partite.md)
- [Sfide e API PvP F07](sfide-simulazione.md)
- [Schema canonico v1.1](Database/database-schema-v1.1.md)
- [Indice BackEnd](README.md)
