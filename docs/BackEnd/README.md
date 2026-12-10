# Area BackEnd

Aggiornamento F10/F04 del **2026-12-09**: implementati lettura e validazione CSV,
creazione atomica e endpoint amministrativo per nuove carte, senza migrazioni.
[Formato, API, verifiche CSV ed effetti e limiti](importazione-carte-csv.md).

Ultimo allineamento documentale: **2026-12-10**, sui sorgenti locali, includendo Starting Deck, seed V6, sei stage e contratti amministrativi. Le verifiche applicative datate sotto appartengono ad attività precedenti; questa revisione non esegue nuove prove backend o DB.

## Stato corrente

L'applicazione in `springboot_app/app/` usa **Java 21, Spring Boot 4.1.2, Spring Security, JWT locali e PostgreSQL 18** previsto da Compose. Sono disponibili autenticazione, profili e gestione amministrativa utenti F01, pacchetti F03, catalogo/collezione F04, mazzi F05, scambi F06, battaglie PvE/PvP F07, storico F08, amministrazione catalogo F10 e amicizie F13. Il modello completo v1.1 resta parzialmente implementato: le funzionalità proposte nei contratti non sono automaticamente API disponibili.

Le operazioni protette usano il Bearer F01. I permessi di `USER` e `ADMIN` sono espliciti, senza gerarchia implicita; proprietà e visibilità sono verificate dal backend. Le scritture di autenticazione basate su cookie e `DELETE /api/auth/users/{userId}` richiedono anche CSRF; le rotte `/api/admin/users` usano Bearer JWT senza CSRF. Rotte, errori, ruoli e riferimenti sono nella [guida degli endpoint backend](GUIDA-API-FRONTEND.md).

Le pagine BackEnd contengono i contratti tecnici canonici per API, dati, autorizzazioni e regole server. Le regole economiche e di gioco restano nell'[area Digital](../Digital/README.md). Specifiche ancora aperte, codice presente e verifiche effettive rimangono distinti; lo [stato generale](../README.md#stato-delle-funzionalità) e le pagine di funzionalità forniscono il dettaglio.

## Base di dati v1.1

La [strategia di backup e ripristino](Database/recovery-strategy.md), aggiornata il
**2026-12-09**, salva soltanto PostgreSQL e il commit distribuito: export consistente
alle 01:00 UTC, sette giorni di giornalieri e otto settimane di settimanali ricavati
dai giornalieri. Cifratura rinviata su richiesta di Chiampo. Spring pianifica il
job automaticamente con l'avvio Compose, senza scheduler host; il backup si ferma
con il backend, come accettato dall'utente. Procedura e verifiche nella pagina canonica.

La catena sorgente comprende **16 migrazioni Flyway**: **V1–V8, V11–V16, V18 e V19**. Non sono presenti V9, V10 o V17. La [specifica autonoma](Database/database-schema-v1.1.md) descrive schema e invarianti; [db_schema-v1.1.dbml](Database/db_schema-v1.1.dbml) rappresenta il modello completo, comprese parti ancora non implementate.

- **Carte e mazzi:** V3 contiene carte, arti, collezioni, mazzi e `decks.name`; V4 configura i limiti F05; V5 inizializza 90 carte CR01/CR02/CR03 con ID generati e arti Standard. V6 contiene due account dimostrativi: USER con 30 carte CR01 e ADMIN con una copia Standard posseduta e scambiabile di ciascuna delle 90 carte. I seed restano distinti dalla dotazione della registrazione ordinaria.
- **Effetti:** V7 definisce effetti e associazioni; V8 contiene sette codici e venti associazioni per tutti i quindici equipaggiamenti CR01–CR03, inclusi effetti condizionali e minimo d'attacco. [Contratto degli effetti](app-battaglie.md#attivazione-e-responsabilità-degli-effetti).
- **Relazioni e battaglie:** V11 crea le amicizie; V12 persiste coda Ranked, sfide Amichevoli e storico Ranked/Friendly/PvE. V15 registra i premi in `battle_rewards`, con unicità per partita, utente e risorsa. V19 impone `ranking_points >= 0` e conserva i delta ranking effettivi dei due giocatori.
- **Pacchetti:** V13/V14 definiscono catalogo, probabilità, slot e possesso; V16 inizializza nove prodotti acquistabili e quattro profili, incluso il mercy pesato di Frattura Instabile. `USER_MERCY` conserva utente, pacchetto e contatore; rarità e profilo mercy sono configurati sul pacchetto. [Contratto F03](acquisto-pacchetti.md).
- **Scambi:** V18 crea annunci, negoziazioni, storico e prenotazioni di carte e Scaglie. `INVENTORY` mantiene distinti `cobalt_shards`, `rift_cores` e `scraps`; gli hold monetari F06 riservano soltanto Scaglie. Il PATCH F04 aggiorna `tradable_replica` senza cambiare schema o possesso.

