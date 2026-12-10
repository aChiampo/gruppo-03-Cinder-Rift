# Applicazione backend

Aggiornamento F10/F04 del **2026-12-09**: il backend espone l'importazione atomica
di nuove carte dal backoffice. Formato, modello, endpoint, limiti e comandi di
verifica sono nel [contratto canonico CSV](../../docs/BackEnd/importazione-carte-csv.md).
Superati 89 test mirati con JDK 21.0.11/PostgreSQL 18 isolato; nessuna nuova
migrazione. Suite completa e integrazione browser non rieseguite.

La [strategia di backup e ripristino PostgreSQL](../../docs/BackEnd/Database/recovery-strategy.md)
si attiva automaticamente con Compose: job Spring alle 01:00 UTC, client nativi
PostgreSQL 18 nell'immagine, commit della build e directory host dedicata.
Fuori Compose il job è disabilitato per default. Nessuno scheduler host richiesto.

Aggiornamento F01/F04/F05/D03 del **2026-12-09**: registrazione con 500 Scaglie, tutte le 30 copie Standard non scambiabili e un `Starting Deck` fisso già giocabile da 45 punti. `StartingResourcesService` espande gruppi di cinque creature, scambia ROUND3 con ROUND5 per anticipare le creature da 2 punti, e assegna gli equipaggiamenti a EQUIPMENT; usa il validatore F05 completo nella transazione di account e prima sessione. Nessuna migrazione o accredito retroattivo. Compilazione e 23 test mirati, incluso lo scambio ROUND3/ROUND5, superati il 2026-12-09 con Java 21.0.11 e PostgreSQL 18.6 temporaneo isolato, senza fallimenti, errori o casi saltati. [Lista, atomicità e verifiche](../../docs/BackEnd/accesso-utenti.md#dotazione-iniziale-f01f04f05d03--2026-12-09).

Aggiornamento F07/D03 del **2026-12-06**: V8 aggiornata direttamente, senza nuove migrazioni, per completare tutti i quindici equipaggiamenti CR01–CR03 con sette codici e venti associazioni. Il payload generico conserva i parametri tipizzati e l'ordine degli effetti, inclusi gli array di fazioni; nessun nuovo endpoint o campo del database. Verificati **63 test backend mirati** su PostgreSQL temporaneo con build pulita, oltre a motore, replay, integrazione degli snapshot e benchmark. Una V8 differente già applicata richiede una conversione separata. [Contratto](../../docs/BackEnd/app-battaglie.md#attivazione-e-responsabilità-degli-effetti) · [Esiti e limiti](../../docs/report/2026-12-06-effetti-equipaggiamenti.md).

Aggiornamento F07/F08 del **2026-12-02**: V19 (`V19__add_ranked_points_constraints_and_history_deltas.sql`) aggiunge `users_ranking_points_check` (`CHECK (ranking_points >= 0)`) su `users` e `player_a_ranking_delta`/`player_b_ranking_delta` su `battle_history`. `PvpQueueService.completeMatch` aggiorna atomicamente `users.ranking_points` per le sole partite `RANKED` (`+350` vittoria, `-100` sconfitta con pavimento `0`, `0` pareggio) bloccando gli utenti in ordine crescente di ID nella stessa transazione di storico, `battle_rewards` e `cobalt_shards`; `BattleHistoryEntry` espone `playerARankingDelta` e `playerBRankingDelta` solo per `RANKED` (omessi per `FRIENDLY` e `PVE`), mantenendo `rankingDelta = 0` e senza endpoint leaderboard. La catena Flyway comprende **16 migrazioni**: V1–V8, V11–V16, V18 e V19. Verifica del **2026-12-02** su PostgreSQL 18.7 isolato (`cinder-pg`): **71/71 test mirati superati** (`PvpQueueDatabaseTests`, `PvpChallengeDatabaseTests`, `BattleFlowDatabaseTests`, `BattleRewardsMigrationDatabaseTests`, `RoundConfigurationMigrationDatabaseTests`, `TradeMigrationDatabaseTests`); `./mvnw test` sull'intera suite ha superato **647/649 test**, con **2 fallimenti preesistenti** (`BattleSeedMigrationDatabaseTests` e `CardEffectsMigrationDatabaseTests`, che attendono 90 righe in `collections` mentre `V6` dal commit `acde83a` inserisce solo CR01 = 30 righe).

Aggiornamento F03 del **2026-12-02**: V16 aggiunge il riferimento opzionale al profilo mercy e inizializza nove prodotti acquistabili. Frattura Instabile usa soglia 10 e SLOT_PITY_EPICA 95% EPIC / 5% LEGENDARY. **154 test mirati superati nei report finali**, con JDK 21.0.11/PostgreSQL 17.10 isolato. [Comandi, verifiche e compatibilità](../../docs/BackEnd/acquisto-pacchetti.md#verifica-del-mercy-pesato--2026-12-02). V5/V16 già applicate richiedono una migrazione incrementale separata.

Aggiornamento F03/F04/D03 del **2026-11-30**, su richiesta dell’utente: V5 consolida 90 carte, 30 per ciascuna espansione CR01/CR02/CR03, con ID generati e illustrazioni WebP individuali. I dati CR02/CR03 provengono dalle nuove cartelle sorgente; il precedente seed separato è rimosso. V6 include tutte le espansioni nella collezione dimostrativa; V8 associa gli effetti già supportati dal motore. Il precedente seed V16 dei due standard CR01/CR02 è sostituito dall’aggiornamento del 2026-12-02. Verifica del **2026-11-30** su PostgreSQL 17.10 isolato: eseguiti i dodici script SQL in ordine, confrontati i dati delle 60 nuove carte con i JSON sorgente e verificati 90 asset WebP, collezione dimostrativa di 90 carte, 13 associazioni effetto e i pool dei due pacchetti. Verificata anche un’installazione con nomi preesistenti e salti nelle sequenze. Flyway, test Java, API e PostgreSQL 18 non eseguiti.


Aggiornamento F07/F08 del **2026-11-30**: V15 e le policy premi sono collegate ai completamenti Ranked in `PvpQueueService` e PvE in `BattleService`; storico, ledger `battle_rewards` e credito sono atomici. Ranked assegna 35 Scaglie al vincitore e 10 allo sconfitto, oppure 10 a testa in caso di pareggio; PvE assegna 35/10 all’utente secondo l’esito. Friendly non assegna premi e `ADMIN` è incluso. La risposta PvE espone `shardsAwarded`, lo storico offre `rewards`; gli hold F06 restano invariati. La catena Flyway comprende **15 migrazioni**, V1–V8, V11–V16 e V18. `./mvnw test-compile` superato; la suite mirata precedente da 60 test su PvP/PvE/Friendly, credito, migrazione e cleanup account è superata su PostgreSQL 18 temporaneo isolato.

Cleanup account F01/F13/F06 integrato il **2026-11-30**: tutti gli annunci aperti coinvolti vengono eliminati dopo hold e trattative, anche per destinatari privati e rispondenti pubblici, indipendentemente dal TTL. Scoperta delle controparti e lock utenti ordinati precedono la rilettura; un insieme cambiato causa rollback e `503`, senza retry. Storico e trasferimenti conclusi preservati. **608 test applicativi superati e JAR prodotto**, inclusi 22 casi di cleanup; 51 test del motore superati separatamente. [Implementazione](../../docs/BackEnd/scambi-mercato.md#cleanup-account-del-2026-11-30) · [Comandi, regressioni e limiti delle migrazioni combinate](../../docs/report/2026-11-30-cleanup-account-scambi.md).

Negoziazioni e regolamento F06 implementati il **2026-11-30** su `feature/trades`: START, ACCEPT e COUNTEROFFER pubblici, sostituzione integrale, accettazione e rifiuto con versione, consensi, hold e TTL originali. Regolamento dedicato nella transazione del secondo consenso: entrambe le uscite validate prima degli accrediti, hold altrui preservati, entrate al solo possesso e uscite da possesso/scambiabilità, storico univoco e chiusura atomica. Verifica limitata al parsing sintattico dei otto file Java creati o modificati; nessun test o compilazione completa eseguito, su richiesta. In questa fase precedente cleanup account F06 e frontend restavano da completare. [Dettagli e limiti](../../docs/BackEnd/scambi-mercato.md#negoziazioni-e-regolamento-del-2026-11-30).

Annunci F06 implementati il **2026-11-30** su `feature/trades`: creazione pubblica senza trattativa o hold, creazione privata atomica verso amici accettati con prenotazioni del pubblicatore e annullamento con rilascio di entrambi i lati. Protezione catalogo estesa alle offerte originali/correnti aperte non scadute, incluse le carte soltanto richieste. Verifica limitata al parsing sintattico degli otto file Java modificati o creati; nessun test o compilazione completa eseguito, su richiesta. In questa fase precedente quattro mutazioni, regolamento, cleanup account F06 e frontend restavano da implementare. [Dettagli e limiti](../../docs/BackEnd/scambi-mercato.md#creazione-e-annullamento-annunci-del-2026-11-30).

Query F06 implementate il **2026-11-30** su `feature/trades`: nove GET per annunci, trattative, storico, carte scambiabili e disponibilità del principal; DTO canonici, Bearer USER/ADMIN, visibilità, filtri e paginazione. Scadenze e hold verificati senza worker; nessun dato privato altrui esposto. In questa fase precedente le sei mutazioni, il lifecycle, il regolamento, il cleanup F06 e il frontend restavano da implementare; nessun seed di scambi. [Implementazione e verifica mirata](../../docs/BackEnd/scambi-mercato.md#query-f06-del-2026-11-30).

Infrastruttura F06 implementata il **2026-11-30** su `feature/trades`: guard catalogo di transazione `(1806, 0)` non attendente, lock ordinati e validazione riutilizzabile degli hold monetari e delle carte. Coordinati i servizi esistenti; conservati il conflitto possesso `NOWAIT` F03 e snapshot `REPEATABLE READ`/guard battaglia F07. Nessuna nuova migrazione. In questa fase precedente lifecycle, endpoint, regolamento, cleanup F06 e controllo restrittivo dei riferimenti catalogo restavano da implementare; la scrittura della scambiabilità resta una dipendenza assunta. [Implementazione e verifiche](../../docs/BackEnd/scambi-mercato.md#infrastruttura-lock-e-validazioni-del-2026-11-30).

Fase schema F06 del **2026-11-30** su `feature/trades`: V18 crea le cinque tabelle canoniche, con migrazioni precedenti preservate e versioni intermedie non occupate da F06. In questa fase precedente il lifecycle e le quindici rotte F06 restavano `Planned`; infrastruttura e validazioni sono descritte nell’aggiornamento sopra. Database applicativo non modificato. [Migrazione, coordinamento e limiti](../../docs/BackEnd/scambi-mercato.md#migrazione-f06-v18).

Rinumerazione F03 del **2026-11-27**: `V13__create_f03_packs_schema.sql` e `V14__normalize_f03_slot_pull_rates.sql` sostituiscono le precedenti V12/V13. In quel branch V12 era riservata all’altra PR e non inclusa. Catena allora presente di undici script: V1–V8, V11 e V13–V14. [Compatibilità e ordine di integrazione](../../docs/BackEnd/acquisto-pacchetti.md). Le verifiche precedenti, inclusa quella dell’acquisto, descrivono la numerazione precedente.

Verifica completa aggiornata al **2026-11-30**: `./mvnw test` ha terminato con `BUILD SUCCESS`, **633 test superati** e zero fallimenti, errori o casi saltati. Eseguita con JDK 21.0.13.1 su PostgreSQL 18.7 nel database isolato temporaneo `cinder_f10_full_suite`; Flyway ha validato e applicato le 14 migrazioni V1–V8, V11–V15 e V18. Il container temporaneo è stato rimosso al termine e il database applicativo `cinder_rift` è rimasto intatto. La suite include i 13 test d’integrazione F10 carte; i test F03 pacchetti verificano visibilità per ruolo, CRUD, possesso/mercy, rimborso multiutente e rollback.
Verifica integrata pre-V15 del **2026-11-30**: `./mvnw test` ha superato **421 test backend** in 37 report, senza fallimenti, errori o casi saltati, su PostgreSQL 18.7 nel database temporaneo `cinder_rift_merge_test`. Quella suite ha verificato le 12 migrazioni allora disponibili; motore separato e frontend non rieseguiti.
Verifica Step 4 F07/F08 del **2026-11-27**, eseguita prima dell’integrazione F03: `./mvnw test` ha superato **272 test backend**, senza fallimenti, errori o casi saltati; V12 è stata applicata al database PostgreSQL di test. In Step 5, `./mvnw test` in `springboot_app/game_engine/` ha superato **59 test JUnit**. Questi esiti sono storici e non attestano la suite combinata corrente.
Storico della rinumerazione F03 del **2026-11-27**: in quel branch V12 era riservata all’altra PR, quindi la catena F03 contava 11 script (V1–V8, V11 e V13–V14). Il testo e le verifiche di quel branch restano evidenze pre-integrazione PvP.
Rinumerazione F03 del **2026-11-27**: nel branch F03, `V13__create_f03_packs_schema.sql` e `V14__normalize_f03_slot_pull_rates.sql` sostituirono le precedenti V12/V13 per riservare V12 all’altra PR. Quel branch conteneva 11 script (V1–V8, V11 e V13–V14); la successiva integrazione PvP aggiunse V12 e portò allora il totale a 12. [Compatibilità e ordine](../../docs/BackEnd/acquisto-pacchetti.md).

Verifica della rinumerazione del **2026-11-27**: **19 test mirati superati**, zero fallimenti, errori o casi saltati, con JDK 21.0.11 e PostgreSQL 18.6 in un container temporaneo isolato, senza volumi applicativi. Comando dalla cartella backend: `mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" "-Dtest=PackMigrationDatabaseTests,RoundConfigurationMigrationDatabaseTests,BattleSeedMigrationDatabaseTests,CardArtworkMigrationDatabaseTests" clean test`, con connessione e chiave JWT di prova e scheduler/Compose disabilitati come descritto sotto. Verificati installazione, sequenza esatta V1–V8/V11/V13–V14, aggiornamenti, conservazione dei dati, rollback ed esecuzione successiva senza migrazioni. Controllati 468 collegamenti relativi della documentazione e assenza di vecchi script nelle risorse compilate. Suite completa, JAR e catena combinata con la V12 dell’altra PR non verificati; database applicativo non modificato.

Acquisto F03 implementato il **2026-11-27**, su richiesta dell’utente: `POST /api/users/me/pack-purchases` addebita Scaglie disponibili e accredita pacchetti chiusi nello stesso commit. Nessuna migrazione aggiunta o modificata, deduplicazione o cronologia acquisti. [Contratto corrente](../../docs/BackEnd/acquisto-pacchetti.md#acquisto-pacchetti-contratto-http).

I servizi [DebitService](src/main/java/webapp/economy/DebitService.java) e [ReservationReader](src/main/java/webapp/economy/ReservationReader.java) sono riutilizzabili da F03 e dai futuri servizi F06. Richiedono una transazione del chiamante; il lettore richiede il lock esclusivo dell’utente già acquisito per le scritture, mentre le GET F06 usano una fotografia read-only REPEATABLE READ. Il servizio di addebito acquisisce utente e inventario e preserva gli hold monetari, confermati in Scaglie. Futuri scrittori F06 devono usare il medesimo guard utente. In assenza completa delle quattro tabelle F06 di hold/negoziazione/annuncio le prenotazioni valgono zero; storage parziale restituisce `503`, hold vivi incoerenti impediscono la spesa. Nessun errore di lettura diventa disponibilità libera. Backend di mercato, frontend e seed commerciale esclusi.

Le verifiche datate dell’apertura e dell’integrazione sotto sono precedenti all’acquisto.

## Verifica acquisto F03 del 2026-11-27

Verifica finale sulla copia di lavoro con JDK **21.0.11**, Maven Wrapper offline e PostgreSQL **18.6** in un container temporaneo dedicato, senza volumi applicativi. Completato `verify`: **412 test backend superati**, zero fallimenti, errori o casi saltati; prodotto `target/app-0.0.1-SNAPSHOT.jar`. Database applicativo non modificato; nessuna nuova migrazione. Frontend, browser, motore separato e flussi di mercato F06 non rieseguiti.

```powershell
.\mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" verify
```

Configurare le variabili di connessione e sicurezza descritte sotto su un database di prova dedicato, con entrambi gli scheduler e Docker Compose disabilitati per i test. Il database temporaneo usato per questa verifica esponeva soltanto il loopback sulla porta `55439`.

- [PackPurchaseDatabaseTests](src/test/java/webapp/pack/PackPurchaseDatabaseTests.java): **49 test**, con JWT e ruoli reali, contratto OpenAPI, input rigoroso, prezzo corrente, creazione/incremento del possesso, richieste ripetute, prezzo zero, limiti interi, rollback dopo credito, inventario mancante, risorse e mercy invariati, prenotazioni e disponibilità, hold mancanti/incoerenti, storage parziale e concorrenza con altri acquisti, scrittori di hold, aperture, PUT/DELETE amministrativi e cancellazione account.
- [ReservationReaderDatabaseTests](src/test/java/webapp/economy/ReservationReaderDatabaseTests.java): **5 test**, con cutoff esatto, hold del rispondente, overflow della somma, SQL malformato e introduzione successiva dello storage senza cache. Gli schemi e le tabelle F06 sono fixture esclusivamente di test; non sono migrazioni o inizializzazioni applicative.
- La suite completa comprende anche i **47 test API/transazionali di apertura** e i test esistenti di autenticazione, profili, amicizie, catalogo, mazzi e migrazioni.

Apertura F03 implementata il **2026-11-27**, su richiesta dell’utente: letture dell’inventario e apertura atomica di 1–10 pacchetti dello stesso tipo, filtri cumulativi, carte equiprobabili, artwork indipendente con fallback Standard e mercy sull’ultimo slot. Il servizio di validazione verifica i flussi amministrativi POST/PUT e ogni apertura. Nessuna nuova migrazione o seed commerciale; acquisto e frontend F03 restano esclusi. [Contratto e limiti](../../docs/BackEnd/acquisto-pacchetti.md).

Aggiornamento F03 del **2026-11-27**, su decisione dell’utente: V13 crea direttamente `mercy_rarity` in `packs` come FK nullable; `user_mercy` conserva soltanto utente, pacchetto e contatore. CRUD e apertura usano questo campo; la garanzia sostituisce l’ultimo slot con la rarità esatta configurata quando necessaria. Acquisto non implementato. [Contratto corrente](../../docs/BackEnd/acquisto-pacchetti.md).

Integrazione F03 con `dev` del **2026-11-27**, su richiesta dell’utente: preservati schema V3 e seed V5 ripuliti, artwork `STANDARD`, ID generati e amicizie V11. In quel branch, prima dell’integrazione PvP, pacchetti e slot erano V13/V14 e la catena contava undici script. Catalogo, CRUD, inventario e apertura disponibili; acquisto e seed commerciale rinviati. [Contratto e compatibilità](../../docs/BackEnd/acquisto-pacchetti.md).

Verifica storica del cleanup di `dev` del **2026-11-27**, prima dell’integrazione F03: **263 test backend** e **51 del motore** superati; JAR backend prodotto e catena V1–V8 e V11 verificata su PostgreSQL 18.6 isolato. [Comandi, copertura e limiti](#verifica-storica-pre-v12-della-riscrittura-del-2026-11-27). Frontend, browser e distribuzione Compose non rieseguiti.

Verifica storica del **2026-11-24**: **262 test backend**, **51 del motore** e **54 frontend** superati; build e stack Compose verificati con artwork `STANDARD` e amicizie V11. [Ambiente, controlli HTTP e limiti](../../docs/README.md).

Aggiornamento F13 del **2026-11-24**: backend richieste e amicizie, migrazione V11 e cleanup amicizie nella transazione F01 disponibili. Frontend F13 e scambi F06 restano da completare. [Verifiche storiche F13](../../docs/report/2026-11-22-implementazione-amicizie.md).

Evidenza storica dell'importazione parziale del **2026-11-22** in `dev`: **220 test applicativi** e **51 test JUnit del motore** superati; a quella data frontend e V10 immagini erano esclusi. [Ambito e limiti](../../docs/BackEnd/collezione-carte.md#verifica-dellimportazione-parziale-del-2026-11-22).

Ultimo aggiornamento significativo il **2026-12-10**: V3/V5 definiscono lo schema e le 90 carte CR01/CR02/CR03; la catena Flyway corrente include V12 PvP/storico, V13/V14 pacchetti F03, V15 premi, V16 seed commerciale e mercy pesato V18 scambi e V19 vincoli/delta ranking, per un totale di **16 migrazioni**. Endpoint e payload F05 restano invariati. Le immagini delle 30 carte CR01 sono disponibili dal 2026-11-22. Aggiornamento del **2026-11-18**, con i limiti F05 di energia per carta e potenza per destinazione approvati dall’utente nelle migrazioni V3/V4. La rinomina degli endpoint F01 e la cancellazione logica degli account risalgono al 2026-11-13. Il backend include la base del recupero password, il prefisso `/api/auth` e la pulizia programmata delle sessioni. Invio email e interfaccia di recupero sono rinviati. La configurazione iniziale del backend per F01 risale al 2026-11-11. Le dipendenze sono dichiarate nel [POM](pom.xml).

Aggiornamento del **2026-11-21**: importate le API [F04 di catalogo e collezione](../../docs/BackEnd/collezione-carte.md) e [F10 di gestione carte](../../docs/BackEnd/gestione-amministrativa.md), inclusi fixture e test database; 8 test API superati il 2026-11-21 su JDK 21.0.11/PostgreSQL 18.6 isolato; JAR prodotto. Le prove non verificano il browser o le nuove immagini Compose.

Il backend utilizza Java 21 e Spring Boot 4.1.2; il database previsto è PostgreSQL 18. Dal **2026-11-16**, Compose include i Dockerfile del [frontend React](../../cinder-rift/README.md#avvio-con-docker-compose) in `cinder-rift/` e del [motore dimostrativo](../game_engine/README.md#avvio-con-docker-compose) in `game_engine/`. Allineamento documentale ai sorgenti del **2026-12-10**: React usa F01 con cancellazione del proprio account, F03, F04 con scambiabilità, F05, F06 pubblico, F07 PvE/Ranked/Amichevoli, F08, F10 e F13. Backend e client mantengono i limiti indicati nelle rispettive pagine canoniche; trattative private e storico completo F06 restano da integrare. [Avvio e configurazione comune](../../guida-avvio.md).

Il codice corrente include profili pubblici e aggiornamento profilo F01, CRUD carte F10, CRUD pacchetti/inventario/apertura/acquisto F03, CRUD e validazione dei mazzi F05, orchestrazione PvE/PvP F07 e storico F08. V15 registra e accredita i premi Ranked/PvE; le partite Friendly restano senza premi. La catena Flyway comprende **16 migrazioni**, V1–V8, V11–V16, V18 e V19. [Contratto F05](../../docs/BackEnd/gestione-mazzi.md) · [Contratto F03](../../docs/BackEnd/acquisto-pacchetti.md) · [Contratto F10](../../docs/BackEnd/gestione-amministrativa.md) · [Contratto PvP e premi](../../docs/BackEnd/sfide-simulazione.md) · [Storico](../../docs/BackEnd/storico-partite.md).

Questo documento descrive dipendenze, configurazione e stato del backend. F01 è implementato con JWT emessi localmente e verificati da Spring Security; il [contratto F01](../../docs/BackEnd/accesso-utenti.md) riporta comportamento ed evidenze. La sola presenza di una dipendenza non attesta l’implementazione delle altre funzionalità o il funzionamento delle integrazioni.

## Dipendenze

### Gestione delle versioni

Le versioni sono gestite da Spring Boot tramite `spring-boot-starter-parent`. Fa eccezione springdoc, la cui versione è impostata esplicitamente a `3.2.0`.

Nelle tabelle seguenti, `starter-*` indica `org.springframework.boot:spring-boot-starter-*`. Lo scope predefinito di Maven è `compile`.

### Dipendenze applicative attive

| Dipendenza | Scope Maven | Scopo |
| --- | --- | --- |
| `starter-webmvc` | `compile` | API REST tramite Spring MVC e server HTTP integrato. |
| `starter-data-jpa` | `compile` | Infrastruttura di persistenza JPA e accesso JDBC transitivo. F01 usa `JdbcClient` con SQL esplicito in `AccountRepository`; non usa entità o repository JPA. |
| `org.postgresql:postgresql` | `runtime` | Driver JDBC per la connessione a PostgreSQL. |
| `starter-flyway` | `compile` | Integrazione Spring Boot per la gestione delle migrazioni versionate del database. |
| `org.flywaydb:flyway-database-postgresql` | `runtime` | Supporto specifico di Flyway per PostgreSQL. Affianca il driver JDBC senza sostituirlo. |
| `starter-security-oauth2-resource-server` | `compile` | Infrastruttura di sicurezza per la validazione dei bearer token JWT e la protezione delle risorse API. |
| `org.springdoc:springdoc-openapi-starter-webmvc-ui` | `compile` | Generazione della documentazione OpenAPI e disponibilità di Swagger UI per consultare e richiamare manualmente gli endpoint HTTP. |
| `starter-validation` | `compile` | Validazione dei campi delle richieste e degli altri dati annotati tramite Bean Validation. |
| `starter-mail` | `compile` | Supporto all'invio di email per il recupero password; implementazione rinviata, con soli commenti segnaposto nel servizio. |
| `starter-thymeleaf` | `compile` | Rendering dei futuri template email, confermato dall’utente il 2026-11-12; template e integrazione non implementati. Il frontend rimane affidato a React. |
| `starter-actuator` | `compile` | Endpoint operativi per il controllo dello stato e il monitoraggio dell'applicazione. |
| `org.springframework.boot:spring-boot-docker-compose` | `runtime` | Integrazione facoltativa per la gestione dei servizi Compose configurati nell'ambiente di sviluppo. |
| `org.projectlombok:lombok` | `compile` | Riduzione del codice ripetitivo tramite elaborazione delle annotazioni. Dichiarata con `optional=true`, con annotation processor configurato per sorgenti applicativi e test. |

Mail, Thymeleaf, Actuator, integrazione Docker Compose e Lombok rispondono a esigenze facoltative, operative o di sviluppo. I relativi flussi e configurazioni devono comunque essere implementati e verificati.

### Stato di WebSocket e Spring MVC

La dichiarazione di `starter-websocket` è attualmente commentata nel POM e non è una dipendenza applicativa attiva. Il suo impiego per notifiche in tempo reale rimane da decidere; la modalità base del gioco prevede una simulazione automatica lato server.

Il POM dichiara `starter-webmvc` direttamente per le API REST del backend.

### Dipendenze transitive

- `starter-security-oauth2-resource-server` include `starter-security`: non è necessaria una dichiarazione diretta separata.
- `starter-security-test` include `starter-test`, rendendo disponibili ai test le librerie generali di verifica, incluso JUnit Jupiter.
- Se riattivato, `starter-websocket` include `starter-webmvc`.

### Dipendenze di test

Tutte le dipendenze seguenti utilizzano lo scope Maven `test`.

| Dipendenza | Utilizzo previsto |
| --- | --- |
| `starter-data-jpa-test` | Test dei repository e della persistenza. |
| `starter-flyway-test` | Test che coinvolgono le migrazioni del database. |
| `starter-mail-test` | Test del comportamento applicativo relativo alle email. |
| `starter-security-test` | Test di autenticazione e autorizzazione. |
| `starter-thymeleaf-test` | Test relativi ai template. |
| `starter-validation-test` | Test dei comportamenti di validazione. |
| `starter-websocket-test` | Supporto ai test WebSocket; resta dichiarato anche se lo starter applicativo è commentato. La coerenza di questa scelta va rivalutata quando viene deciso il canale di comunicazione. |

Sono presenti test F01 per profilo protetto e CSRF, restrizioni del namespace amministrativo, scheduler e cancellazione delle sessioni. I report esistenti e i limiti sono descritti nel [contratto F01](../../docs/BackEnd/accesso-utenti.md#verifiche-ed-evidenze). Sono presenti anche test di profili utente, validatore, servizio e controller mazzi F05; Swagger UI non sostituisce i test automatici.

Il motore di gioco deve restare un componente Java isolato e coperto da test JUnit, come richiesto dalla [traccia](../../Laboratorio-Integrato-TRACCIA.md). I suoi test unitari devono verificare le regole senza richiedere Spring o un database. Se organizzato come modulo separato, il motore deve dichiarare autonomamente le proprie dipendenze di test.

## Responsabilità implementative

Le dipendenze forniscono l'infrastruttura. Rispetto ai sorgenti correnti restano da completare:

- Interfaccia di recupero password e invio email. I cleanup F13/F06 e del ledger premi sono implementati nel backend; registrazione, accesso, profilo, rinnovo, uscita e cancellazione del proprio account React sono collegati al [backend F01](../../docs/BackEnd/accesso-utenti.md).
- Bilanciamento definitivo V2.1 e coordinamento con i futuri scrittori del catalogo: validazione F05 e riuso nel PvE sono già implementati.
- Le **16 migrazioni** V1–V8, V11–V16, V18 e V19 coprono la base implementata, seed, effetti, immagini, amicizie, PvP/storico, pacchetti, premi, schema scambi e vincoli/delta ranking. Le altre tabelle del modello v1.1 restano da implementare.
- Trattative private e storico completo F06 nel client, oltre al token interno app→motore. React integra già PvP, storico F08, negozio F03 e marketplace pubblico F06; backend PvE/PvP, storico, premi e scambi atomici F06 sono implementati.
- Configurazione SMTP; database, JWT e servizi Compose richiedono già le impostazioni di avvio descritte sotto.

La selezione di PostgreSQL differisce dal database MySQL indicato nella traccia originale. Il punto è riportato nelle [differenze rispetto alla traccia](../../docs/README.md#differenze-rispetto-alla-traccia).

## Build dell'immagine Docker

Il servizio `spring_app` usa Java 21 su Alpine e il Maven Wrapper del progetto. BuildKit riutilizza i download di Maven e delle dipendenze. Il comando di packaging salta l'esecuzione dei test, da eseguire a parte con l'infrastruttura richiesta. [Dockerfile](Dockerfile) · [Configurazione del Maven Wrapper](.mvn/wrapper/maven-wrapper.properties).

L'immagine esegue `/app/app.jar` con UID e GID `10001`. Il Dockerfile seleziona `target/app-0.0.1-SNAPSHOT.jar`. Se cambiano l'identificativo o la versione dell'artefatto nel POM, aggiornare il percorso del JAR nel Dockerfile.

Spring Boot legge la porta `8081` da [application.properties](src/main/resources/application.properties). Il Dockerfile include `curl` e verifica `/actuator/health` ogni 10 secondi per l'avvio diretto con Docker. Compose usa il proprio controllo ogni 5 secondi. [Configurazione Compose](../../compose.yaml).

Con Docker avviato, eseguire dalla radice del repository:

```sh
docker compose build spring_app
```

## Configurazione F01

Gli endpoint di autenticazione usano il prefisso `/api/auth`, introdotto su richiesta dell’utente del **2026-11-12**. Dal **2026-11-13**, su ulteriore richiesta dell’utente, registrazione, accesso, profilo e uscita usano i percorsi rinominati nel [contratto F01](../../docs/BackEnd/accesso-utenti.md#contratto-tecnico-condiviso); i client devono aggiornare le chiamate secondo quel riferimento.

`AuthenticationService` verifica le password con BCrypt ed emette JWT HS256 tramite `JwtEncoder`. Il resource server Spring Security verifica questi JWT e carica a ogni richiesta profilo, ruolo e sessione dal database. La dipendenza OAuth2 resource server non introduce un provider esterno o un flusso di accesso OAuth2. Non vengono create sessioni HTTP servlet.

Impostare `APP_SECURITY_JWT_SECRET` con una chiave casuale in Base64 di almeno 32 byte. Compose passa la variabile al servizio `spring_app`. L’applicazione verifica il formato e la lunghezza della chiave all’avvio. Per l’accesso da React, `APP_SECURITY_ALLOWED_ORIGINS` accetta le origini esatte separate da virgola e usa `http://localhost:8082` come valore predefinito. [Contratto di accesso e configurazione dei cookie](../../docs/BackEnd/accesso-utenti.md#configurazione-e-operatività).

Le proprietà `app.security.access-token-lifetime` e `app.security.refresh-token-lifetime` hanno default `15m` e `14d`. Spring le legge anche da `APP_SECURITY_ACCESS_TOKEN_LIFETIME` e `APP_SECURITY_REFRESH_TOKEN_LIFETIME`; queste due variabili non sono inoltrate dal file Compose corrente e, per modificarle nel container, vanno aggiunte alla configurazione del servizio. La durata di accesso deve essere almeno un secondo e quella di rinnovo almeno pari alla durata di accesso.

### Migrazioni Flyway F01

Usare PostgreSQL 18 e configurare la connessione con `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD`. Con Compose, la connessione è configurata a partire dalle variabili `POSTGRES_DB`, `POSTGRES_USER` e `POSTGRES_PASSWORD`. L’utente che esegue Flyway deve poter creare oggetti nello schema e inserire righe in `roles` usando il relativo generatore di ID. DDL Hibernate, inizializzazione SQL Spring e baseline automatica di Flyway sono disabilitati. [Specifica v1.1](../../docs/BackEnd/Database/database-schema-v1.1.md) · [Configurazione applicativa](src/main/resources/application.properties).

**Database nuovo.** Creare un database vuoto e avviare normalmente il backend. Flyway applica V1 per creare le cinque tabelle F01 e V2 per inserire i ruoli `USER` e `ADMIN`. V3 crea catalogo, arti, collezione, configurazioni round e mazzi; V4 inserisce i dati di riferimento. V5 importa le 90 carte CR01/CR02/CR03 con le arti e V6 crea due account dimostrativi con le rispettive collezioni. V11 aggiunge le amicizie; V12 crea le tabelle PvP/storico; V13/V14 aggiungono pacchetti, possesso, mercy e slot relazionali; V15 crea il ledger premi; V16 inizializza nove pacchetti acquistabili, quattro profili e il mercy pesato; V18 crea le cinque tabelle F06; V19 aggiunge il vincolo ranking non negativo e i delta effettivi nello storico. Prima del deploy verificare la compatibilità della cronologia esistente, senza `outOfOrder` o `repair`. In totale Flyway applica **16 migrazioni**: V1–V8, V11–V16, V18 e V19. Non realizzano tutto il modello v1.1. Con Compose, dalla radice eseguire `docker compose up --build -d spring_app` con un database vuoto. Verificare tutte le 16 versioni in `flyway_schema_history` oltre a 30 carte per espansione, nove pacchetti con cinque slot ciascuno e `GET /actuator/health`. [V12](src/main/resources/db/migration/V12__create_pvp_and_battle_history.sql) · [V13](src/main/resources/db/migration/V13__create_f03_packs_schema.sql) · [V14](src/main/resources/db/migration/V14__normalize_f03_slot_pull_rates.sql) · [V15](src/main/resources/db/migration/V15__create_battle_rewards.sql) · [V16](src/main/resources/db/migration/V16__seed_standard_packs.sql). [V19](src/main/resources/db/migration/V19__add_ranked_points_constraints_and_history_deltas.sql).

**Database con la vecchia cronologia.** La revisione del 2026-11-27 riscrive V3/V5/V6/V8 e rimuove V9/V10; il normale avvio non aggiorna uno schema installato con quei file precedenti. Le istruzioni seguenti riguardano soltanto l’adozione di una base F01 compatibile, non la conversione di un vecchio catalogo.

**Database esistente senza cronologia Flyway.**

1. Identificare il database e lo schema effettivamente usati dall’applicazione. Impostare `PGHOST`, `PGPORT`, `PGDATABASE` e `PGUSER` per la destinazione ed eseguire un backup prima di apportare modifiche, ad esempio con `pg_dump --format=custom --file=f01-before-flyway.dump`.
2. Applicare V1 in un database di riferimento vuoto e isolato, ad esempio con `psql -d "$REFERENCE_DATABASE" -v ON_ERROR_STOP=1 -f src/main/resources/db/migration/V1__create_f01_schema.sql` dalla cartella del backend. Impostare `REFERENCE_DATABASE` al nome del database isolato, oppure a una stringa di connessione se usa un’altra istanza. Verificare anche l’assenza di tabelle F05 preesistenti: V3 le crea senza `IF NOT EXISTS`, quindi eventuali oggetti già presenti richiedono riconciliazione prima della migrazione. Confrontare le definizioni delle cinque tabelle F01 nello schema effettivo con quelle del riferimento, ad esempio usando `pg_dump --schema-only --schema=public --no-owner --no-privileges` su entrambi. Verificare tipi, nullabilità, valori predefiniti, generatori di ID, vincoli, azioni delle chiavi esterne e indici. Controllare che i generatori siano allineati agli ID esistenti e che i dati rispettino il contratto F01. Riconciliare qualsiasi differenza e ripetere il confronto prima di procedere alla baseline.
3. Dalla cartella del backend, impostare `FLYWAY_URL`, `FLYWAY_USER` e `FLYWAY_PASSWORD` per la destinazione dell’adozione. Con una CLI Flyway compatibile con la versione risolta dal POM, eseguire la baseline esplicita a 1 e poi la migrazione. Adattare lo schema `public` dell’esempio a quello effettivo dell’applicazione. [Comando baseline di Flyway](https://documentation.red-gate.com/flyway/reference/commands/baseline).

   ```sh
   flyway -defaultSchema=public -schemas=public -baselineVersion=1 -baselineOnMigrate=false -locations=filesystem:src/main/resources/db/migration baseline
   flyway -defaultSchema=public -schemas=public -baselineOnMigrate=false -locations=filesystem:src/main/resources/db/migration migrate
   ```

4. Verificare in `flyway_schema_history` la baseline a 1 e l’applicazione di V2–V8, V11–V15 e V18. Verificare i dati esistenti, gli ID dei ruoli e la presenza dei ruoli richiesti, quindi avviare il backend e controllare `GET /actuator/health`.

### Set iniziale e utente dimostrativo F01/F05

Aggiornamento del **2026-11-30**, su richiesta dell’utente: [V5](src/main/resources/db/migration/V5__seed_initial_card_set.sql) conserva le 30 carte CR01 e aggiunge 30 carte CR02 e 30 CR03 dai nuovi JSON sorgente. Il catalogo contiene 90 carte con arti `STANDARD` individuali. Il precedente catalogo CR02 è sostituito; la riscrittura richiede un database nuovo e non aggiorna una cronologia già applicata.

Aggiornamento del **2026-11-27**, su richiesta dell’utente: V3 definisce lo schema completo di carte e arti; V5 contiene solo dati iniziali, senza `ALTER TABLE`. `cards` conserva `flavor_text` e non contiene `code`, `transfer_and_discard` o `duration`. Gli ID numerici sono generati da PostgreSQL, senza assegnazioni manuali o reset della sequenza; V5 usa `RETURNING` per collegare le arti alle carte inserite, risolte per espansione e nome. Le creature usano le fazioni `CYB`, `SAP`, `RAD`, `ALN` e `CLT`; gli equipaggiamenti usano `NEUTRAL` ed energia 0. Le arti sono subito `STANDARD`, con `source_image` originale e URL `/img/cards/<nome-carta>.webp`. V9 e V10 sono rimosse; la catena combinata corrente comprende sedici script, V1–V8, V11–V16, V18 e V19.

[V6](src/main/resources/db/migration/V6__seed_test_user.sql) crea nickname ed email `test@email.com`, con ruolo `USER` e una copia posseduta e scambiabile di ciascuna delle 30 carte CR01. Dal **2026-12-09**, su richiesta dell'utente, crea anche nickname ed email `admin@email.com`, con ruolo `ADMIN` e una copia posseduta e scambiabile di ciascuna delle 90 carte del catalogo CR01/CR02/CR03, con artwork `STANDARD` e senza filtro per espansione. Entrambi usano la password dimostrativa `Megapassword1`, salvata esclusivamente come hash BCrypt. Punteggio iniziale 1000, data di registrazione corrente, account attivo e inventario con tutte le valute a zero seguono i default F01. Mazzi, sessioni e token di recupero sono creati dai rispettivi flussi quando richiesti.

V6 è una migrazione ordinaria applicata automaticamente: crea entrambi gli account dimostrativi in ogni database che applica V6. Un’email o un nickname già occupati fanno fallire la migrazione senza sovrascrivere account esistenti. Un nuovo avvio non duplica i dati grazie alla cronologia Flyway. La modifica diretta di V6 richiede una nuova cronologia: i database che hanno già applicato una versione precedente non ricevono il nuovo account e presentano un checksum differente; la loro conversione va gestita separatamente, senza `repair` o `outOfOrder` per nascondere la differenza.

Verifica del **2026-12-09**: **8 test mirati superati**, senza fallimenti, errori o casi saltati, con Java 21.0.11 e PostgreSQL 17.10 temporaneo isolato. Eseguiti `BattleSeedMigrationDatabaseTests#v6SeedsDistinctDemoRolesAndTheCompleteAdminCollection` e `CardEffectsMigrationDatabaseTests`: ruoli distinti, collezione amministrativa completa, inventario ai default e seconda esecuzione Flyway senza duplicati. Suite completa e PostgreSQL 18 non verificati; database applicativo non modificato.

I [test correnti delle configurazioni dei round](src/test/java/webapp/deck/RoundConfigurationMigrationDatabaseTests.java) verificano su schema vuoto tutte le **14 migrazioni** V1–V8, V11–V15 e V18, la presenza esplicita della migrazione V15 e di `battle_rewards`, i valori iniziali, i vincoli positivi e una seconda esecuzione senza ulteriori migrazioni. Richiedono PostgreSQL. Comando mirato: `./mvnw -Dtest=RoundConfigurationMigrationDatabaseTests test`.

## Verifica query F06 del 2026-11-30

Su `feature/trades`, base `baa5ee6`, implementate le nove GET F06 senza nuove migrazioni, seed di scambi, mutazioni o frontend. Verifica finale mirata con JDK **21.0.11**, Maven Wrapper **3.10.0** offline e PostgreSQL **18.6** in un container temporaneo dedicato senza volumi applicativi: **108 test superati**, zero fallimenti, errori o casi saltati (**72 F06**, **36 sicurezza**). Anche i **46 casi del lettore prenotazioni** sono passati nella precedente selezione mirata; totale di **154 casi distinti superati** nelle due esecuzioni. La selezione precedente aveva rilevato nove errori di formato Problem Details F06, corretti e coperti dalla verifica finale. Suite completa, frontend, motore, JAR e stack Compose non eseguiti, su istruzione dell’utente. Database applicativo non modificato.

Database dedicato `f06_query_tests`, porta locale `62993`, container `postgres:18-alpine` rimosso dopo la verifica. Impostare `JAVA_HOME` sul JDK 21, `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD` per un PostgreSQL isolato con permesso `CREATE`, una chiave casuale di prova in `APP_SECURITY_JWT_SECRET` e `SPRING_DOCKER_COMPOSE_ENABLED=false`. Scheduler disabilitati dalle classi di test. Comandi dalla cartella backend:

```powershell
# Selezione iniziale: 46 casi prenotazioni superati; nove errori di envelope F06 poi corretti.
.\mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" "-Dtest=TradeReadDatabaseTests,ReservationReaderDatabaseTests" test
# Selezione finale sui sorgenti corretti: 108/108 superati.
.\mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" "-Dtest=TradeReadDatabaseTests,SecurityConfigurationTests" test
```

[TradeReadDatabaseTests](src/test/java/webapp/trade/TradeReadDatabaseTests.java) usa fixture PostgreSQL e sessioni Bearer F01 reali: visibilità e proprietà anche per ADMIN, annunci scaduti proiettati senza scritture, stati terminali, storico dopo rimozione dell’annuncio e soft delete della controparte, precisione delle stringhe, disponibilità netta di entrambi i lati e di più hold, varianti esatte, hold scaduti e incoerenti, riservatezza dei campi, inventario assente, filtri cumulativi, ordinamenti con spareggio, pagine vuote/fuori intervallo e offset massimo. Verificati parametri e percorsi non validi, token assenti/invalidi/scaduti/revocati, ruoli non ammessi, assenza delle mutazioni e della disponibilità altrui. Una prova con due connessioni verifica `REPEATABLE READ` read-only e la coerenza della pagina durante una modifica concorrente della collezione. Le fixture sono annullate o eliminate dopo ciascun caso.

Controlli documentali: conteggi della guida API coerenti (**56 voci: 6 Planned, 35 BE Implemented, 15 FE Implemented**), collegamenti locali nei documenti aggiornati e `git diff --check`. Lifecycle, regolamento, cleanup account F06, controllo catalogo restrittivo, frontend e integrazione delle migrazioni dei colleghi restano esclusi.

## Verifica infrastruttura F06 del 2026-11-30

Su `feature/trades`, base `8e54b32`, verificata l’infrastruttura di lock e validazione nella copia di lavoro con JDK **21.0.11**, Maven Wrapper **3.10.0** offline e PostgreSQL **18.7** in un container temporaneo dedicato, senza volumi applicativi. Il database `f06_lock_tests` sulla porta locale di prova `62992` è separato dal database applicativo. Suite completa `clean verify`: **513 test backend superati**, zero fallimenti, errori o casi saltati, e JAR prodotto. Dopo il solo allineamento dell’inventario obbligatorio assente a `500 INTERNAL_ERROR`, verifica mirata finale: **46 test prenotazioni superati**, zero fallimenti, errori o casi saltati, e `target/app-0.0.1-SNAPSHOT.jar` ricostruito sui sorgenti finali. Il database applicativo non è stato modificato.

Dalla cartella `springboot_app/app/`, con `JAVA_HOME` sul JDK 21, configurare `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD` per un database PostgreSQL **dedicato ai test**, con permesso `CREATE`; chiave JWT casuale di prova in `APP_SECURITY_JWT_SECRET`, `SPRING_DOCKER_COMPOSE_ENABLED=false`, `APP_SECURITY_SESSION_TOKEN_CLEANUP_CRON=-` e `APP_SECURITY_PASSWORD_RESET_TOKEN_CLEANUP_CRON=-`. Comandi eseguiti, nell’ordine:

```powershell
.\mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" clean verify
.\mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" "-Dtest=ReservationReaderDatabaseTests" verify
```

- [ReservationReaderDatabaseTests](src/test/java/webapp/economy/ReservationReaderDatabaseTests.java): **46 casi** su V18 reale, con hold carte/Scaglie di entrambi i lati, aggregazione, cutoff esatto, offerte accettate vuote, storage assente/parziale/malformato, righe mancanti/extra, quantità, versioni, owner, flag e scadenze errati, limiti delle offerte, copertura del saldo e delle copie, righe collezione assenti e riduzioni sotto gli hold. Nessuna scrittura della funzione collezione è implementata dalla fixture.
- [TransactionLocksDatabaseTests](src/test/java/webapp/economy/TransactionLocksDatabaseTests.java): **24 casi** con sessioni PostgreSQL indipendenti: compatibilità condivisa, esclusione catalogo in entrambi i versi, rilascio su commit/rollback, transazione obbligatoria, utenti ordinati, rollback delle scritture precedenti al conflitto, lock risorse non attendenti, partecipanti riletti incompleti e adozione dei guard nei servizi esistenti.
- [PackOpeningDatabaseTests](src/test/java/webapp/pack/PackOpeningDatabaseTests.java): **52 casi**, inclusi i cinque nuovi conflitti immediati sulle righe catalogo (artwork rate, tipo slot, rarità, carta, arte), senza pescate o consumo; mantenuto `409 OPENING_IN_PROGRESS`. Verificate aperture su tipi diversi dello stesso utente, amministrazione concorrente e scrittore della collezione simulato secondo il contratto assunto: guard catalogo, utente esclusivo, modifica dei contatori. La funzione mancante della collezione resta esclusa.
- [PackPurchaseDatabaseTests](src/test/java/webapp/pack/PackPurchaseDatabaseTests.java): **49 casi**, inclusi concorrenza con acquisti, hold writer simulato, aperture, PUT/DELETE e cancellazione account; i tentativi incompatibili ora ricevono `503`, senza effetti parziali. Restano verificati disponibilità monetaria e rollback con hold attivi.
- [BattleFlowDatabaseTests](src/test/java/webapp/auth/BattleFlowDatabaseTests.java): mantenuti snapshot `REPEATABLE READ`, consistenza fra validazione e statistiche e guard F07. Aggiunti conflitti catalogo/utente/mazzo con `503` e rilascio del guard battaglia, più uso nel gioco delle copie prenotate. Verificato che il guard catalogo sia già libero mentre il motore remoto è ancora in esecuzione.
- Regressioni F01/F13: cancellazione e richieste concorrenti rifiutate subito quando incontrano utenti occupati; nessuna modifica parziale a account, sessioni o amicizie. Le richieste successive rileggono lo stato corrente; nessun retry automatico è introdotto.

Confermate dodici migrazioni nel JAR, identiche ai sorgenti, nessuna modifica al POM, alle migrazioni preesistenti o al guard F07 di sessione. Verificati `git diff --check` e i riferimenti locali dei documenti modificati. Il primo avvio dei test nel sandbox Windows non consentiva l’inizializzazione dei socket locali Java; la verifica finale usa un’esecuzione autorizzata esterna al sandbox.

La verifica riguarda il backend e un motore HTTP simulato: non certifica endpoint/lifecycle/regolamento F06, cleanup F06, controllo restrittivo del catalogo, scrittore della scambiabilità, motore separato, frontend o deploy. Nessun push o modifica al database applicativo. [Implementazione, contratti e dipendenze](../../docs/BackEnd/scambi-mercato.md#infrastruttura-lock-e-validazioni-del-2026-11-30).

## Verifica dello schema F06 V18 del 2026-11-30

Su `feature/trades`, base `a74d728`, verifica mirata con JDK **21.0.11** e PostgreSQL **18.7** in un container temporaneo senza volumi applicativi: **83 test superati**, nessun fallimento, errore o caso saltato. Il database `f06_migration_tests` è separato da quello applicativo; connessione locale di prova sulla porta `62991`. Flyway applica soltanto la catena locale V1–V8, V11, V13–V14 e V18. Non sono eseguiti reset del database applicativo, `repair` o migrazioni fuori ordine.

Dalla cartella `springboot_app/app/`, con `JAVA_HOME` sul JDK 21, impostare `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD` per un database PostgreSQL **dedicato ai test**, con permesso `CREATE`. Impostare una chiave JWT casuale di prova tramite `APP_SECURITY_JWT_SECRET`, `SPRING_DOCKER_COMPOSE_ENABLED=false`, `APP_SECURITY_SESSION_TOKEN_CLEANUP_CRON=-` e `APP_SECURITY_PASSWORD_RESET_TOKEN_CLEANUP_CRON=-`. Il comando mirato eseguito è:

```powershell
.\mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" "-Dtest=TradeMigrationDatabaseTests,ReservationReaderDatabaseTests,PackPurchaseDatabaseTests,RoundConfigurationMigrationDatabaseTests" clean test
```

Verifica completa successiva sul database nuovo `f06_full_verification`, nello stesso container isolato: **440 test backend superati**, nessun fallimento, errore o caso saltato, e JAR prodotto. Comando eseguito:

```powershell
.\mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" clean verify
```

Il JAR contiene esattamente dodici migrazioni, identiche byte per byte ai sorgenti. La verifica completa comprende i 28 casi F06 e tutte le regressioni backend; non esegue il motore separato, il frontend o il deploy.

I [28 casi PostgreSQL F06](src/test/java/webapp/trade/TradeMigrationDatabaseTests.java) verificano installazione vuota, aggiornamento da V14 con conservazione di dati e checksum precedenti, riavvio senza nuove migrazioni, default e ID generati, nullabilità, dominio degli stati, unicità, FK e coppia carta/arte, riferimento a `inventory.id_user`, chiavi composte, indici e ordine delle colonne. Verificati cascata dei soli hold della trattativa eliminata, blocco della cancellazione prematura dell’annuncio, indipendenza dalla riga volatile della collezione e conservazione integrale dello storico dopo eliminazione di trattativa/annuncio e soft delete utenti. Gli altri **55 casi** coprono configurazioni round, lettore prenotazioni e acquisto F03 usando lo schema reale V18; le fixture ripristinano le tabelle dopo i casi di storage assente o corrotto.

Confrontati nomi e tipi delle 49 colonne SQL con il DBML canonico, verificati i riferimenti documentali locali e l’assenza di modifiche agli undici script precedenti. La catena combinata dei colleghi resta da integrare e verificare prima del deploy. Servizi, endpoint, trasferimenti, concorrenza F06, cleanup account/catalogo, frontend e distribuzione non sono implementati o certificati da queste prove SQL.

## Verifica dell’apertura F03 del 2026-11-27

Nota storica: le verifiche di apertura, rarità mercy e integrazione riportate sotto precedono la rinumerazione F03 da V12/V13 a V13/V14. Versioni e risultati citati descrivono la catena verificata allora.

Verifica sulla copia di lavoro con base `f6b5651` (`feature/f03-packages`). Database dedicato `f03_opening_verification` su porta locale `55438`, in un container PostgreSQL temporaneo senza volumi applicativi. I test degli endpoint usano MockMvc con la catena Spring Security e JWT reali; transazioni, connessioni concorrenti e migrazioni usano PostgreSQL reale. Nessuna modifica al database applicativo.

Prerequisiti: JDK 21, Docker disponibile e dipendenze Maven già in cache. Dalla radice del repository:

```powershell
docker run --detach --rm --name cinder-f03-opening-verification -e POSTGRES_HOST_AUTH_METHOD=trust -e POSTGRES_DB=f03_opening_verification -p 127.0.0.1:55438:5432 postgres:18-alpine
docker exec cinder-f03-opening-verification pg_isready -U postgres -d f03_opening_verification
```

Attendere che PostgreSQL sia pronto; dalla cartella `springboot_app/app/`:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.11'
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:55438/f03_opening_verification'
$env:SPRING_DATASOURCE_USERNAME = 'postgres'
$env:SPRING_DATASOURCE_PASSWORD = ''
$f03Key = New-Object byte[] 32
$f03Rng = [Security.Cryptography.RandomNumberGenerator]::Create()
$f03Rng.GetBytes($f03Key)
$env:APP_SECURITY_JWT_SECRET = [Convert]::ToBase64String($f03Key)
$f03Rng.Dispose()
$env:SPRING_DOCKER_COMPOSE_ENABLED = 'false'
$env:APP_SECURITY_SESSION_TOKEN_CLEANUP_CRON = '-'
$env:APP_SECURITY_PASSWORD_RESET_TOKEN_CLEANUP_CRON = '-'
.\mvnw.cmd -o '-Daether.syncContext.named.factory=rwlock-local' test-compile
.\mvnw.cmd -o '-Daether.syncContext.named.factory=rwlock-local' '-Dtest=PackDrawingServiceTests,PackOpeningDatabaseTests,PackControllerDatabaseTests,PackDeletionDatabaseTests,PackMigrationDatabaseTests' test
.\mvnw.cmd -o '-Daether.syncContext.named.factory=rwlock-local' clean verify
docker stop cinder-f03-opening-verification
```

Il factory `rwlock-local` evita scritture ai file di lock della cache Maven nell’ambiente ristretto. La chiave JWT è generata soltanto per la sessione di prova. Il container usa autenticazione di test e viene rimosso al termine; nessun servizio Compose applicativo viene ricreato.

La compilazione backend/test e i **93 test mirati** sono superati, senza fallimenti, errori o casi saltati: 7 di estrazione, 47 di apertura, 24 di catalogo/CRUD, 13 di migrazione e 2 di cancellazione con rollback.

`mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" clean verify` ha superato **358 test backend** in 33 suite, senza fallimenti, errori o casi saltati, e prodotto il JAR con JDK 21.0.11 e PostgreSQL 18.6. In quella verifica pre-rinumerazione, il JAR conteneva 11 script V1–V8/V11–V13; questi numeri non descrivono la catena corrente combinata.

- [7 test deterministici](src/test/java/webapp/pack/PackDrawingServiceTests.java): frontiere delle probabilità a quattro decimali, equiprobabilità delle carte, duplicati e arti diverse nello stesso pacchetto, fallback Standard, avanzamento/reset mercy e sostituzione dell’ultimo slot con rarità esatta.
- [47 test di apertura](src/test/java/webapp/pack/PackOpeningDatabaseTests.java): Bearer JWT e ruolo USER esclusivo, inventario privato/vuoto/mancante, possesso non acquisibile, input senza coercizioni, limiti 1/10, schemi delle risposte e codici OpenAPI, consumo e accrediti dopo commit, scambiabilità invariata, mercy persistente a possesso zero e transizioni sequenziali nel lotto. Rollback dopo cancellazione dell’ultimo possesso o scrittura mercy, overflow, conflitto immediato NOWAIT senza pescate, ripresa dopo rilascio, PUT/DELETE concorrenti in entrambi gli ordini, incrementi atomici di tipi diversi e aggiornamenti condivisi della collezione; validazione cumulativa su POST/PUT e apertura, compreso il pool esatto mercy.
- Suite esistente di autenticazione, collezione, mazzi, amicizie, orchestrazione PvE, catalogo pacchetti, cancellazione e migrazioni inclusa nell’esecuzione completa. Le fixture amministrative sono state adeguate alle nuove verifiche di eleggibilità, senza modificare il seed commerciale.

Controllati 461 collegamenti locali e 213 riferimenti a sezioni in dieci documenti, senza destinazioni mancanti; `git diff --check` superato. Il database di prova temporaneo è stato rimosso al termine. Il database applicativo non è stato modificato. Frontend, browser, distribuzione Compose e motore separato non rieseguiti; acquisto, assegnazione iniziale dei pacchetti e seed commerciale restano da realizzare. Risultati delle pescate non persistiti: nessun registro, chiave di richiesta, deduplicazione o recupero introdotto.

## Verifica della rarità mercy del 2026-11-27

Eseguito `mvnw.cmd -o "-Dtest=PackControllerDatabaseTests,PackMigrationDatabaseTests,RoundConfigurationMigrationDatabaseTests" clean test` con JDK 21.0.11 e PostgreSQL 18.7 in un container temporaneo senza volumi applicativi: **38 test superati**, nessun fallimento, errore o caso saltato. Verificati installazione V1–V8/V11–V13, definizione diretta della FK nullable in V12, assenza della rarità nei progressi utente, conservazione di configurazione/contatori/possesso attraverso V13, API e configurazioni round. Build pulita senza migrazioni rimosse nelle risorse compilate. Suite completa e JAR non rieseguiti; frontend, acquisto e apertura non verificati. Database applicativo non modificato.

## Verifica dell’integrazione F03 del 2026-11-27

Su `feature/f03-packages`, durante la risoluzione del merge da `dev`, `mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" verify` supera **300 test backend**, senza fallimenti, errori o casi saltati, e produce il JAR con JDK 21.0.11 e PostgreSQL 18.6 in un container temporaneo dedicato. Questa verifica documentava una precedente revisione del branch: il JAR conteneva undici migrazioni (V1–V8 e V11–V13), con F03 su V12/V13 e senza V12 PvP. Non attesta la catena combinata odierna; i test correnti verificano V1–V8, V11–V16 e V18.

In quella revisione furono verificati installazione vuota, aggiornamento dalla base V11 fino a V13 e conservazione di utenti, carte, arti, collezione, amicizie, effetti e mazzi, oltre a CRUD pacchetti, slot e rollback rimborsi.

Separatamente, `mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" test` nel motore supera **51 test JUnit**; `npm test` nel frontend supera **54 test** e `npm run build` riesce, senza differenze nel build distribuito da `dev`. Verificati JSON del diagramma, tabelle DBML, collegamenti relativi e sezioni della documentazione modificata e `git diff --check`. Browser e distribuzione Compose non eseguiti; database applicativo e volumi esistenti non modificati. La vecchia cronologia precedente al cleanup richiede un trattamento separato, descritto nel contratto F03.

### Verifica storica pre-V12 della riscrittura del 2026-11-27

Questa verifica precede l'aggiunta di V12. Sul branch `feature/f04-card-migration-cleanup`, con JDK 21.0.11 e PostgreSQL 18.6 in un container temporaneo senza volumi applicativi, `mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" clean verify` ha superato **263 test backend**, senza fallimenti, errori o casi saltati, e prodotto il JAR. Il JAR conteneva nove script SQL: V1–V8 e V11. Il comando parte dalla cartella `springboot_app/app/`, con connessione e chiave JWT di prova e scheduler disabilitati come descritto nelle sezioni di verifica.
Verifica storica prima dell’integrazione F03. Sul branch `feature/f04-card-migration-cleanup`, con JDK 21.0.11 e PostgreSQL 18.6 in un container temporaneo senza volumi applicativi, `mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" clean verify` supera **263 test backend**, senza fallimenti, errori o casi saltati, e produce il JAR. Il JAR contiene esattamente nove script SQL: V1–V8 e V11. Il comando parte dalla cartella `springboot_app/app/`, con connessione e chiave JWT di prova e scheduler disabilitati come descritto nelle sezioni di verifica.

Le prove verificano schema completo V3 e ID identity, dati definitivi già a V5, sette associazioni ai cinque equipaggiamenti, collezione dimostrativa e snapshot PvE. Il test degli effetti consuma un ID, elimina la riga e inserisce una carta omonima esterna al set prima di V5: le nuove carte e le relazioni usano gli ID generati effettivi. Verificato anche l’inserimento successivo di una carta senza conflitti di sequenza e il riavvio senza nuove migrazioni. Controllati la conservazione di nomi, statistiche, descrizioni, flavor text e nomi immagine delle 30 carte, l’esistenza dei 30 asset WebP e l’assenza di nuovi collegamenti relativi mancanti nei documenti modificati.

Al momento di quella verifica, dalla cartella `springboot_app/game_engine/`, `mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" test` superava **51 test JUnit**. In Step 5 la suite del motore è stata rieseguita: **59 test JUnit** superati con `./mvnw test`. La verifica storica pre-V12 non attestava i nuovi endpoint PvP; la suite backend Step 4 e i relativi limiti sono riportati all'inizio di questo documento.

### Immagini del set iniziale F04

[V5](src/main/resources/db/migration/V5__seed_initial_card_set.sql) crea direttamente le 30 arti `STANDARD` con gli URL delle illustrazioni estratte dagli originali `Carte/` e salvate in [public/img/cards](../../cinder-rift/public/img/cards/) come WebP lossless. I riferimenti usano gli ID generati delle carte; `source_image` conserva i nomi originali. [Contratto e limiti F04](../../docs/BackEnd/collezione-carte.md#immagini-del-set-cr01).

Queste migrazioni riscritte richiedono un database nuovo: una vecchia cronologia Flyway non è compatibile con i checksum e i file attuali. La ricreazione del database applicativo è un’operazione separata e non viene eseguita da questa revisione. Distribuire anche il frontend ricostruito: le immagini sono servite dalla sua origine, non dal backend.

### Effetti delle carte F07

Aggiornamento richiesto dall'utente il **2026-11-20**. [V7](src/main/resources/db/migration/V7__create_card_effects_schema.sql) aggiunge `effects` e `card_effects` con FK, parametri JSONB a oggetto e ordine positivo univoco per carta. [V8](src/main/resources/db/migration/V8__seed_initial_card_effects.sql) inizializza tre comportamenti e sette associazioni ai cinque equipaggiamenti CR01, risolvendo i `cards.id` generati per nome esatto ed espansione CR01 e gli ID effetto tramite `effects.code`. Non sono presupposti ID numerici delle carte. Il modello vale anche per le creature; non vengono aggiunte abilità non presenti nel seed originale.

Su un database vuoto Flyway applica tutte le **14 migrazioni**, V1–V8, V11–V15 e V18. Le descrizioni delle carte restano testo editoriale; il comportamento eseguibile deriva da codice effetto e parametri. Il backend carica le associazioni tramite `card_effects.card_id`, ordinate per `execution_order`, per costruire gli snapshot del [contratto interno del motore](../../docs/BackEnd/app-battaglie.md#attivazione-e-responsabilità-degli-effetti).

### Battaglie applicative PvE F07

Il package `webapp.battle` implementa il [contratto pubblico](../../docs/BackEnd/app-battaglie-api.md): Bearer F01, solo `deckId` nel body, controllo del proprietario, validazione completa F05 e snapshot in transazione breve `REPEATABLE READ`. `CompositionLimitsRule` completa le regole V2.1 del validatore condiviso. La simulazione remota avviene dopo il commit, senza mantenere lock utente/mazzo o una transazione aperta.

V5 inserisce direttamente le fazioni corrette delle 25 creature CR01 e l’energia 0 dei cinque equipaggiamenti iniziali. Non sono previste migrazioni successive di riparazione di questi dati.

| Configurazione | Locale | Compose |
| --- | --- | --- |
| `app.battle.engine-url` / `APP_BATTLE_ENGINE_URL` | `http://localhost:8083` | `http://game-engine:8083` |

Il budget cumulativo approvato è 8 secondi per la deadline cooperativa del motore, 9 per la risposta applicativa e 10 per il timeout frontend. Il guard L2 usa una connessione PostgreSQL riservata, diversa da quella della transazione breve: dimensionare il pool per queste due esigenze. Le richieste concorrenti dello stesso utente ricevono `409`; al termine HTTP il guard viene rilasciato anche se il lavoro remoto resta incerto. Nessun retry automatico, storico PvE, premio o avanzamento della campagna. I limiti in caso di guasto e le verifiche sono nella [specifica applicativa](../../docs/BackEnd/app-battaglie.md).

Verifica storica del **2026-11-20**: `clean verify` ha superato **212 test** e prodotto il JAR con JDK 21.0.11 e PostgreSQL 18.6 isolato; **49 test del motore** superati separatamente. Verificato anche il flusso HTTP tra i due JAR reali, con mazzo CR01 migrato, JWT F01 e risposte `200`/`409`/`404`. [Report e limiti](https://github.com/aChiampo/gruppo-03-Cinder-Rift/blob/73ad701a20b4fbd3e540689e92b5569a4c1e4da0/docs/report/2026-11-20-orchestrazione-pve.md). La verifica degli effetti riportata sotto precede l'orchestrazione.

Verifica del **2026-11-20** con `mvnw.cmd clean test -q`, JDK 21.0.11 e PostgreSQL 18.6 in un container di prova isolato: **139 test applicativi superati**, senza fallimenti, errori o casi saltati. I [test degli effetti](src/test/java/webapp/deck/CardEffectsMigrationDatabaseTests.java) coprono installazione vuota, aggiornamento da V6, ID effetto generati non fissi, associazioni e parametri del seed, FK, JSONB a oggetto, ordine univoco/positivo, uso sulle creature e cancellazione delle associazioni con la carta. Il motore ha superato separatamente 45 test. Non sono verificate l'orchestrazione PvE, il browser o una distribuzione sul database dell'utente.

### PvP Ranked, Sfide Amichevoli e storico F07/F08

La migrazione [V12](src/main/resources/db/migration/V12__create_pvp_and_battle_history.sql) crea `battle_history`, `pvp_matchmaking_queue` e `pvp_challenges`. Vincoli, stati, indici e azioni FK sono descritti nel [contratto F08](../../docs/BackEnd/storico-partite.md#persistenza-v12). La coda conserva snapshot e stati `WAITING`, `MATCHING`, `MATCHED`, `CANCELLED`; le sfide conservano snapshot, partecipanti e stati `PENDING`, `COMPLETED`, `DECLINED`, `CANCELLED`.

Il backend autentica le API PvP con Bearer JWT e ruolo `USER` o `ADMIN`. `BattleSnapshotService` valida e fotografa i mazzi; il matching e l'accettazione usano lock/guard PostgreSQL; `BattleEngineClient.executePvp` chiama il motore fuori dalle transazioni DB. I report conservano `ranking_delta = 0`; per le sole partite `RANKED`, `PvpQueueService.completeMatch` aggiorna atomicamente `users.ranking_points` (`+350`/-`100` con pavimento `0`, `0` pareggio) e persiste i delta effettivi in `player_a_ranking_delta` e `player_b_ranking_delta` (V19). Per il contratto degli endpoint, gli errori e il dettaglio della sicurezza vedere [F07](../../docs/BackEnd/sfide-simulazione.md); per `GET /api/battles/history` vedere [F08](../../docs/BackEnd/storico-partite.md#api-di-consultazione).

La cancellazione account applicativa resta soft delete. I vincoli FK della V12 non cancellano quindi le partite; il cleanup F01/F13 corrente elimina le amicizie, non righe PvP. I test di cancellazione account F01 non costituiscono una verifica separata della retention PvP.

Limite di sicurezza da non confondere con il Bearer verso l'applicazione: `BattleEngineClient` non inoltra il token dell'utente e non manda un token di servizio; il controller `/api/battle/pvp` nel `game_engine` non autentica il chiamante. Il token interno non è implementato; la rete Compose non sostituisce un'autenticazione applicativa del servizio.

## Pulizia delle sessioni F01

Il job [SessionTokenCleanup](src/main/java/webapp/auth/SessionTokenCleanup.java) usa lo scheduler Spring già incluso nelle dipendenze e il clock UTC condiviso con l’autenticazione. Il comportamento di cancellazione è definito nel [contratto F01](../../docs/BackEnd/accesso-utenti.md#ciclo-di-vita-dati-e-concorrenza).

| Proprietà | Variabile d’ambiente inoltrata da Compose | Predefinito |
| --- | --- | --- |
| `app.security.session-token-cleanup-cron` | `APP_SECURITY_SESSION_TOKEN_CLEANUP_CRON` | `0 0 3 * * *` (ogni giorno alle 03:00) |
| `app.security.session-token-cleanup-zone` | `APP_SECURITY_SESSION_TOKEN_CLEANUP_ZONE` | `UTC` |

Il formato cron Spring comprende i secondi: secondo, minuto, ora, giorno del mese, mese, giorno della settimana. Impostare `APP_SECURITY_SESSION_TOKEN_CLEANUP_CRON=-` per disabilitare il job. Con più repliche, questa impostazione permette di lasciarlo attivo su una sola istanza. Le modifiche alle variabili richiedono il riavvio o la ricreazione del servizio.

Il job usa la tabella `REFRESH_TOKENS` dello schema F01. Il backend deve rimanere avviato all’ora prevista; dopo un arresto la pulizia riprende al successivo orario del cron. Il log contiene il numero di righe eliminate, senza token, hash o identificativi degli utenti.

I test [dello scheduler](src/test/java/webapp/auth/SessionTokenCleanupTests.java) non richiedono PostgreSQL. Il [test di cancellazione](src/test/java/webapp/auth/SessionTokenCleanupDatabaseTests.java) richiede la stessa connessione PostgreSQL dei test applicativi e usa una tabella temporanea locale alla connessione, eliminata al termine, senza modificare le sessioni persistenti. Per eseguire l’intera suite, configurare `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `APP_SECURITY_JWT_SECRET` e `SPRING_DOCKER_COMPOSE_ENABLED=false`, quindi eseguire `mvnw.cmd verify` dalla cartella dell’applicazione.

### Base del recupero password F01

Le due rotte pubbliche di recupero, i payload e il requisito CSRF sono nel [contratto canonico](../../docs/BackEnd/accesso-utenti.md#recupero-password-base-backend). `AuthenticationService` genera token opachi con validità fissa di **10 minuti**, ne persiste soltanto SHA-256 e preserva quelli precedenti alla richiesta di un nuovo token. Il completamento transazionale aggiorna la password BCrypt, consuma il token, elimina gli altri link non usati dello stesso utente e revoca tutte le sue sessioni. Login, richiesta di recupero e rinnovo condividono il lock utente.

V1 include `PASSWORD_RESET_TOKENS`. Il backend conserva soltanto l’hash del token; l’invio e il rendering hanno commenti `TODO` e sono documentati in [Invio mail](../../docs/BackEnd/invio-mail.md). Invio email e interfaccia React sono prerequisiti per rendere disponibile il flusso di recupero all’utente finale.

La pulizia separata [PasswordResetTokenCleanup](src/main/java/webapp/auth/PasswordResetTokenCleanup.java) elimina token scaduti o usati senza conservazione, con default giornaliero alle 03:00 UTC:

| Proprietà | Variabile inoltrata da Compose | Default |
| --- | --- | --- |
| `app.security.password-reset-token-cleanup-cron` | `APP_SECURITY_PASSWORD_RESET_TOKEN_CLEANUP_CRON` | `0 0 3 * * *` |
| `app.security.password-reset-token-cleanup-zone` | `APP_SECURITY_PASSWORD_RESET_TOKEN_CLEANUP_ZONE` | `UTC` |

Il cron `-` disabilita questa pulizia indipendentemente da quella delle sessioni. La validazione del token controlla comunque subito scadenza e uso. I [controlli esclusi su richiesta esplicita dell’utente](../../docs/BackEnd/accesso-utenti.md#controlli-esclusi-su-richiesta-esplicita-dellutente) sono documentati nel contratto.

I [test PostgreSQL del recupero](src/test/java/webapp/auth/PasswordResetDatabaseTests.java) usano uno schema casuale dedicato, che creano ed eliminano senza modificare i dati applicativi. L’utente di prova necessita quindi di `CREATE` sul database, oltre alla connessione. Le prove verificano anche rollback e lock con più connessioni. Il comando completo resta `mvnw.cmd verify` con le variabili di database e sicurezza indicate sopra; disabilitare entrambi gli scheduler durante le prove applicative.

Per le verifiche senza database (con JDK 21 e `JAVA_HOME` impostato alla sua cartella):

```sh
mvnw.cmd -o "-Dtest=AccountDeletionTests,RegistrationRequestTests,SecurityConfigurationTests,SessionTokenCleanupTests,PasswordResetTokenCleanupTests,UserServiceTests,UserProfileUpdateRequestTests,DeckValidatorTests,DestinationLimitsRuleTests" test
```

### Aggiornamento dei limiti F05 del 2026-11-18

Su approvazione dell’utente, V3 definisce `max_card_energy` e `max_round_power`. V4 configura energia individuale uguale a `round_number`, cinque carte per destinazione, potenza 14 per `ROUND1`–`ROUND5` e 10 per `EQUIPMENT`, la cui energia massima è 6. Il server applica `cards.energy_cost <= max_card_energy` per ogni copia e `sum(cards.power) <= max_round_power` per destinazione. La potenza è sommata con `long`; costi mancanti o negativi producono errori bloccanti. I limiti sono inclusivi e configurabili nel database. Il [contratto F05](../../docs/BackEnd/gestione-mazzi.md#implementazione-backend-disponibile) descrive i nuovi codici di errore.

La procedura scelta dall’utente per il prototipo ricrea il database tramite il reset dei volumi Docker Compose. Al successivo avvio Flyway applica tutte le **16 migrazioni** V1–V8, V11–V16, V18 e V19 su un database vuoto. Dalla radice del repository eseguire la procedura seguente.

```sh
docker compose down --volumes
docker compose up --build --wait
```

Verificare tutte le 16 migrazioni V1–V8, V11–V16, V18 e V19 in `flyway_schema_history` e i limiti di `round_configurations`, inclusi energia 6 e potenza 10 per `EQUIPMENT`.

### Cancellazione account F01

Il [contratto di cancellazione account](../../docs/BackEnd/accesso-utenti.md#cancellazione-account) descrive API, permessi, transazione e comportamento del client. La cancellazione usa il flag `users.is_deleted` già presente, revoca tutte le sessioni e rimuove tutti i token di recupero dell’account nella stessa transazione.

Aggiornamento del **2026-11-22**: implementati gli endpoint del [contratto F13](../../docs/BackEnd/amicizie.md), con migrazione [V11](src/main/resources/db/migration/V11__create_friendships.sql), lock utenti ordinati e cleanup amicizie nella transazione F01. Nella catena riscritta V11 segue V8; non esiste più una V10. Questa progressione vale per installazioni che usano le migrazioni riscritte, mentre una vecchia cronologia richiede il trattamento separato descritto sopra. Frontend e cleanup scambi F06 esclusi. [Report, problemi e verifiche](../../docs/report/2026-11-22-implementazione-amicizie.md).

I [test senza database](src/test/java/webapp/auth/AccountDeletionTests.java) esercitano controller, servizio e catena di sicurezza con stati del repository simulati. I [test PostgreSQL](src/test/java/webapp/auth/AccountDeletionDatabaseTests.java) usano le migrazioni F01 in schemi casuali dedicati ed esercitano JWT reali, rollback e concorrenza. Per eseguirli, configurare le variabili di database e sicurezza indicate sopra su un database di prova dedicato, con permesso `CREATE`, ed eseguire `mvnw.cmd verify`. Le evidenze effettive sono nel [contratto F01](../../docs/BackEnd/accesso-utenti.md#verifiche-ed-evidenze).

## Verifiche e limiti

Verifica F05 del **2026-11-18** sulla copia di lavoro con gli obiettivi Maven `clean verify`, usando il POM corrente con directory di build isolata `target/f05-verification`, Java **21.0.11** e PostgreSQL **18.6** in un container di prova dedicato. Superati **135 test**, con zero fallimenti, errori o casi saltati, e prodotto il JAR. Verificati energia individuale, potenza aggregata, frontiere inclusive, metadati invalidi, overflow, errori HTTP e conservazione delle righe dopo rifiuto. Le prove Flyway coprono installazione V1–V6 su uno schema vuoto con V3/V4 aggiornate, limiti iniziali, vincoli positivi ed esecuzioni successive senza ulteriori migrazioni. Bilanciamento e integrazione React restano da verificare.

Verifica storica del **2026-11-16** per V5/V6 sulla copia di lavoro: `mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" verify` ha superato **241 test**, senza fallimenti, errori o casi saltati, e prodotto il JAR con Java **21.0.11** e PostgreSQL **18.6** in un container dedicato. I 123 nuovi casi verificano le 30 carte originali, l’assenza delle 90 successive, installazione vuota, aggiornamento da V4 con dati esistenti, secondo avvio senza duplicati, inventario, collezione e login dell’account dimostrativo. La fixture CSV coincide byte per byte con il file fornito; controllati 161 collegamenti relativi nei documenti modificati e `git diff --check`. Le prove non modificano il database applicativo dell’utente e non verificano browser o integrazione React.

Verifica storica del **2026-11-13**, copia di lavoro con base `97200d9`: `mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" verify` ha superato **118 test** su PostgreSQL **18.6** in un container dedicato e ha prodotto il JAR. Applicate V1–V4 su database vuoto; corretti CSRF con Bearer, limite nickname e isolamento dei test. `docker compose config --quiet` è passato. La build dell’immagine, l’avvio applicativo tramite Compose e il frontend non sono verificati. [Report con risultati e limiti](https://github.com/aChiampo/gruppo-03-Cinder-Rift/blob/6208de547e9c1d6d69a9021e0d0ef1a2add9beba/docs/report/2026-11-13-revisione-stato-sviluppo.md). Le evidenze seguenti sono precedenti.

Il **2026-11-12**, su PostgreSQL 18.1 isolato e Java 21.0.11, `mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" verify` ha superato **44 test** senza fallimenti, errori o casi saltati. La suite e le prove di avvio del JAR sono passate sia con l’attivazione Flyway di prova sia con la configurazione predefinita. Sono stati verificati installazione da zero, riavvio, autenticazione e adozione di uno schema F01 predisposto separatamente. [Evidenze F01](../../docs/BackEnd/accesso-utenti.md#verifiche-ed-evidenze).

`docker compose config --quiet` ha validato la configurazione. Il motore Linux di Docker Desktop era indisponibile, quindi le prove PostgreSQL 18.1 sono state eseguite con il JAR e un’istanza PostgreSQL locale isolata. Restano da verificare l’avvio tramite Compose e l’integrazione frontend. Invio email e template Thymeleaf restano da implementare.

La revisione documentale del **2026-11-06** riguarda corrispondenza con il POM, collegamenti relativi e formattazione Markdown. Non attesta risoluzione delle dipendenze Maven, compilazione, avvio, integrazioni o test applicativi.

Il **2026-11-11** Compose ha validato la configurazione e risolto il Dockerfile e il contesto di build di `spring_app`. Il motore Linux di Docker Desktop era indisponibile durante il tentativo di build. Restano da verificare la build dell'immagine, l'avvio del servizio e l'accesso all'endpoint di salute con la configurazione effettiva del database e della sicurezza.

## Collegamenti

- [POM dell'applicazione](pom.xml)
- [Indice della documentazione BackEnd](../../docs/BackEnd/README.md)
- [Accesso utenti e autenticazione — F01](../../docs/BackEnd/accesso-utenti.md)
- [Invio mail con template Thymeleaf — dipendenza F01](../../docs/BackEnd/invio-mail.md)
- [Specifica della base di dati v1.1](../../docs/BackEnd/Database/database-schema-v1.1.md)
- [Sfide e simulazione — F07](../../docs/BackEnd/sfide-simulazione.md)
- [README del progetto](../../README.md)
