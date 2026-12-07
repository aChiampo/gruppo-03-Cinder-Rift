# Area BackEnd

Allineamento al **2026-12-02**: il backend in `springboot_app/app/` usa Java 21, Spring Boot 4.1.2, Spring Security, JWT locali e PostgreSQL 18. Sono implementati [F01](accesso-utenti.md), [F03](acquisto-pacchetti.md) (catalogo, CRUD, inventario, apertura e acquisto), [F04](collezione-carte.md), [F05](gestione-mazzi.md), PvE/PvP F07, storico F08, amicizie F13 e scritture carte F10. V15 registra e accredita i premi Ranked/PvE: 35 Scaglie per vittoria e 10 per sconfitta o pareggio; Friendly non assegna premi e `ADMIN` non è escluso. V19 aggiunge `CHECK (ranking_points >= 0)` su `users` e `player_a_ranking_delta`/`player_b_ranking_delta` su `battle_history`: `PvpQueueService` aggiorna i punti ranking solo per partite `RANKED` (`+350` vittoria, `-100` sconfitta con pavimento `0`, `0` pareggio) nella stessa transazione di storico e Scaglie; `BattleHistoryEntry` espone `playerARankingDelta`/`playerBRankingDelta` solo per `RANKED`. Lo storico include le partite PvE; nessun endpoint leaderboard è implementato. Flyway applica **16 migrazioni**: V1–V8, V11–V16, V18 e V19. V5 contiene 90 carte CR01/CR02/CR03; V16 inizializza nove prodotti acquistabili e il mercy pesato. F06 include schema V18, quindici rotte, regolamento e cleanup account atomico. Il modello v1.1 resta parzialmente implementato; il client React PvP/storico e F03 non sono integrati.

Cleanup account F01/F13/F06 integrato il **2026-11-30** su `feature/trades`: eliminati gli annunci aperti coinvolti, anche pubblici altrui con il destinatario come rispondente e record a TTL esaurito; rilasciati gli hold di entrambi prima di trattative e annunci. Guard catalogo, scoperta delle controparti, lock utenti ordinati e rilettura dell’insieme coordinano il cleanup con il regolamento; un insieme cambiato produce rollback e `503`, senza retry. Amicizie, token e soft delete condividono il commit; storico e trasferimenti conclusi restano invariati. [Verifiche effettive, catene locali e collisione V15](../report/2026-11-30-cleanup-account-scambi.md).