V3, V5, V6, V8 e V16 sono state riscritte nelle attività documentate: una cronologia che abbia già applicato versioni diverse richiede un riallineamento concordato prima del deploy. Il numero di script presenti non dimostra la compatibilità di un database esistente; non usare `repair` o `outOfOrder` per nascondere differenze. [Compatibilità F05](gestione-mazzi.md) · [Compatibilità effetti](../report/2026-12-06-effetti-equipaggiamenti.md) · [Compatibilità F03](acquisto-pacchetti.md).

## Funzionalità

| ID e riferimento | Implementazione backend corrente |
| --- | --- |
| [F01 — Accesso utenti](accesso-utenti.md) | Registrazione, login, profili, rinnovo/uscita, revoca e pulizia token, recupero password di base e soft delete account. Registrazione atomica con 500 Scaglie e un Starting Deck fisso già giocabile di 30 copie e 45 punti: 20 creature energia 1, 5 energia 2 e cinque equipaggiamenti CR01, con copie Standard inizialmente non scambiabili. Ricerca degli utenti attivi per prefisso nickname in `GET /api/users/search`, lettura pubblica e modifica del proprio profilo. Le API `/api/admin/users` elencano gli account, cambiano i ruoli e delegano il soft delete al cleanup F01/F13/F06, preservando l'ultimo ADMIN. [Controller profili e ricerca](../../springboot_app/app/src/main/java/webapp/user/UserController.java) · [Controller amministrativo](../../springboot_app/app/src/main/java/webapp/auth/AdminUserController.java). |
| [F01 — Invio mail](invio-mail.md) | Rinviato: dipendenze mail/Thymeleaf presenti, ma nessun servizio di consegna o rendering implementato. La risposta di recupero non attesta l'invio del messaggio. |
| [F03 — Offerte e acquisto di pacchetti](acquisto-pacchetti.md) | Catalogo e CRUD amministrativo, inventario, acquisto e apertura atomici. Apertura di 1–10 copie con lock non attendente, filtri cumulativi, artwork e mercy; incremento del solo possesso delle carte. Acquisto con `DebitService` e `ReservationReader`, prezzo server e hold F06 preservati, senza cronologia acquisti o retry automatici. |
| [F04 — Catalogo e collezione](collezione-carte.md) | Letture separate nei package `card` e `collection`. `PATCH /api/users/me/collections/{cardId}/{cardArtId}` imposta `tradableReplica` soltanto sulla variante posseduta dal principal, fra zero e possesso, senza ridurre il contatore sotto gli hold vivi. Nessun override di proprietà per ADMIN. |
| [F05 — Gestione e validazione dei mazzi](gestione-mazzi.md) | CRUD del proprietario, copie per variante e destinazione, validazione live e sfidabilità. Nome disponibile in creazione/PUT e rinomina dedicata `PATCH /api/decks/{deckId}`. Regole di composizione, energia, potenza, rarità e copie condivise con gli snapshot delle battaglie. |
| [F06 — Scambi e marketplace](scambi-mercato.md) | V18, guard catalogo e lock comuni, letture con visibilità e disponibilità validate, annunci pubblici/privati, annullamento, negoziazione e regolamento atomico. Quattordici mapping HTTP, descritti in quindici voci nella guida per distinguere i due scope degli annunci. Il cleanup account F06 è integrato nella stessa transazione F01/F13. |
| [F07 — Sfide e simulazione PvE/PvP](sfide-simulazione.md) | PvE, matchmaking Ranked e sfide Friendly fra amici accettati. Ranked/PvE accreditano 35 Scaglie per vittoria e 10 per sconfitta o pareggio; nel pareggio Ranked ciascuno riceve 10. Friendly non assegna premi. Solo Ranked aggiorna i punti: +350 vittoria, -100 sconfitta con pavimento zero, zero in pareggio, nella transazione di storico e premi. ADMIN non è escluso dai premi. |
| [F07 — Battaglie applicative](app-battaglie.md) · [API pubblica PvE](app-battaglie-api.md) | Orchestrazione con validatore F05, snapshot, guard L2 e transazione breve T2; chiamata al motore fuori dalla transazione. Budget 8 secondi motore e 9 risposta applicativa; il contratto pubblico indica 10 secondi per la chiamata del consumatore. Il guard è rilasciato al termine HTTP. |
| [F08 — Storico delle partite](storico-partite.md) | Lista delle proprie partite Ranked/Friendly/PvE, filtro `mode` facoltativo, premi opzionali e delta `playerARankingDelta`/`playerBRankingDelta` solo per Ranked. `rankingDelta` resta zero; nessuna rotta leaderboard. |
| [F10 — Gestione amministrativa](gestione-amministrativa.md) | CRUD carte riservato ad ADMIN, con protezione di collezioni, mazzi e offerte F06 aperte non scadute, anche per carte soltanto richieste. La gestione utenti è documentata in F10 ma appartiene al contratto F01; UI e altre operazioni non sono implicitamente implementate. |
| [F13 — Amicizie](amicizie.md) | Richieste, accettazione/rifiuto/annullamento, elenchi e rimozione dell'amicizia, con permessi equivalenti USER/ADMIN sulle proprie relazioni. Mutazioni con lock utenti ordinati non attendenti e risposta `503` sulla contesa. Cleanup incluso nel soft delete F01 e coordinato con F06. |

