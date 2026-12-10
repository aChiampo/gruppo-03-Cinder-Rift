# Gestione amministrativa

Aggiornamento F10/F04 del **2026-12-09**: disponibile l'importazione atomica di
nuove carte da CSV con upload nel backoffice, anche con associazioni di effetti
esistenti tramite la colonna finale facoltativa `effects`. Formato, limiti, endpoint ed
evidenze sono nel [contratto CSV](importazione-carte-csv.md); il comportamento
client è descritto nell'[area FrontEnd](../FrontEnd/gestione-amministrativa.md#importazione-carte-da-csv-f10).

Aggiornamento F03 del **2026-11-26**: PUT e DELETE sono consentiti anche con possesso o mercy, secondo il [contratto canonico](acquisto-pacchetti.md#catalogo-implementato-migrazione-e-api). PUT conserva il possesso ed elimina i progressi relativi; DELETE rimborsa le quantità al prezzo corrente in `cobalt_shards` ed elimina i riferimenti nella stessa transazione. Il catalogo ADMIN include tutti i pacchetti, senza paginazione. Restano slot ordinati, flag di acquisizione e distribuzioni referenziate immutabili; i tipi e le probabilità si configurano tramite database, senza endpoint HTTP aggiuntivi.

Aggiornamento del **2026-11-27**: POST/PUT e apertura usano il validatore delle pescate condiviso. PUT/DELETE si coordinano con l’apertura tramite il lock della definizione, secondo il [contratto di concorrenza F03](acquisto-pacchetti.md#lock-semplice-sulle-aperture-concorrenti). Le verifiche effettive sono riportate nel [README backend](../../springboot_app/app/README.md#verifica-dellapertura-f03-del-2026-11-27); acquisto e seed commerciale restano esclusi.

## Gestione amministrativa utenti F01

Aggiornamento del **2026-12-09**: implementate le rotte amministrative di ricerca, modifica ruolo e cancellazione account sotto `/api/admin/users`. Richiedono Bearer JWT con ruolo `ADMIN`; non richiedono CSRF. La cancellazione riusa il flusso transazionale F01, inclusi revoca delle sessioni e cleanup F01/F13/F06. Non sono state aggiunte o modificate migrazioni.

| Metodo e percorso | Comportamento | Esito |
| --- | --- | --- |
| `GET /api/admin/users` | Cerca e filtra gli account con paginazione | `200` con `CardPage<AdminUserItem>` |
| `PATCH /api/admin/users/{userId}/role` | Imposta il ruolo `USER` o `ADMIN` di un account attivo | `200` con `AdminUserItem` aggiornato |
| `DELETE /api/admin/users/{userId}` | Cancella logicamente un account attivo tramite F01 | `204` |

`GET` accetta `query` facoltativa (massimo 100 caratteri, ricerca case-insensitive per sottostringa su nickname o email), `role` facoltativo (`USER` o `ADMIN`), `includeDeleted` (default `false`), `page` (default `0`, minimo `0`) e `size` (default `20`, intervallo `1..100`). Il filtro `query` tratta `%`, `_` e `\` come caratteri letterali. I risultati sono ordinati per ID crescente; la pagina contiene `items`, `page`, `size`, `totalElements` e `totalPages`.

Ogni `AdminUserItem` espone `id`, `nickname`, `email`, `role`, `rankingPoints`, `iconUrl`, `registrationDate` e `deleted`. `registrationDate` deriva da `users.registration_date`; gli account cancellati sono esclusi salvo `includeDeleted=true`.

Il PATCH riceve `{"role":"ADMIN"}` o `{"role":"USER"}`. `userId` deve essere positivo; body mancante, ruolo vuoto o diverso dai due codici ammessi restituisce `400`. Account inesistente o cancellato restituisce `404`. La modifica del proprio ruolo e la retrocessione dell'ultimo amministratore attivo restituiscono `409`; una richiesta che mantiene il ruolo corrente è un no-op e restituisce il profilo attuale.

Il DELETE restituisce `404` se l'account manca o è già cancellato e `409` se la cancellazione rimuoverebbe l'ultimo amministratore attivo. L'operazione non elimina fisicamente l'account. Il servizio F01 esegue nella stessa transazione il soft delete, la revoca dei token, la rimozione dei token di recupero e il cleanup di amicizie, premi e scambi aperti. Il `DELETE /api/auth/users/{userId}` F01 mantiene il proprio contratto distinto; questo endpoint amministrativo aggiunge la protezione dell'ultimo ADMIN.

Verifica del **2026-12-09**: `./mvnw test-compile` è terminato con `BUILD SUCCESS`; `./mvnw -Dtest=AdminUserControllerDatabaseTests test` ha superato **4 test** senza fallimenti, errori o casi saltati. Java 21.0.13.1 e PostgreSQL 18.7 in un container temporaneo isolato; Flyway ha validato le **16 migrazioni esistenti** fino a V19. Verificati autorizzazione, ricerca/filtro/paginazione, ruoli, auto-modifica, ultimo ADMIN e cancellazione Bearer senza CSRF. [Test d'integrazione](../../springboot_app/app/src/test/java/webapp/auth/AdminUserControllerDatabaseTests.java). La suite completa e il client non sono stati verificati.

Allineamento documentale del **2026-12-10**: corretti riepiloghi di seed, acquisto, mercy pesato, profili slot e scritture F04 in base ai sorgenti. Nessuna nuova verifica backend o DB.

ID: F10 · Perimetro: confermato; specifica in approfondimento.
Implementazione: API CRUD dei cataloghi carte e pacchetti disponibili; la gestione utenti è implementata nel perimetro F01.
Fonte: traccia, risposte e chiarimenti del gruppo; le decisioni note sono riportate sotto.
Fonte dell'approfondimento: regolamento Versione 2.1, proposta per il prototipo e le prove di bilanciamento; integrazione documentale approvata, regole definitive da confermare.
Ultimo aggiornamento significativo F10 il **2026-11-30**: il contratto F10 è allineato al backend consolidato. `./mvnw test` ha superato **633 test** senza fallimenti, errori o casi saltati su PostgreSQL 18.7 isolato, applicando le 14 migrazioni allora correnti; la classe d'integrazione carte ha inoltre superato 13 test mirati. Il **2026-11-26** sono state confermate visibilità e riconciliazione del CRUD pacchetti F03; il **2026-11-24** 244 test e il JAR avevano verificato il CRUD pacchetti/artwork su PostgreSQL 18.7 isolato, con [ambito e limiti](acquisto-pacchetti.md#tipi-e-probabilità-degli-artwork). Le decisioni su permessi, dati e regolamento sono documentate nelle sezioni pertinenti. Altre funzioni di backoffice restano da verificare. L'aggiornamento F01 utenti e la verifica relativa sono del **2026-12-09**.
Fonte dati: [specifica canonica v1.1](Database/database-schema-v1.1.md#dettaglio-struttura-delle-carte).

Aggiornamento del **2026-11-21**: importate le API CRUD del catalogo da `feature/api-collezione-catalogo`; 8 test API superati il 2026-11-21 su JDK 21.0.11/PostgreSQL 18.6 isolato; JAR prodotto. Le prove non verificano il browser o le nuove immagini Compose.

## Obiettivo e decisioni note

- Dal **2026-11-13**, `ADMIN` può usare `DELETE /api/auth/users/{userId}` per cancellare account attraverso F01. Dal **2026-12-09**, `DELETE /api/admin/users/{userId}` applica inoltre il vincolo di conservare almeno un amministratore attivo. Entrambi usano il flusso transazionale descritto nel [contratto di cancellazione account](accesso-utenti.md#cancellazione-account).
- In [F13](amicizie.md#attori-autorizzazioni-e-precondizioni), `ADMIN` gestisce soltanto le proprie richieste e amicizie, con gli stessi permessi di `USER`; nessuna rotta di eliminazione amministrativa delle relazioni altrui è prevista. Il potere distinto di cancellare account F01 non concede privilegi sulle amicizie. La pulizia F13/F06 al soft delete è integrata nella transazione di cancellazione account; non è una modifica diretta delle relazioni da parte dell'amministratore.
- Backoffice per il catalogo delle carte e dei pacchetti.
- Prezzo e configurazione del singolo pacchetto sono gestibili dal backoffice; ogni offerta contiene una sola unità, secondo il contratto canonico F03.
- Le operazioni F10 descritte in questa pagina sono riservate ad `ADMIN`; `USER` non può accedere a `/api/admin/**`. I permessi per eventuali altre operazioni di backoffice restano **DA DEFINIRE**. [Ruoli F01](accesso-utenti.md#attori-autorizzazioni-e-precondizioni).
- Il namespace `/api/admin/**` richiede il ruolo `ADMIN` per tutti i metodi HTTP. La regola di sicurezza è stata corretta il **2026-11-12**, su richiesta dell’utente di verificare le restrizioni amministrative in `SecurityConfiguration.java`. Sono disponibili le scritture carte F04/F10 e il CRUD pacchetti F03.

I pacchetti richiedono la FK diretta `id_artwork_pull_rates` e restituiscono la configurazione in sola lettura; valori, campi e gestione delle configurazioni sono nel [contratto F03](acquisto-pacchetti.md#tipi-e-probabilità-degli-artwork). Le probabilità artwork restano in sola lettura; i profili slot hanno invece API di lettura e creazione, descritte sotto, senza modifica o cancellazione via HTTP.

## Cataloghi, vincoli e cancellazione

- Gli ID autonomi di utenti, ruoli, carte, tipi, fazioni, rarità, espansioni, parole chiave, pacchetti e configurazioni sono `int` auto-incrementali. `CARDS_ARTS.id_art` è anch'esso generato e univoco; le FK sono intere senza sequenze autonome. Non si deducono permessi dal valore numerico del ruolo.
- `CARD_TYPES.code` è obbligatorio univoco; i filtri dei pacchetti usano i codici dei cataloghi. Carta e arte sono distinte e vincolate tramite `(id_card, id_art)`. Ogni carta ha al massimo una lista JSONB di parole chiave, con ID interi annidati validati dal backend e range nullable in `KEYWORDS`.
- `PACKS` conserva configurazione, filtri, descrizione JSONB e `pack_price int`; V13/V14 definiscono schema e slot, V16 inizializza nove prodotti acquistabili e quattro profili. Catalogo, CRUD, acquisto e apertura sono implementati secondo il [contratto F03](acquisto-pacchetti.md#catalogo-implementato-migrazione-e-api). Il prezzo usa Scaglie (`cobalt_shards`); `INVENTORY` distingue Scaglie, Nuclei Rift (`rift_cores`) e Rotami (`scraps`), senza conversioni o accrediti amministrativi impliciti. Ogni offerta contiene una sola unità di un pacchetto.
- `PACKS.mercy_threshold` e `PACKS.mercy_rarity` abilitano mercy quando entrambi sono non nulli; `mercy_slot_pull_type`, aggiunto da V16, seleziona un profilo pesato facoltativo per l’ultimo slot. Senza profilo resta la sostituzione a rarità esatta. `USER_MERCY` conserva soltanto utente, pacchetto e contatore. Reset, filtri, momento della garanzia e riconciliazione PUT/DELETE sono definiti nel [contratto canonico mercy](acquisto-pacchetti.md#mercy-sulle-aperture).
- `ROUND_CONFIGURATIONS` definisce destinazioni univoche, parametri positivi e limiti di energia totale e numero di carte. L'immutabilità è una politica applicativa; valori iniziali e altre regole restano aperti. I cataloghi delle missioni hanno `is_deleted` e `progression_required > 0`; premi e comportamento dopo cancellazione logica restano da definire, senza attribuire nuovi permessi amministrativi.
- Decisione dell’utente del **2026-11-30**, implementata: nella prima versione F06 cancellazioni carte e sostituzioni arti vengono rifiutate con `409` se esistono riferimenti in annunci/trattative aperti non scaduti, incluse le carte soltanto richieste e i pubblici senza hold. Restano i rifiuti correnti per carte in collezioni o mazzi. Il controllo e nuove offerte si coordinano tramite guard catalogo esclusivo/condiviso. Nessun annullamento o conversione automatici, né nuovi privilegi sugli annunci altrui; invalidazione forzata e conversione rinviate a una futura estensione. [Contratto F06](scambi-mercato.md#operazioni-esterne-e-invalidazione-forzata).
- `NOTIFICATIONS` usa FK intere per mittente e destinatario, messaggio obbligatorio e stato `new`, `read` o `archived`. Invii di massa e regali richiedono autorizzazione backend e aggiornamenti economici separati dalla notifica.

## Separazione dei servizi

F04 mantiene catalogo e collezione in package separati. `CardCatalogService` gestisce la consultazione; `CardManagementService` gestisce le scritture F10; `CollectionService` espone letture e modifica della scambiabilità della variante posseduta dal principal, secondo [F04](collezione-carte.md#contratto-http-condiviso). Il controllo `ADMIN` è applicato dal namespace `/api/admin/**`.

## API utenti amministrative implementate

Le rotte utente richiedono Bearer JWT e ruolo `ADMIN`; senza autenticazione rispondono `401`, con ruolo `USER` rispondono `403`. Per paginazione, filtri, campi risposta e vincoli di modifica si applica il contratto F01 descritto sopra. Una contesa con una modifica concorrente dei ruoli è serializzata sulla riga del ruolo `ADMIN`; questo coordinamento non introduce schema o migrazioni.

## API amministrative dei cataloghi implementate

Aggiornamento del **2026-12-09**: lookup di catalogo, gestione di espansioni/rarità e profili slot, lettura degli effetti e assegnazione degli effetti alle carte. Le API continuano a usare lo schema esistente, senza nuove migrazioni.

Le rotte richiedono Bearer JWT e ruolo `ADMIN`; senza autenticazione rispondono `401`, con ruolo `USER` rispondono `403`.

| Metodo e percorso | Comportamento | Esito |
| --- | --- | --- |
| `POST /api/admin/cards` | Crea una carta con le varianti indicate | `201` con dettaglio F04 e header `Location` |
| `POST /api/admin/cards/import` | Importa nuove carte da multipart CSV in una sola transazione, secondo il [contratto dedicato](importazione-carte-csv.md) | `201` con conteggio e ID ordinati |
| `PUT /api/admin/cards/{cardId}` | Sostituisce la definizione e le varianti di una carta attiva non utilizzata | `200` con dettaglio F04 |
| `DELETE /api/admin/cards/{cardId}` | Cancella logicamente una carta attiva non utilizzata | `204` |
| `GET /api/admin/catalog-lookups` | Restituisce fazioni, tipi, rarità ed espansioni attive per i form amministrativi | `200` con `{factions, types, rarities, expansions}` di `CardReference` |
| `GET /api/admin/expansions` | Elenca le espansioni attive | `200` con ID, codice, nome e metadati disponibili |
| `POST /api/admin/expansions` | Crea un’espansione | `201` con `CardReference`; `409` per codice o nome duplicato |
| `GET /api/admin/rarities` | Elenca le rarità attive in ordine di `orderIndex`, poi ID | `200` con ID, codice, nome e `orderIndex` |
| `POST /api/admin/rarities` | Crea una rarità; se `orderIndex` manca usa il massimo attuale più uno | `201` con rarità; `409` per codice o nome duplicato |
| `GET /api/admin/slot-pull-types` | Elenca tutti i profili, inclusi quelli non associati a pacchetti, con le probabilità per rarità | `200` con `SlotPullType[]` |
| `POST /api/admin/slot-pull-types` | Crea atomicamente un profilo e le sue probabilità | `201` con `SlotPullType`; `400` per rarità inattive/duplicate o somma diversa da `100.0000` |
| `GET /api/admin/effects` | Elenca effetti e specifiche dei parametri supportati dal motore | `200` con `EffectDefinition[]` |

La lettura delle carte riusa `GET /api/cards` e `GET /api/cards/{cardId}` del contratto [F04](collezione-carte.md): ricerca e dettaglio espongono soltanto carte attive. Non esiste un endpoint GET amministrativo duplicato. Le operazioni di scrittura delle carte sono riservate ad `ADMIN`.

Il payload carta comprende `effects`, facoltativo e sostituito integralmente da PUT insieme alle varianti artwork. Ogni elemento contiene `effectId`, `parameters` (oggetto JSON, predefinito `{}`) e `executionOrder` facoltativo; se assente, l’ordine è quello 1-based della lista. GET catalogo, dettaglio, POST e PUT includono `effects` ordinati per `executionOrder`, ciascuno con ID dell’associazione, `effectId`, codice, descrizione, parametri e ordine.

POST e PUT ricevono `name`, `description`, `typeId`, `energyCost`, `power`, `rarityId`, `attack`, `defense`, `factionId`, `expansionId`, `artworks` ed `effects`. `name` è obbligatorio e non vuoto; `artworks` è obbligatorio e può essere vuoto. Ogni variante contiene `artCode` obbligatorio, con uno dei soli valori esatti `STANDARD`, `EXTENDED_ART`, `FULL_ART`, `ALTERNATE_ART`, e `imageUrl` facoltativo. Il backend e il `CHECK` SQL rifiutano gli altri codici; una carta ha al massimo una variante per tipo. Showcase ed effetti speciali sovrapposti sono esclusi. Gli ID di riferimento facoltativi devono essere positivi e riferirsi a voci esistenti non cancellate.

Gli effetti assegnabili sono quelli con codice riconosciuto dal registro esplicito del motore. `ATTACK_BONUS` e `FIRST_EXCHANGE_ATTACK_BONUS` accettano `amount` intero; `STARTING_DEFENSE_MODIFIER` accetta `amount` intero e `minimum` intero positivo facoltativo (default 1); `ATTACK_BONUS_AGAINST_FACTIONS` accetta `amount` positivo e `factions` array non vuoto di enum distinti; `ATTACK_BONUS_WHEN_ENERGY_EQUAL` accetta `amount` positivo; `ATTACK_BONUS_WHEN_DEFENSE_LOW` accetta `amount` e `threshold` positivi; `MINIMUM_ATTACK` accetta `minimum` positivo. Parametri mancanti, extra, con tipo errato o non supportati restituiscono `400`. Il database conserva la configurazione JSONB; attivazione, durata e bersaglio restano determinati dall’handler Java, non da campi SQL `trigger` o `target`.

Le rarità aggiuntive sono utilizzabili nel catalogo e nei profili. F05 applica gli intervalli di potenza e i limiti di composizione specifici solo ai quattro codici storici; rarità nuove non hanno un intervallo o una quota specifica approvati e restano soggette ai limiti complessivi del mazzo. Nel mercy F03, i codici non storici hanno fallback di ordinamento successivo a `LEGENDARY`; le regole di bilanciamento per rarità ulteriori restano da definire.

Parametri non validi, riferimenti sconosciuti e codici arte duplicati producono `400`; carta assente o cancellata produce `404` su PUT/DELETE; URL immagine duplicati e carte già presenti in collezioni o mazzi producono `409`. PUT e soft-delete sono quindi rifiutati per carte in uso; il rifiuto non modifica definizione, varianti o riferimenti. Riferimenti nelle offerte originali o correnti di annunci/trattative aperti non scaduti producono `409 CATALOG_IN_USE_BY_TRADE`, anche se soltanto richiesti e senza hold. PUT/DELETE acquisiscono il lock della carta nella transazione. Una carta cancellata logicamente non è ripristinabile tramite API. La conversione delle copie e la pulizia dei futuri scambi non sono implementate da queste rotte. Le risposte di dettaglio seguono [F04](collezione-carte.md#risposta-catalogo).

Per i pacchetti, la lettura riusa `GET /api/packs` e `GET /api/packs/{packId}` del contratto [F03](acquisto-pacchetti.md#catalogo-implementato-migrazione-e-api): `ADMIN` vede tutti i pacchetti, inclusi quelli non acquistabili; `USER` vede soltanto quelli acquistabili. Non esistono GET amministrative duplicate. PUT conserva le quantità possedute e resetta i progressi mercy eliminando le righe relative; DELETE rimborsa ogni quantità al prezzo corrente in `cobalt_shards` e rimuove i riferimenti nella stessa transazione. Payload, transazione ed errori sono definiti nel contratto F03.

## Riferimenti alla proposta di regolamento

- Il catalogo delle carte dovrà considerare, dopo la conferma delle regole, i concetti descritti nelle sezioni su [energia e punti potenza](../Digital/regolamento-base.md#3-energia-e-punti-potenza), [caratteristiche delle creature](../Digital/regolamento-base.md#5-caratteristiche-delle-creature), [fazioni](../Digital/regolamento-base.md#6-fazioni) ed [equipaggiamenti](../Digital/regolamento-base.md#7-equipaggiamenti).
- Questi riferimenti sono requisiti di dominio proposti, non uno schema dati o un contratto amministrativo approvato. Statistiche, costi delle carte ed effetti precisi degli equipaggiamenti restano da definire nella documentazione Digital.

## Verifica della protezione del namespace

Il **2026-11-12**, `mvnw.cmd -o -Dtest=SecurityConfigurationTests test` ha superato 21 casi sulla copia di lavoro con Java 21: accesso consentito ad `ADMIN`, rifiuto con `403` per `USER` e con `401` senza autenticazione, per `GET`, `HEAD`, `POST`, `PUT`, `PATCH`, `DELETE` e `OPTIONS`. I [test della catena di sicurezza](../../springboot_app/app/src/test/java/webapp/auth/SecurityConfigurationTests.java) usano un controller di prova e identità simulate; non verificano l’emissione dei JWT, il database o funzionalità amministrative reali.

## Da definire

- Matrice dei permessi e operazioni consentite su cataloghi già utilizzati.
- Eventuali altre funzioni amministrative.
- Compatibilità e versionamento delle modifiche con mazzi, partite e flussi futuri, in coordinamento con F03, F05, F06 e F07.
- Altri endpoint amministrativi oltre a quelli utenti F01 e catalogo F03/F10; eventuali nuove regole di riconciliazione oltre al contratto F03 corrente.

## Fuori dal perimetro F10

- Il comportamento dell'interfaccia amministrativa è documentato nell'area FrontEnd.
- Gestione utenti e ruoli F01, documentata separatamente e non parte del perimetro F10.
- Accrediti manuali di risorse o saldi.
- CRUD HTTP delle probabilità artwork: il catalogo pacchetti referenzia configurazioni esistenti in sola lettura.

## Collegamenti

- [Interfaccia backoffice](../FrontEnd/gestione-amministrativa.md)
- [Accesso](accesso-utenti.md)
- [Offerte di pacchetti](acquisto-pacchetti.md)
- [Carte e identità](../Digital/lore-identita-carte.md)
- [Regolamento Versione 2.1](../Digital/regolamento-base.md)
- [Catalogo e collezione F04](collezione-carte.md)
- [Schema dati v1.1](Database/database-schema-v1.1.md)
- [Mazzi](gestione-mazzi.md)
- [Sfide](sfide-simulazione.md)
- [Indice BackEnd](README.md)