Negoziazioni e regolamento F06 implementati il **2026-11-30** su `feature/trades`: START, ACCEPT e COUNTEROFFER pubblici, sostituzione integrale, accettazione e rifiuto con versione, consensi, hold e TTL originali. Regolamento dedicato nella transazione del secondo consenso: entrambe le uscite validate prima degli accrediti, hold altrui preservati, entrate al solo possesso e uscite da possesso/scambiabilità, storico univoco e chiusura atomica. Verifica limitata al parsing sintattico dei otto file Java creati o modificati; nessun test o compilazione completa eseguito, su richiesta. In questa fase precedente cleanup account F06 e frontend restavano da completare. [Dettagli e limiti](scambi-mercato.md#negoziazioni-e-regolamento-del-2026-11-30).

Annunci F06 implementati il **2026-11-30** su `feature/trades`: creazione pubblica senza trattativa o hold, creazione privata atomica verso amici accettati con prenotazioni del pubblicatore e annullamento con rilascio di entrambi i lati. Protezione catalogo estesa alle offerte originali/correnti aperte non scadute, incluse le carte soltanto richieste. Verifica limitata al parsing sintattico degli otto file Java modificati o creati; nessun test o compilazione completa eseguito, su richiesta. In questa fase precedente quattro mutazioni, regolamento, cleanup account F06 e frontend restavano da implementare. [Dettagli e limiti](scambi-mercato.md#creazione-e-annullamento-annunci-del-2026-11-30).

Query F06 implementate il **2026-11-30** su `feature/trades`: nove GET per annunci, trattative, storico, carte scambiabili e disponibilità del principal; DTO canonici, Bearer USER/ADMIN, visibilità, filtri e paginazione. Scadenze e hold verificati senza worker; nessun dato privato altrui esposto. In questa fase precedente le sei mutazioni, il lifecycle, il regolamento, il cleanup F06 e il frontend restavano da implementare; nessun seed di scambi. [Implementazione e verifica mirata](scambi-mercato.md#query-f06-del-2026-11-30).

Schema F06 implementato il **2026-11-30** su `feature/trades`: V18 crea le cinque tabelle canoniche, con migrazioni precedenti preservate e versioni intermedie non occupate da F06. Servizi, endpoint, regolamento e integrazioni cleanup/catalogo restano da implementare; le quindici rotte F06 erano allora `Planned`. Database applicativo non modificato. [Migrazione, coordinamento e limiti](scambi-mercato.md#migrazione-f06-v18).

Pianificazione precedente F06 del **2026-11-30**, su decisione dell’utente: lock minimi non attendenti, cleanup account con eliminazione degli annunci aperti coinvolti senza ripubblicazione e storico completato conservato. Riservata **V18**, nome previsto `V18__create_f06_trades_schema.sql`; file non creato o applicato. Versioni intermedie lasciate ai branch dei colleghi, da integrare prima di verificare la catena combinata. Messaggi e FrontEnd rinviati. [Contratto corrente](scambi-mercato.md).

Rinumerazione F03 del **2026-11-27**: migrazioni V13/V14; V12 riservata all’altra PR e assente da questo branch. Undici script allora presenti: V1–V8, V11 e V13–V14. [Compatibilità e ordine di integrazione](acquisto-pacchetti.md). Le verifiche precedenti descrivono la numerazione precedente.

Le note del **2026-11-27** descrivono le verifiche di ciascun branch prima dell’integrazione combinata. L’acquisto F03 riusa `DebitService` e `ReservationReader`; gli hold monetari F06 riservano Scaglie. Non sono aggiunti deduplicazione o cronologia acquisti. L’apertura è atomica, da 1 a 10 pacchetti, con filtri cumulativi, carte equiprobabili, fallback artwork Standard e mercy sull’ultimo slot. Il seed commerciale V16 è ora disponibile con nove prodotti e mercy pesato; le verifiche di quelle fasi restano storiche.

Le pagine BackEnd ospitano i contratti tecnici canonici delle funzionalità
trasversali, concordati con le altre aree. Approfondire progressivamente permessi,
stati, payload, dati, errori, transazioni, concorrenza e verifiche secondo il
[modello](../modello-funzionalita.md). Le attività BackEnd hanno branch distinti
da quelle FrontEnd, collegati allo stesso ID funzionalità e contratto.
Stato corrente nell'[indice generale](../README.md#stato-delle-funzionalità).

Dal **2026-11-16** il [motore dimostrativo](../../springboot_app/game_engine/README.md#avvio-con-docker-compose) dispone di build Docker e salute Actuator, con H2 in memoria e menu CLI disabilitato nel container. L'[API pubblica PvE](app-battaglie-api.md) e l'orchestrazione sono presenti nei sorgenti correnti, con L2 + T2, snapshot coerenti e validatore F05 condiviso. Le API Ranked e Amichevoli PvP sono orchestrate dall'applicazione e registrano i report in V12; React avvia PvE ma non ha ancora client PvP o storico. Il token interno app→motore non è implementato; i dettagli di sicurezza e il limite sono espliciti in [F07](sfide-simulazione.md). Comportamento server ed evidenze PvE sono in [App battaglie](app-battaglie.md). [Avvio comune](../../guida-avvio.md) · [Verifica storica dello stack isolato](https://github.com/aChiampo/gruppo-03-Cinder-Rift/blob/400ceeb0a81aca58d7abd6baff355f60baf2c12c/docs/report/2026-11-16-verifica-docker-compose.md).

## Base di dati v1.1

Ultimo aggiornamento significativo: **2026-12-02**, per la catena combinata con ledger V15, seed e mercy pesato V16 e scambi V18. La [specifica autonoma della base di dati v1.1](Database/database-schema-v1.1.md) è la fonte canonica di tabelle, tipi, vincoli e invarianti; [db_schema-v1.1.dbml](Database/db_schema-v1.1.dbml) ne è la rappresentazione completa in DBML. `INVENTORY` distingue Scaglie (`cobalt_shards`), Nuclei Rift (`rift_cores`) e Rotami (`scraps`), tutti interi obbligatori con default `0`. `USER_MERCY` ha PK composta e FK a utenti e pacchetti; la rarità è configurata in `packs.mercy_rarity` e il profilo opzionale in `packs.mercy_slot_pull_type`. Avanzamento, apertura e reset sono implementati secondo [F03](acquisto-pacchetti.md#mercy-sulle-aperture). Gli importi monetari degli scambi e delle prenotazioni rappresentano Scaglie; i premi battaglia sono definiti in V15 e gli altri premi generici restano da definire.

Gli ID generati sono `int` auto-incrementali; FK e chiavi associative ereditano gli interi. Carte e arti sono distinte anche nei mazzi, le prenotazioni appartengono alle trattative e ai consensi correnti, le missioni usano flag di riscossione booleani. Le regole/API ancora proposte restano da concordare. Le altre parti del modello completo restano distinte dalle tabelle e API effettivamente implementate; verifiche e limiti F03 sono nel contratto collegato sopra.

Aggiornamento del **2026-11-30**: V3 contiene lo schema completo delle carte e V5 inserisce direttamente fazioni, energia e arti definitive. V9/V10 sono rimosse. V7/V8 gestiscono gli effetti condivisi tra creature ed equipaggiamenti; gli ID sono generati dal database e V8 associa gli effetti tramite `cards.id`. V15 crea `battle_rewards`, collegata a `battle_history` e `users` con FK cascade e vincolo univoco su partita, utente e risorsa. Il soft delete account rimuove i premi del destinatario nella transazione F01. [Schema e regole premi](Database/database-schema-v1.1.md#perimetro-sql-implementato) · [Effetti nel motore](app-battaglie.md#attivazione-e-responsabilità-degli-effetti) · [Verifica storica pre-V12](../../springboot_app/app/README.md#verifica-storica-pre-v12-della-riscrittura-del-2026-11-27).

## Funzionalità

- [Riepilogo degli endpoint](GUIDA-API-FRONTEND.md) — elenco di autenticazione, profili, mazzi, PvE/PvP, storico, scambi F06 e amicizie F13, con percorso e metodo HTTP, funzione, stato (`Planned`, `BE Implemented`, `FE Implemented`), autenticazione, codici HTTP, ruoli e riferimenti canonici. Le quindici voci F06 sono `BE Implemented`; verifiche e limiti nel [report cleanup](../report/2026-11-30-cleanup-account-scambi.md).
- [F01 — Accesso utenti](accesso-utenti.md)
- [F01 — Invio mail con template Thymeleaf](invio-mail.md) — tre messaggi HTML/TEXT, configurazione e integrazione asincrona dopo commit implementate il 2026-12-06; 194 test mirati superati e JAR prodotto; prova Gmail e frontend esclusi, dettagli e limiti nel contratto.
- [F03 — Offerte e acquisto di pacchetti](acquisto-pacchetti.md) — catalogo, CRUD, [inventario e apertura differita](acquisto-pacchetti.md#Inventario%20e%20apertura%20differita%3A%20contratto%20HTTP) implementati: massimo dieci, lock non attendente, lotto atomico, validazione condivisa, estrazione e risposta diretta dopo commit. Acquisto atomico disponibile con servizi condivisi; V16 inizializza nove prodotti acquistabili, inclusi Archivio Stagionale CR03 e Frattura Instabile con mercy pesato, e quattro profili di probabilità.
- [F04 — Catalogo e collezione delle carte](collezione-carte.md) — letture separate nei package `card` e `collection`.
- [F05 — Gestione e validazione dei mazzi](gestione-mazzi.md)
- [F06 — Scambi e marketplace](scambi-mercato.md)
- [F07 — Sfide e simulazione PvE/PvP](sfide-simulazione.md) — backend Ranked/PvE/Friendly disponibile; premi e crediti integrati solo per Ranked/PvE.
- [F07 — Battaglie PvE nel backend applicativo](app-battaglie.md) — orchestrazione implementata con L2 + T2, budget 8/9/10 secondi e rilascio del guard al termine HTTP.
- [F07 — Endpoint e payload PvE per il FrontEnd](app-battaglie-api.md) — riferimento canonico del contratto pubblico implementato e usato da React.
- [F08 — Storico delle partite](storico-partite.md) — V12/API storico Ranked/Friendly/PvE, premi opzionali nell'elemento e ledger V15.
- [F10 — Gestione amministrativa](gestione-amministrativa.md)
- [F13 — Amicizie; dipendenza di F06](amicizie.md) — backend, migrazione V11 e cleanup amicizie F01 implementati il **2026-11-22** nella copia di lavoro. Frontend e F06 esclusi; [report e verifiche](../report/2026-11-22-implementazione-amicizie.md).

Aggiornamento F13/F01 del **2026-11-22**: il cleanup delle amicizie usa la stessa transazione della [cancellazione account](accesso-utenti.md#integrazione-prevista-con-f13-e-f06). Il [cleanup scambi F06](scambi-mercato.md#amicizie-e-cancellazione-degli-account) resta da implementare.

## Collegamenti

- [Applicazione backend e dipendenze](../../springboot_app/app/README.md)
- [Indice generale e stato delle funzionalità](../README.md)
- [Area Digital](../Digital/README.md)
- [Area FrontEnd](../FrontEnd/README.md)
- [Modello di documentazione](../modello-funzionalita.md)
- [Linee guida](../../Linee-Guida-e-Regole.md)
- [README del progetto](../../README.md)