[Riepilogo degli endpoint backend](GUIDA-API-FRONTEND.md): metodo, percorso, stato backend, autenticazione, codici HTTP, ruoli e riferimenti canonici. La guida esclude la classificazione delle implementazioni del client.

## Scambi, lock e cancellazione account

Il cleanup F01/F13/F06 è **implementato**: prima del soft delete scopre le controparti, acquisisce guard catalogo e lock utenti ordinati, rilegge l'insieme e rilascia gli hold di entrambi i lati prima di eliminare trattative e annunci aperti coinvolti. Include gli annunci pubblici altrui cui l'account partecipa come rispondente e gli aperti già scaduti. Non ripubblica tali annunci; storico e trasferimenti completati restano conservati. Amicizie, token, scambi aperti e soft delete condividono il commit. Un insieme cambiato o una contesa causa rollback e `503`, senza retry automatico. [Contratto F06](scambi-mercato.md#amicizie-e-cancellazione-degli-account) · [Servizio di cleanup](../../springboot_app/app/src/main/java/webapp/trade/TradeAccountCleanup.java).

La sola rimozione di un'amicizia conserva invece le trattative già esistenti. Le copie prenotate restano giocabili; la disponibilità allo scambio sottrae gli hold vivi. Al completamento le uscite riducono possesso e scambiabilità, mentre le entrate incrementano solo il possesso. Il PATCH F04 usa il medesimo lock utente per preservare queste prenotazioni. Le precedenti note di pianificazione, sola verifica sintattica e schema senza servizi descrivevano fasi storiche, superate dalle implementazioni e dalle prove collegate sotto.

## Motore di gioco e limiti

`springboot_app/game_engine/` è un’applicazione Spring Boot separata con motore stateless, API HTTP interne PvE/PvP, configurazione H2 predefinita e supporto Compose. La campagna corrente comprende sei stage (`stage_01`–`stage_06`): THE EXECUTOR, THE BEHEMOTH, THE PROPHET, THE WARDEN, THE ARCHON e THE COBALT SOVEREIGN, con potenze 40/45/50/55/60/70. I filename dei primi cinque stage mantengono i nomi precedenti per compatibilità. Configurazioni, effetti e limiti sono nel [README del motore](../../springboot_app/game_engine/README.md#campagna) e nel [contratto degli effetti](app-battaglie.md#attivazione-e-responsabilità-degli-effetti).

Identità, autorizzazione, validazione, snapshot, storico e premi sono responsabilità dell'applicazione. L'autenticazione con token di servizio app→motore è ancora assente: l'API interna del motore non autentica il chiamante. Il supporto Compose non sostituisce questa autenticazione. [API interne e limiti](app-battaglie.md#api-interna-del-motore-implementata).

Invio email, conversioni delle risorse, gestione forzata dei riferimenti di catalogo, effetti dei trasferimenti sui mazzi e altri punti DA DEFINIRE restano soggetti ai rispettivi contratti; la presenza di dipendenze, tabelle nel modello o proposte documentate non attesta l'implementazione.

## Verifiche disponibili

La revisione documentale del **2026-12-10** confronta sorgenti, configurazioni, migrazioni, contratti e report; controlla i collegamenti relativi, le ancore e `git diff --check`. Non compila il progetto, non avvia database o servizi e non riesegue test backend. Il comando frontend corretto ha superato 11 test; [ambito e limiti](../../cinder-rift/README.md#verifiche). Le evidenze seguenti provengono da attività distinte e conservano data, ambiente e limiti originali:

- **2026-12-07 — PATCH F04 e regressioni:** 137 test mirati superati su PostgreSQL 18.6 isolato, inclusi 27 nuovi casi del PATCH, 14 catalogo/collezione, 72 query F06 e 24 lock comuni. Un caso aggiorna la scambiabilità e completa una trattativa pubblica. Suite completa non rieseguita. [Comando, copertura e limiti](collezione-carte.md#verifica-patch-del-2026-12-07).
- **2026-12-09 — Gestione utenti F01:** `./mvnw test-compile` superato; `./mvnw -Dtest=AdminUserControllerDatabaseTests test` ha superato 4 test su PostgreSQL 18.7 isolato, con le 16 migrazioni esistenti validate fino a V19. Verificati sicurezza ADMIN/USER, filtri e paginazione, cambi ruolo, ultimo amministratore e DELETE Bearer senza CSRF. Suite completa e client non rieseguiti. [Contratto, ambiente e limiti](gestione-amministrativa.md#gestione-amministrativa-utenti-f01).
- **2026-12-06 — Campagna ed effetti:** 80 test JUnit del motore nella verifica dei cinque stage. Il report separato degli effetti riporta 63 test backend mirati e cinque controlli sul mapper/motore reali; le diverse selezioni non sono conteggi cumulativi. [Campagna](../../springboot_app/game_engine/README.md#campagna) · [Effetti e compatibilità](../report/2026-12-06-effetti-equipaggiamenti.md).
- **2026-12-05 — Nome mazzo F05:** 50 test backend mirati superati su PostgreSQL 18.7 isolato per creazione, PUT, PATCH e validazione del nome. [Contratto ed evidenze F05](gestione-mazzi.md).
- **2026-11-30 — Cleanup F01/F06/F13:** transazioni committate, JWT, rollback e concorrenza verificati nel [report dedicato](../report/2026-11-30-cleanup-account-scambi.md). Il report descrive la catena e i sorgenti di quella data; non certifica l'intera revisione corrente né costituisce una nuova esecuzione dei test.

Per build, avvio e verifiche dei singoli componenti usare il [README dell'applicazione](../../springboot_app/app/README.md), il [README del motore](../../springboot_app/game_engine/README.md) e la [guida di avvio](../../guida-avvio.md). Il [modello di funzionalità](../modello-funzionalita.md) definisce come separare specifiche, implementazione ed evidenze.

## Collegamenti

- [Applicazione backend e dipendenze](../../springboot_app/app/README.md)
- [Motore e campagna](../../springboot_app/game_engine/README.md)
- [Guida degli endpoint backend](GUIDA-API-FRONTEND.md)
- [Indice generale e stato delle funzionalità](../README.md)
- [Area Digital](../Digital/README.md)
- [Area FrontEnd](../FrontEnd/README.md)
- [Modello di documentazione](../modello-funzionalita.md)
- [Linee guida](../../Linee-Guida-e-Regole.md)
- [README del progetto](../../README.md)
