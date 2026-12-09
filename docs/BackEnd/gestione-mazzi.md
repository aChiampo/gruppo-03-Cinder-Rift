# Gestione e validazione dei mazzi

Aggiornamento F01/F04/F05/D03 del **2026-12-09**: la registrazione crea un `Starting Deck` completo e già sfidabile, con 30 copie possedute e potenza totale 45. I gruppi iniziali di cinque creature assegnati a ROUND3 e ROUND5 vengono scambiati: le cinque creature da 2 punti passano a ROUND3 e quelle da 1 punto a ROUND5. Gli altri round e gli equipaggiamenti in EQUIPMENT restano invariati. La [dotazione iniziale F01](accesso-utenti.md#dotazione-iniziale-f01f04f05d03--2026-12-09) definisce lista, ordine e atomicità. Creazione e validazione completa usano `DeckService`; le API F05 restano invariate.

- Aggiornamento backend del **2026-12-05**: `decks.name` è modificabile in creazione, sostituzione `PUT` e rinomina `PATCH`; V3 è stata modificata direttamente per vincolo esplicito, senza aggiungere file SQL. I database che hanno già applicato V3 richiedono un piano separato di riallineamento Flyway prima del deploy: non usare `repair` per nascondere la differenza di checksum.
- ID: F05 · Perimetro: confermato; specifica in approfondimento.
- Implementazione: persistenza, validazione e API REST backend implementate; [editor React con collezione visiva F04](../FrontEnd/gestione-mazzi.md) disponibile. Responsabile: DA DEFINIRE (Software Developer).
- Ultimo aggiornamento documentale **2026-12-05**, su richiesta dell’utente: `decks.name`, creazione/PUT/PATCH e validazione del nome implementati; 50 test backend mirati superati su PostgreSQL 18.7 isolato. Restano valide le evidenze storiche: il **2026-12-02**, stato del guard catalogo e risposte `503` allineati a `DeckService`, `TransactionLocks` e `LockExceptionHandler`; il **2026-11-30**, collegamento alla primitiva catalogo F06 implementato; il **2026-11-27**, allineamento alla riscrittura dello schema V3 e del seed V5 con ID generati. Il **2026-11-20** risale il completamento approvato dall'utente delle regole V2.1 nel validatore condiviso F05/F07; energia per carta e potenza per destinazione restano quelle confermate il 2026-11-18.
- Branch documentale richiesto: `docs/f05-deck-validation-v2`.

Fonti: richiesta e pseudocodice dell'utente del 2026-10-28, aggiornamento del modello e chiarimenti su configurazione, assenza di revisioni e retry del 2026-10-29; [regolamento Versione 2.1](../Digital/regolamento-base.md), sezioni 2–4, 7, 8 e 15, e richiesta di allineamento del 2026-11-02; [specifica canonica della base di dati v1.1](Database/database-schema-v1.1.md#dettaglio-struttura-delle-carte), fonte corrente di strutture, identificativi e vincoli.

Evidenza storica dei dati iniziali del **2026-11-16**, su richiesta dell’utente: V5 importa 30 carte CR01 e un’arte `default` per carta; V6 assegna una copia per carta all’utente dimostrativo. Quell’importazione conservava i valori originali del CSV e i limiti V4 allora disponibili; la correzione del 2026-11-18 è descritta sotto. Le nuove colonne del catalogo sono persistite ma non aggiunte ai payload F05. [Mapping, assunzioni e procedura](../../springboot_app/app/README.md#set-iniziale-e-utente-dimostrativo-f01f05).

## Riepilogo API

| Method | Path | Auth required | Purpose | Success Status | Error Statuses |
| --- | --- | --- | --- | --- | --- |
| `GET` | `/api/users/me/decks` | Bearer JWT | Elenca i mazzi del chiamante con validazione live | `200` | `401`, `503` |
| `POST` | `/api/users/me/decks` | Bearer JWT | Crea una bozza con eventuali copie iniziali | `201` | `400`, `401`, `404`, `503` |
| `GET` | `/api/decks/{deckId}` | Bearer JWT | Legge un mazzo di proprietà con copie e validazione live | `200` | `400`, `401`, `404`, `503` |
| `PUT` | `/api/decks/{deckId}` | Bearer JWT | Sostituisce copie e stato sfidabile in modo atomico | `200` | `400`, `401`, `404`, `503` |
| `PATCH` | `/api/decks/{deckId}` | Bearer JWT | Rinomina un mazzo di proprietà senza modificare le copie | `200` | `400`, `401`, `404`, `503` |
| `DELETE` | `/api/decks/{deckId}` | Bearer JWT | Elimina un mazzo di proprietà | `204` | `400`, `401`, `404`, `503` |

Per distinguere Bearer e CSRF e per consultare OpenAPI, vedere la [guida autenticazione e header F01](accesso-utenti.md#guida-autenticazione-header-e-openapi). Queste rotte non richiedono cookie CSRF o header `X-XSRF-TOKEN`.

L'integrazione documentale è approvata; la proposta di riferimento è ora la V2.1, mentre regole definitive e bilanciamento restano da confermare. Le decisioni aggiornate dall'utente il 2026-10-29 prevedono una PK autonoma `DECKS_CARDS.id`, una destinazione testuale `ROUND1` … `ROUND5` oppure `EQUIPMENT` e nessuna quantità per riga. Questo modello sostituisce la precedente PK composta e risolve la rappresentazione delle due copie nello stesso round e del gruppo equipaggiamenti. Le migrazioni V3/V4 e le API backend implementate sono descritte sotto. I test coprono le rotte e le regole iniziali, ma non costituiscono verifica completa della funzionalità o del bilanciamento.

## Implementazione backend disponibile

Verifica storica del **2026-11-20**: suite completa applicativa con **212 test** superati, zero fallimenti/errori/saltati, JAR prodotto. Coperti i nuovi limiti condivisi, snapshot F07 e migrazione V9 su PostgreSQL 18.6 isolato. [Report con ambiente, comandi, copertura e limiti](https://github.com/aChiampo/gruppo-03-Cinder-Rift/blob/73ad701a20b4fbd3e540689e92b5569a4c1e4da0/docs/report/2026-11-20-orchestrazione-pve.md). L'evidenza del 2026-11-18 sotto è precedente a questo completamento.

Verifica storica del **2026-11-18** sulla copia di lavoro con gli obiettivi Maven `clean verify`, usando il POM corrente con directory di build isolata `target/f05-verification`, Java **21.0.11** e PostgreSQL **18.6** in un container di prova dedicato. Superati **135 test**, con zero fallimenti, errori o casi saltati; JAR prodotto. Coperti soglie inclusive, copie ripetute, costi mancanti o negativi, controlli indipendenti, overflow, isolamento delle destinazioni, errori HTTP e conservazione delle righe dopo rifiuto. Verificati installazione V1–V6 su uno schema vuoto con V3/V4 aggiornate, limiti iniziali, vincoli positivi ed esecuzioni successive senza ulteriori migrazioni. Bilanciamento e integrazione React restano da verificare.

Verifica storica del **2026-11-13** sulla copia con base `97200d9`, con **118 test** superati nella suite completa su PostgreSQL **18.6**, inclusi controller e servizio mazzi; JAR prodotto. [Ambiente, correzioni e limiti](https://github.com/aChiampo/gruppo-03-Cinder-Rift/blob/6208de547e9c1d6d69a9021e0d0ef1a2add9beba/docs/report/2026-11-13-revisione-stato-sviluppo.md). Le evidenze di 70 test riportate sotto precedono quella revisione.

Il package `webapp.deck` usa `JdbcClient`, record Java, Jakarta Bean Validation e transazioni Spring. `DeckRepository` esegue CRUD su `decks` e sulle singole righe `decks_cards`; ogni lettura o mutazione di un mazzo è vincolata al proprietario autenticato, con lock della riga utente e poi del mazzo per le operazioni di scrittura. `CardCatalogRepository` carica carte, arti, configurazioni e copie possedute. `DeckService` coordina le operazioni; la cancellazione del mazzo usa la cascata FK prevista da V3. `DeckController` espone le rotte riportate sotto, risolvendo l'identità esclusivamente da `@AuthenticationPrincipal UserProfile`; non è persistito un flag di validità.

`DeckValidator` raccoglie i bean `DeckValidationRule` e restituisce esito, errori, avvisi e riepilogo. Sono implementati controlli strutturali, esistenza di carte e arti attive, compatibilità tipo/destinazione, possesso per variante, conteggio, energia per carta e potenza aggregata per destinazione, nonché la composizione di 30 copie (25 creature, 5 equipaggiamenti e 5 creature per ciascun round). L'incompletezza è un avviso per le bozze e un errore quando si richiede la validità completa; solo un mazzo valido può essere reso `is_challengeable`.

Aggiornamento del **2026-11-20**, approvato dall'utente durante F07: `CompositionLimitsRule` completa il validatore condiviso con budget indipendenti 65/10, fasce di potenza per rarità, quote di rarità e limiti di copie V2.1 descritti sotto. I limiti di copie aggregano le varianti e tutte le destinazioni: massimo 2 per creatura e 1 per equipaggiamento. I minimi di comuni sono avvisi per le bozze e diventano errori nella validazione completa; i massimi restano sempre errori. I nuovi codici sono `INVALID_RARITY`, `RARITY_POWER_OUT_OF_RANGE`, `CARD_COPY_LIMIT_EXCEEDED`, `CREATURE_POWER_LIMIT_EXCEEDED`, `EQUIPMENT_POWER_LIMIT_EXCEEDED`, `CREATURE_COMMON_MINIMUM_NOT_MET`, `EQUIPMENT_COMMON_MINIMUM_NOT_MET`, `CREATURE_RARITY_LIMIT_EXCEEDED` e `EQUIPMENT_RARITY_LIMIT_EXCEEDED`. Queste regole valgono anche per F07 senza duplicazione nel motore e non approvano il bilanciamento definitivo.

Dal **2026-11-27** V3 definisce lo schema completo delle carte e V5 inserisce direttamente fazioni corrette, energia 0 per i cinque equipaggiamenti e arti `STANDARD`. Dal **2026-11-30** V5 include anche 30 carte CR02 e 30 CR03 con energia 0 per tutti gli equipaggiamenti. Gli ID sono generati da PostgreSQL, senza dipendere dai numeri del seed. V9/V10 sono rimosse; la catena combinata è V1–V8, V11–V16 e V18 su database nuovo. V12 aggiunge PvP e storico senza cambiare i payload F05; V13/V14 implementano F03; V15 crea il ledger premi F07/F08, V16 il seed commerciale con mercy pesato e V18 lo schema F06. I payload F05 restano invariati. [Verifica storica del cleanup: 263 test backend e 51 del motore](../../springboot_app/app/README.md#verifica-storica-pre-v12-della-riscrittura-del-2026-11-27). Per F07 l'utente ha scelto una transazione breve `REPEATABLE READ` per validazione e snapshot, conclusa prima della chiamata remota; F06 introduce il guard catalogo comune e i lock non attendenti nei flussi F05/F06/F10.

Il guard condiviso del catalogo usa, su approvazione dell’utente del **2026-11-30**, un advisory lock PostgreSQL di transazione secondo il [protocollo comune](Database/database-schema-v1.1.md#protocollo-transazionale-comune); è implementato in [DeckService](../../springboot_app/app/src/main/java/webapp/deck/DeckService.java) tramite `TransactionLocks.catalogUse()`. Le letture HTTP con validazione live acquisiscono il guard condiviso; le scritture lo acquisiscono prima del lock esclusivo utente e, per modifica o cancellazione, del mazzo. I tentativi non attendenti incompatibili restituiscono `503 TEMPORARILY_UNAVAILABLE`, senza retry automatico. Il lock utente non sostituisce il guard catalogo. Dal **2026-11-18**, `DestinationLimitsRule` confronta ogni `CARDS.energy_cost` con `max_card_energy` e la somma di `CARDS.power` per destinazione con `max_round_power`, includendo tutte le copie e ammettendo l’uguaglianza. Costi mancanti o negativi producono `INVALID_ENERGY_COST` o `INVALID_POWER_COST`; i due controlli sono indipendenti. Il superamento dell’energia produce `CARD_ENERGY_LIMIT_EXCEEDED` con ambito carta; quello della potenza produce `DESTINATION_POWER_LIMIT_EXCEEDED` con ambito round. V4 inizializza cinque carte per destinazione, energia uguale a `round_number`, potenza 14 per `ROUND1`–`ROUND5` e 10 per `EQUIPMENT`, la cui energia è 6. Le configurazioni correnti sono lette dal database. `summary.energyByDestination` espone il totale descrittivo dell’energia. La [procedura di aggiornamento](../../springboot_app/app/README.md#aggiornamento-dei-limiti-f05-del-2026-11-18) descrive la ricreazione del database tramite il reset dei volumi Docker Compose scelto dall’utente.

## API HTTP implementate

Tutte le rotte richiedono un bearer JWT valido e usano l'ID di `UserProfile` come unica identità del proprietario. Il client non invia `ownerId` o `userId`. Le rotte non richiedono CSRF. Ogni oggetto in `entries` rappresenta una singola copia; ripetere una carta crea copie distinte.

I body usano `Content-Type: application/json`. `DeckEntryRequest` ha i campi `cardId` (intero positivo), `cardArtId` (intero positivo) e `destination` (stringa non blank). Non inviare `entryId`: gli ID delle righe salvate sono assegnati dal server. La validità live viene ricalcolata a ogni lettura; non è memorizzata nel database.

#### `GET /api/users/me/decks`

Non ha body. `200 OK` restituisce una lista (vuota se non ci sono mazzi); ciascun elemento usa i campi di `DeckListItemResponse`:

```json
[
  {
    "id": 8,
    "ownerId": 12,
    "name": "Mazzo principale",
    "isChallengeable": false,
    "cardCount": 1,
    "validation": {
      "valid": true,
      "errors": [],
      "warnings": [
        {
          "code": "CREATURE_COUNT_INCOMPLETE",
          "scope": "creatures",
          "message": "Expected 25 creatures but found 1",
          "cardId": null,
          "cardArtId": null,
          "destination": null,
          "severity": "WARNING"
        },
        {
          "code": "EQUIPMENT_COUNT_INCOMPLETE",
          "scope": "equipment",
          "message": "Expected 5 equipment but found 0",
          "cardId": null,
          "cardArtId": null,
          "destination": "EQUIPMENT",
          "severity": "WARNING"
        },
        {
          "code": "CARD_COUNT_INCOMPLETE",
          "scope": "round",
          "message": "Expected 5 round but found 1",
          "cardId": null,
          "cardArtId": null,
          "destination": "ROUND1",
          "severity": "WARNING"
        },
        {
          "code": "CARD_COUNT_INCOMPLETE",
          "scope": "round",
          "message": "Expected 5 round but found 0",
          "cardId": null,
          "cardArtId": null,
          "destination": "ROUND2",
          "severity": "WARNING"
        },
        {
          "code": "CARD_COUNT_INCOMPLETE",
          "scope": "round",
          "message": "Expected 5 round but found 0",
          "cardId": null,
          "cardArtId": null,
          "destination": "ROUND3",
          "severity": "WARNING"
        },
        {
          "code": "CARD_COUNT_INCOMPLETE",
          "scope": "round",
          "message": "Expected 5 round but found 0",
          "cardId": null,
          "cardArtId": null,
          "destination": "ROUND4",
          "severity": "WARNING"
        },
        {
          "code": "CARD_COUNT_INCOMPLETE",
          "scope": "round",
          "message": "Expected 5 round but found 0",
          "cardId": null,
          "cardArtId": null,
          "destination": "ROUND5",
          "severity": "WARNING"
        },
        {
          "code": "DECK_COUNT_INCOMPLETE",
          "scope": "deck",
          "message": "Expected 30 deck but found 1",
          "cardId": null,
          "cardArtId": null,
          "destination": null,
          "severity": "WARNING"
        }
      ],
      "summary": {
        "totalCards": 1,
        "creatureCount": 1,
        "equipmentCount": 0,
        "cardCountByDestination": {"ROUND1": 1},
        "energyByDestination": {"ROUND1": 1}
      }
    }
  }
]
```

#### `POST /api/users/me/decks`

Il body è facoltativo; se presente, `name` è facoltativo e `entries` è facoltativo, può essere vuoto o omesso. `name` viene sottoposto a `trim()`, deve contenere da 1 a 60 caratteri; se assente o `null`, il valore è `Mazzo`. Ogni elemento deve avere questa struttura:

```json
{
  "name": "Mazzo principale",
  "entries": [
    {"cardId": 17, "cardArtId": 41, "destination": "ROUND1"}
  ]
}
```

Il server crea sempre una bozza con `isChallengeable: false`. `201 Created` restituisce `DeckDetailsResponse` come mostrato per `GET /api/decks/{deckId}`. Una bozza incompleta è salvabile e riporta le mancanze in `validation.warnings`; errori di regola diversi dalla sola incompletezza impediscono il salvataggio con `400`.

#### `GET /api/decks/{deckId}`

Non ha body; `deckId` deve essere un intero positivo. `200 OK` restituisce `DeckDetailsResponse`:

```json
{
  "id": 8,
  "ownerId": 12,
  "name": "Mazzo principale",
  "isChallengeable": false,
  "entries": [
    {"entryId": 101, "cardId": 17, "cardArtId": 41, "destination": "ROUND1"}
  ],
  "validation": {
    "valid": true,
    "errors": [],
    "warnings": [
      {
        "code": "CREATURE_COUNT_INCOMPLETE",
        "scope": "creatures",
        "message": "Expected 25 creatures but found 1",
        "cardId": null,
        "cardArtId": null,
        "destination": null,
        "severity": "WARNING"
      },
      {
        "code": "EQUIPMENT_COUNT_INCOMPLETE",
        "scope": "equipment",
        "message": "Expected 5 equipment but found 0",
        "cardId": null,
        "cardArtId": null,
        "destination": "EQUIPMENT",
        "severity": "WARNING"
      },
      {
        "code": "CARD_COUNT_INCOMPLETE",
        "scope": "round",
        "message": "Expected 5 round but found 1",
        "cardId": null,
        "cardArtId": null,
        "destination": "ROUND1",
        "severity": "WARNING"
      },
      {
        "code": "CARD_COUNT_INCOMPLETE",
        "scope": "round",
        "message": "Expected 5 round but found 0",
        "cardId": null,
        "cardArtId": null,
        "destination": "ROUND2",
        "severity": "WARNING"
      },
      {
        "code": "CARD_COUNT_INCOMPLETE",
        "scope": "round",
        "message": "Expected 5 round but found 0",
        "cardId": null,
        "cardArtId": null,
        "destination": "ROUND3",
        "severity": "WARNING"
      },
      {
        "code": "CARD_COUNT_INCOMPLETE",
        "scope": "round",
        "message": "Expected 5 round but found 0",
        "cardId": null,
        "cardArtId": null,
        "destination": "ROUND4",
        "severity": "WARNING"
      },
      {
        "code": "CARD_COUNT_INCOMPLETE",
        "scope": "round",
        "message": "Expected 5 round but found 0",
        "cardId": null,
        "cardArtId": null,
        "destination": "ROUND5",
        "severity": "WARNING"
      },
      {
        "code": "DECK_COUNT_INCOMPLETE",
        "scope": "deck",
        "message": "Expected 30 deck but found 1",
        "cardId": null,
        "cardArtId": null,
        "destination": null,
        "severity": "WARNING"
      }
    ],
    "summary": {
      "totalCards": 1,
      "creatureCount": 1,
      "equipmentCount": 0,
      "cardCountByDestination": {"ROUND1": 1},
      "energyByDestination": {"ROUND1": 1}
    }
  }
}
```

Il mazzo mancante e quello di un altro proprietario restituiscono entrambi `404 Not Found`, senza distinguerli:

```json
{
  "type": "about:blank",
  "title": "Not Found",
  "status": 404,
  "detail": "Deck not found",
  "instance": "/api/decks/999"
}
```

#### `PUT /api/decks/{deckId}`

Sostituisce atomicamente tutte le copie e il flag sfidabile. `entries` è obbligatorio e non può essere `null`; ogni elemento segue `DeckEntryRequest`. `isChallengeable` è facoltativo: se omesso o `null`, diventa `false`. `name` è facoltativo; se fornito viene sottoposto a `trim()` e deve contenere da 1 a 60 caratteri, mentre se omesso o `null` il nome corrente resta invariato.

```json
{
  "name": "Mazzo classificato",
  "entries": [
    {"cardId": 17, "cardArtId": 41, "destination": "ROUND1"}
  ],
  "isChallengeable": false
}
```

`200 OK` restituisce `DeckDetailsResponse`. Una bozza può restare incompleta: la sola incompletezza produce warning e non blocca il salvataggio. Se si richiede `"isChallengeable": true`, conteggi, possesso, esistenza/attività di carta e arte, destinazione e limiti configurati devono essere validi; violazioni producono `400` e la sostituzione viene annullata. `isChallengeable` non viene mai attivato su un mazzo invalido.

#### `PATCH /api/decks/{deckId}`

Rinomina il mazzo di proprietà senza sostituire le copie o cambiare `isChallengeable`. Il body richiede `{"name":"Nuovo nome"}`; il valore viene sottoposto a `trim()` e deve essere non blank, non nullo e lungo al massimo 60 caratteri. `200 OK` restituisce `DeckDetailsResponse`. Un mazzo inesistente o di altro proprietario restituisce `404`.

#### `DELETE /api/decks/{deckId}`

Non ha body; `deckId` deve essere un intero positivo. `204 No Content` elimina il mazzo e le sue copie. Non restituisce body. Un mazzo mancante o di altro proprietario restituisce `404`.

#### Errori

Errori di validazione HTTP del body e ID non positivo restituiscono il Problem Detail standard di Spring. Il fallimento delle regole di validazione mazzo restituisce `application/problem+json` con i campi standard RFC 7807 e le proprietà `errors`, `warnings`, `summary`:

```json
{
  "type": "about:blank",
  "title": "Deck validation failed",
  "status": 400,
  "detail": "Deck validation failed",
  "instance": "/api/decks/8",
  "errors": [
    {
      "code": "CREATURE_COUNT_INCOMPLETE",
      "scope": "deck",
      "message": "Expected 25 creatures but found 0",
      "cardId": null,
      "cardArtId": null,
      "destination": null,
      "severity": "ERROR"
    },
    {
      "code": "EQUIPMENT_COUNT_INCOMPLETE",
      "scope": "round",
      "message": "Expected 5 equipment but found 0",
      "cardId": null,
      "cardArtId": null,
      "destination": "EQUIPMENT",
      "severity": "ERROR"
    },
    {
      "code": "CARD_COUNT_INCOMPLETE",
      "scope": "round",
      "message": "Expected 5 round but found 0",
      "cardId": null,
      "cardArtId": null,
      "destination": "ROUND1",
      "severity": "ERROR"
    },
    {
      "code": "CARD_COUNT_INCOMPLETE",
      "scope": "round",
      "message": "Expected 5 round but found 0",
      "cardId": null,
      "cardArtId": null,
      "destination": "ROUND2",
      "severity": "ERROR"
    },
    {
      "code": "CARD_COUNT_INCOMPLETE",
      "scope": "round",
      "message": "Expected 5 round but found 0",
      "cardId": null,
      "cardArtId": null,
      "destination": "ROUND3",
      "severity": "ERROR"
    },
    {
      "code": "CARD_COUNT_INCOMPLETE",
      "scope": "round",
      "message": "Expected 5 round but found 0",
      "cardId": null,
      "cardArtId": null,
      "destination": "ROUND4",
      "severity": "ERROR"
    },
    {
      "code": "CARD_COUNT_INCOMPLETE",
      "scope": "round",
      "message": "Expected 5 round but found 0",
      "cardId": null,
      "cardArtId": null,
      "destination": "ROUND5",
      "severity": "ERROR"
    },
    {
      "code": "DECK_COUNT_INCOMPLETE",
      "scope": "deck",
      "message": "Expected 30 deck but found 0",
      "cardId": null,
      "cardArtId": null,
      "destination": null,
      "severity": "ERROR"
    }
  ],
  "warnings": [],
  "summary": {
    "totalCards": 0,
    "creatureCount": 0,
    "equipmentCount": 0,
    "cardCountByDestination": {},
    "energyByDestination": {}
  }
}
```

I campi `DeckViolation` sono sempre `code`, `scope`, `message`, `cardId`, `cardArtId`, `destination`, `severity`; i valori non applicabili sono `null`. Il contenuto e l'ordine delle violazioni dipendono dal risultato live. Il filtro Bearer risponde `401` con `WWW-Authenticate`; il controller non garantisce un body Problem Detail per i rifiuti del filtro. Il client tratta sia mazzo inesistente sia non appartenente all'utente come `404`, senza possibilità di distinguere i due casi.

I conflitti del guard catalogo o dei lock espliciti vengono gestiti da [LockExceptionHandler](../../springboot_app/app/src/main/java/webapp/locking/LockExceptionHandler.java) con `503`, `application/problem+json` e `code: "TEMPORARILY_UNAVAILABLE"`; la richiesta viene rifiutata senza attesa né scritture parziali.

Verifica mirata dei test MockMvc F05 del **2026-11-13**: `./mvnw -q -Dtest=DeckControllerDatabaseTests test`, eseguito da `springboot_app/app` con PostgreSQL 18.7; esito superato. I test coprono `200`, `201`, `204`, `400`, `401`, `404`, mancato accesso ai mazzi altrui e rollback della sostituzione non valida. L’ultima esecuzione della suite backend completa da `springboot_app/app`, con `./mvnw test`, ha superato **70 test**, senza errori, fallimenti o casi saltati. La verifica non attesta bilanciamento o correttezza dei parametri di gioco; i 70 test non sono stati rieseguiti durante questo aggiornamento documentale.

## Obiettivo, perimetro e dipendenze

Adattare il flusso «aggiunta → raccolta regole e dati → validazione → salvataggio oppure errori» alla V2.1, mantenendo `submitDeck(userId, deckId)` come verifica completa prima dell'utilizzo. Ogni utente può comporre e salvare più mazzi; salvare una bozza incompleta non significa renderla utilizzabile.

Questa pagina approfondisce il riferimento tecnico canonico F05 già esistente. Il precedente aggiornamento del 2026-11-02 resta la fonte delle proposte V2.1. La versione corrente recepisce invece la base di dati v1.1: destinazioni e limiti dei round sono persistiti in `ROUND_CONFIGURATIONS`, mentre le altre regole proposte devono ancora essere concordate. Restano lo pseudocodice descrittivo con l'eccezione preesistente dei commenti in italiano e l'assenza di revisioni/versioni di mazzi e catalogo. Il protocollo di accesso è comune fra servizi. Il precedente allineamento del modello non eseguiva migrazioni o prove applicative; l?implementazione corrente V3/V4 e le verifiche backend sono descritte sopra. Regole di gioco e API ancora proposte restano riconoscibili come tali.

Dipendenze: F01 per l'identità, F04 per il possesso, F06 per gli scambi, F07 per validazione e snapshot prima della partita, F10 per catalogo e regole. Mescolamento, effetti e simulazione spettano a F07. Gli equipaggiamenti formano un gruppo separato: F05 non li assegna a round specifici.


## Requisiti di validazione derivati dalla V2.1

La tabella è una **traduzione tecnica della proposta V2.1**, con energia per carta e potenza per destinazione approvate dall’utente il **2026-11-18** e configurate da V4. Per persistenza, arti e limiti configurabili prevale la specifica della base di dati; il raccordo delle restanti regole di gioco richiede conferma. I valori restano governati dalle [sezioni 2–4 del regolamento](../Digital/regolamento-base.md#2-struttura-del-mazzo). Ogni occorrenza logica vale una copia; i totali si calcolano contando le occorrenze, non gli ID carta distinti. Ogni riga persistita rappresenta una copia, senza campo quantità, e ha un ID autonomo anche quando carta e destinazione coincidono con un'altra riga.

| Ambito | Controllo |
| --- | --- |
| Mazzo | Esattamente 30 carte: 25 creature e 5 equipaggiamenti |
| Creature | Cinque gruppi assegnati ai round 1–5, esattamente 5 carte per gruppo |
| Equipaggiamenti | Un gruppo separato di 5 carte differenti, senza assegnazione al round |
| Energia per carta | `CARDS.energy_cost` ≤ `ROUND_CONFIGURATIONS.max_card_energy`; seed uguale a `round_number`, da 1 a 5 per i round e 6 per `EQUIPMENT` |
| Potenza per destinazione | Somma di `CARDS.power` ≤ `ROUND_CONFIGURATIONS.max_round_power`; seed 14 per ogni round creature e 10 per `EQUIPMENT` |
| Potenza | Totale ≤ 75; creature ≤ 65; equipaggiamenti ≤ 10; ogni gruppo creature ≤ 14 |
| Rarità creature, intero mazzo | Comuni ≥ 13; rare ≤ 8; epiche ≤ 3; leggendarie ≤ 1 |
| Copie creature | ≤ 2 per stessa carta nell'insieme dei cinque gruppi, anche divise fra round |
| Rarità equipaggiamenti | Comuni ≥ 3; rare ≤ 2; epiche ≤ 1; leggendarie = 0 nel primo set |
| Copie equipaggiamenti | ≤ 1 per stessa carta |
| Possesso | Occorrenze per coppia carta/arte in tutte le destinazioni ≤ copie possedute di quella variante; limite copie di gioco aggregato per carta |
| Fazioni | Composizione libera, nessuna quota aggiuntiva |

Nella V2.1 non si applica il precedente limite di un'epica o leggendaria per gruppo creature: più copie epiche e/o leggendarie possono condividere un round se rispettano tutti gli altri vincoli. Restano i massimi di rarità per categoria riportati nelle tabelle della sezione 4 del regolamento: creature epiche ≤ 3 e leggendarie ≤ 1; equipaggiamenti epici ≤ 1 e nessun leggendario nel primo set.

I budget sono massimi indipendenti, non obiettivi esatti: risparmi in una categoria non aumentano il limite dell'altra. La configurazione aggiornata applica una soglia energetica a ogni carta e un budget di potenza alla destinazione. I limiti sono indipendenti e inclusivi. La validazione usa `long` per sommare la potenza di tutte le copie. La potenza è il costo fisso della carta, da caricare dal catalogo, non da dedurre dalla sola rarità. Le fasce V2.1 per carta sono: comune 1–2, rara 2–3, epica 3–4, leggendaria 5; valgono anche per gli equipaggiamenti ammessi.

Soglie energetiche per carta e budget di potenza per destinazione sono implementati per il prototipo con l’approvazione del 2026-11-18. Bilanciamento e restanti regole seguono la [sezione 15](../Digital/regolamento-base.md#15-elementi-da-completare-e-testare). I limiti correnti sono parametri persistiti e configurabili. La restrizione sugli equipaggiamenti leggendari riguarda il primo set: la gestione di eventuali set successivi è **DA DEFINIRE**.

## Attori, autorizzazioni e precondizioni

- `userId` deriva dall'identità autenticata, non da un campo client arbitrario.
- Caricamento e modifica verificano `DECKS.id_user == userId`. Identità assente richiede autenticazione; mazzo inesistente o non autorizzato restituisce `404 Not Found` prima di esporre composizione e collezione. Gli status implementati sono riepilogati nella sezione [API HTTP](#api-http-implementate).
- I privilegi di `ADMIN` e `USER` richiedono un’assegnazione esplicita.
- Regole incomplete o letture fallite producono errori tecnici: nessun salvataggio né esito positivo. Una lettura fallita non equivale a una collezione vuota.
- Una riga collezione assente vale zero copie solo dopo una lettura riuscita; valori presenti nulli, negativi o non interi indicano dati incoerenti.

## Dati e vincoli della base di dati v1.1

| Concetto | Base di dati v1.1 | Regola |
| --- | --- | --- |
| Identificativi | PK autonome e `CARDS_ARTS.id_art`: `int` auto-incrementali | Le FK ereditano gli interi; il client non genera la PK |
| Mazzo/proprietario/nome | `DECKS.id`, `id_user` obbligatorio, `name varchar(60) NOT NULL DEFAULT 'Mazzo' CHECK (btrim(name) <> '')` | Autorizzazione a ogni operazione; nessuna unicità del nome |
| Matchmaking | `DECKS.is_challengeable`, default `false` | Abilita la selezione, non certifica la validità |
| Composizione | `DECKS_CARDS.id`, `id_deck`, `id_card`, `id_card_art`, `destination` | Una riga per copia; carta, arte e destinazione obbligatorie |
| Carta/arte | FK composta a `CARDS_ARTS.(id_card, id_art)` | L'arte deve appartenere alla carta |
| Tipo/rarità/fazione | `CARDS.id_type → CARD_TYPES.id`, `id_rarity → RARITIES.id`, `id_faction → FACTIONS.id` | Usare i codici dei cataloghi, senza dedurre regole dagli ID |
| Energia/potenza | `CARDS.energy_cost`, `power`, nullable | Metadati mancanti bloccano i controlli che li richiedono |
| Possesso | `COLLECTIONS(id_user, id_card, id_card_art)` | Contare per variante; limite copie di gioco per carta logica |
| Scambiabilità | `tradable_replica` meno hold non scaduti | Non coincide con la disponibilità per giocare |
| Destinazioni e limiti | `ROUND_CONFIGURATIONS.round_name`, `round_number`, `max_card_energy`, `max_round_power`, `max_cards` | FK dalla destinazione; parametri positivi; aggregati verificati dal backend |
| Parole chiave | `CARDS_KEYWORDS.id_card` PK e `keyword_list` JSONB | Al massimo una lista per carta; ID interi annidati senza FK |
| Altre regole di gioco | Non sono colonne della v1.1 | Budget complessivo delle creature, fasce di potenza per rarità, copie e quote di rarità da completare |
| Validazione precedente | Nessuno stato persistito di validazione | Nessuna revisione di mazzo/catalogo; rivalidare i dati correnti |



- Le creature usano `ROUND1` … `ROUND5`; gli equipaggiamenti usano `EQUIPMENT`, senza assegnazione anticipata a un round di gioco. Non sono necessari marcatori numerici o valori nulli. La compatibilità tipo/destinazione è verificata dal servizio, perché il tipo appartiene alla tabella `CARDS`.
- Non aggiungere un vincolo `UNIQUE(id_deck, id_card, destination)`: impedirebbe nuovamente due copie della stessa creatura nello stesso round. Due righe con stessa carta e destinazione hanno ID distinti e vengono contate entrambe; i limiti V2.1 restano responsabilità della validazione transazionale.
- Inserire una carta aggiunge una riga con ID assegnato dal server; rimuoverla elimina la specifica riga per ID, dopo averne verificato l'appartenenza al mazzo autorizzato. La PK `DECKS_CARDS.id` è `int` auto-incrementale generata dal database; le FK ereditano gli interi esistenti. Non esistono quantità di riga da incrementare o azzerare.
- Eventuali totali aggregati persistiti devono essere aggiornati nella stessa transazione delle righe e uguagliare i rispettivi conteggi. Un errore annulla entrambe le scritture; gli aggregati non sono una nuova fonte indipendente della composizione.

La [sezione 4](../Digital/regolamento-base.md#4-budget-e-vincoli-di-composizione) ammette due copie della stessa creatura anche nello stesso mazzetto: il nuovo modello le rappresenta mediante due righe con ID distinti e la stessa destinazione. Il valore `EQUIPMENT` rappresenta esplicitamente il gruppo separato. I due precedenti problemi strutturali sono quindi risolti; le altre regole V2.1 richiedono comunque il validatore e non sono garantite dalla sola PK.

Il DBML dichiara già le FK per proprietario, composizione, carte e collezione. Le quantità della collezione sono obbligatorie: `owned_replica > 0` e `0 <= tradable_replica <= owned_replica`; quando il possesso scende a zero la riga va eliminata. `DECKS.id_user`, carta, arte e destinazione sono obbligatori. Diversi metadati di `CARDS` restano nullable e devono essere verificati prima dell'uso. Un `CHECK` di riga non copre i limiti aggregati. La specifica e il DBML v1.1 sono allineati; non è stata creata o eseguita una migrazione database.

## Controlli per operazione e utilizzo

Approccio scelto dall'utente: funzioni distinte per verificare una modifica e per verificare l'intero mazzo, con helper condivisi per calcoli e vincoli. Ogni funzione ha uno scopo fisso; il chiamante non seleziona una modalità di validazione.

| Operazione | Controlli applicati | Significato del successo |
| --- | --- | --- |
| `addCardToDeck` → `validateDeckChange` | Struttura e catalogo, possesso aggregato, destinazioni, energia, massimi di quantità, copie, rarità e potenza sull'intero mazzo proposto | La modifica può essere salvata; non certifica l'idoneità a giocare |
| `submitDeck` → `validateDeck` | Gli stessi vincoli più conteggi esatti e minimi di comuni, anche se il mazzo è incompleto | Il mazzo soddisfa tutti i controlli sui dati letti in quel momento |
| Preparazione partita F07 → `validateDeck` | Verifica completa su entrambi i mazzi, atomicamente con lo snapshot | Le composizioni verificate possono essere fissate per quella partita |

Un mazzo vuoto o incompleto può essere salvato durante la composizione. L'aggiunta applica tutti i massimi anche prima del completamento; quantità esatte e minimi si verificano tramite `submitDeck`. Il riepilogo dei conteggi consente di mostrare l'avanzamento; per ottenere le violazioni di idoneità si richiede la verifica completa. Non viene restituita una seconda lista di requisiti rinviati.

Non sono introdotti stati persistiti di validazione. Una modifica, uno scambio o un aggiornamento delle regole/catalogo può rendere obsoleto il successo di `submitDeck`; l'utilizzo richiede la verifica sui dati correnti. Un totale di 30 non rende automaticamente conforme il mazzo.

**Proposta di riparazione:** consentire la rimozione di righe da bozze già invalide, verificando proprietà del mazzo ed esistenza dell'occorrenza; salvare la diagnostica residua senza richiedere subito l'idoneità completa. La rimozione non aggiunge occorrenze né introduce nuove violazioni strutturali. Una carta non più reperibile deve restare rimuovibile tramite ID della riga di composizione. Aggiunte e spostamenti applicano invece `validateDeckChange` al mazzo proposto; uno spostamento aggiorna la destinazione dell'occorrenza individuata per ID con un solo commit. Verificare sempre che l'ID appartenga al mazzo richiesto prima di modificarlo. Operazioni CRUD e riparazione sono **DA CONCORDARE**: non fanno parte delle firme iniziali dell'utente.

## Contratto logico proposto

Le firme che seguono sono pseudocodice del flusso di dominio, non il contratto HTTP. Le rotte, i payload e gli status effettivamente implementati sono definiti nella sezione [API HTTP implementate](#api-http-implementate); restano DA DEFINIRE le politiche di paginazione e le regole di gioco V2.1 non implementate.

```typescript
type DeckDestination = "ROUND1" | "ROUND2" | "ROUND3" | "ROUND4" | "ROUND5" | "EQUIPMENT";

type DeckEntry = {
    entryId?: number; // Presente per le copie salvate; assegnato dal server.
    cardId: number;
    cardArtId: number; // Selected artwork; must belong to cardId.
    destination: DeckDestination; // Ogni elemento rappresenta una copia, senza quantità.
};

type Violation = {
    code: string;
    scope: "deck" | "creatures" | "equipment" | "round" | "card";
    cardId?: number;
    cardArtId?: number; // Selected variant when the error concerns ownership or artwork.
    destination?: DeckDestination;
};

type ValidationResult = {
    success: boolean;  // Indica se i controlli dell'operazione sono superati.
    errors: Violation[];
    summary: object | null; // Nullo se struttura o catalogo impediscono i calcoli.
};

addCardToDeck(userId, deckId, cardId, cardArtId, destination): ValidationResult;
submitDeck(userId, deckId): ValidationResult;

// Le funzioni interne condividono conteggi e controlli dei vincoli.
validateDeckChange(proposedDeck, context): ValidationResult;
validateDeck(deck, context): ValidationResult;
```

Gli ID sono interi positivi nel dominio `int` della v1.1; i campi numerici del contratto proposto devono rispettarlo. Ogni elemento di `entries` rappresenta una copia, senza proprietà `quantity`; `entryId` corrisponde alla PK `DECKS_CARDS.id` delle occorrenze salvate. L'aggiunta richiede carta, arte e destinazione e non permette al client di scegliere la PK. `destination` è obbligatoria e usa gli stessi valori testuali del DBML. Due elementi con stessi `cardId`, `cardArtId` e `destination` sono due copie distinte: non vengono deduplicati e, se altrimenti conformi, possono essere salvati con ID diversi. Ripetere lo stesso `entryId` in una composizione è invece un errore strutturale, perché identificherebbe due volte la stessa riga. I limiti di copie si contano per carta logica; il possesso si conta per coppia carta/arte in tutto il mazzo.

`summary` contiene almeno totale carte/potenza, conteggi e potenza per categoria, rarità per categoria, conteggio/potenza e somma energetica per destinazione e occorrenze per coppia carta/arte. Non richiede un contatore epiche + leggendarie per round, poiché nella V2.1 non esiste più quel vincolo. Serializzazione definitiva DA DEFINIRE. Il risultato non contiene token di revisione/versione e non autorizza utilizzi futuri.

Esempio: aggiungere una creatura comune posseduta da 1 punto, energia 1, con destinazione `ROUND1` in un mazzo vuoto restituisce `success: true`, `errors: []` e un riepilogo con una carta. Questo successo riguarda il salvataggio della modifica. `submitDeck` sullo stesso mazzo restituisce `success: false` con conteggi incompleti e minimi di comuni mancanti in `errors`. Una seconda copia in `ROUND1` è salvabile con un nuovo ID se possesso, budget e altri vincoli lo consentono. La terza copia produce `COPY_LIMIT_EXCEEDED`, anche in un round diverso. In caso di rifiuto, nessuna aggiunta viene salvata; errori e riepilogo descrivono il mazzo proposto e la composizione persistita resta invariata.

| Codici proposti | Significato |
| --- | --- |
| `INVALID_DECK_STRUCTURE` | Occorrenze logiche malformate, ID o tipi dei campi non validi; nessun campo quantità nelle righe del mazzo |
| `CARD_NOT_FOUND`, `CARD_METADATA_INVALID` | Carta assente, tipo/rarità non mappati, potenza mancante/fuori fascia, energia creatura non interpretabile |
| `CARD_NOT_PLAYABLE` | Utilizzabile soltanto dopo aver concordato la politica di legalità catalogo |
| `INVALID_DESTINATION`, `CARD_ENERGY_LIMIT_EXCEEDED`, `DESTINATION_POWER_LIMIT_EXCEEDED` | Destinazione assente/sconosciuta, energia della carta sopra soglia oppure potenza aggregata sopra il budget della destinazione |
| `COPY_LIMIT_EXCEEDED`, `INSUFFICIENT_OWNERSHIP` | Copie aggregate oltre limite o possesso |
| `CARD_COUNT_EXCEEDED`, `CARD_COUNT_MISMATCH` | Massimi superati durante modifica o verifica completa; conteggi sotto target rilevati dalla verifica completa |
| `POWER_BUDGET_EXCEEDED` | Totale/categoria/round fuori budget |
| `RARITY_LIMIT_EXCEEDED`, `COMMON_MINIMUM_NOT_MET` | Massimi di rarità per categoria e minimi comuni |
| `RULESET_UNAVAILABLE`, `VALIDATION_UNAVAILABLE` | Errori tecnici di configurazione/lettura, distinti dalle violazioni del mazzo |
| `CONCURRENT_MODIFICATION` | Conflitto di accesso concorrente o timeout dei lock, nessun salvataggio parziale |

Gli errori riportano scope, riferimenti e valori pertinenti; il client localizza le descrizioni senza sostituire i codici. Per autenticazione Bearer, risposte `401` e relativi header fare riferimento al [contratto F01](accesso-utenti.md#contratto-tecnico-condiviso), già disponibile. Il formato degli errori tecnici e di dominio specifici di F05 resta DA DEFINIRE, senza simulare una validazione riuscita. Riferimento F01 allineato il **2026-11-12**, su richiesta dell’utente.

## Flusso in pseudocodice

Pseudocodice descrittivo, non TypeScript eseguibile. Le funzioni di supporto sono da implementare; i commenti sono in italiano come richiesto per questa revisione. `rules` contiene i valori V2.1 della tabella, fasce potenza, tipi/rarità ammessi e soglie per round; non contiene un massimo combinato di epiche e leggendarie per round. I controlli mantengono tutti i vincoli attivi, raggruppando quelli ripetitivi in funzioni con uno scopo esplicito.

### Aggiunta e raccolta del contesto

```text
function addCardToDeck(userId, deckId, cardId, cardArtId, destination):
    requireAuthenticatedIdentity(userId)
    requireValidIdentifiersAndDestinationSyntax(deckId, cardId, cardArtId, destination)

    return inTransaction:
        // Blocca le risorse e verifica la proprietà prima di leggere il contesto.
        deck, rules = prepareOwnedDeckValidation(userId, deckId)
        proposedDeck = copy(deck)
        appendCardOccurrence(proposedDeck, cardId, cardArtId, destination)
        context = loadValidationContext(userId, proposedDeck, rules)
        result = validateDeckChange(proposedDeck, context)

        if not result.success:
            rollback
            return result

        // Salva solo la modifica validata; il mazzo può essere ancora incompleto.
        saveDeckChange(proposedDeck)
        commit
        return result


function loadValidationContext(userId, deck, rules):
    // Deduplica gli ID per le letture, mantenendo tutte le copie nel mazzo.
    cardIds = distinctCardIds(deck.entries)
    cards = loadCardDetailsInBatch(cardIds)
    arts = loadArtworkPairsInBatch(deck.entries)
    owned = loadOwnedQuantitiesByCardArtInBatch(userId, deck.entries)
    requireSuccessfulReads(cards, arts, owned)
    requireNonNegativeIntegerOwnedQuantities(owned)
    return { rules, cards, arts, owned }
```

`prepareOwnedDeckValidation` acquisisce nell'ordine il guard condiviso del catalogo, il guard della collezione dell'utente e il lock del mazzo; carica il mazzo verificandone la proprietà, poi carica destinazioni e limiti da `ROUND_CONFIGURATIONS`, completandoli soltanto con le regole di gioco aggiuntive esplicitamente concordate. Verifica presenza, tipi e coerenza delle regole e mantiene lo stesso insieme immutabile per tutta l'operazione: nessun valore mancante viene saltato o sostituito da default. V4 definisce i valori iniziali, inclusi energia 6 e potenza 10 per `EQUIPMENT`; formato e distribuzione delle ulteriori regole non modellate restano da concordare. Il protocollo resta quello proposto nella sezione sulle transazioni.

`inTransaction` garantisce rollback e rilascio lock su errori di autorizzazione, lettura, salvataggio e commit. La risposta positiva segue un commit riuscito. Il batch comprende carte già presenti e carta proposta, con tipo e rarità senza query per riga. Una riga collezione assente vale zero solo dopo una lettura riuscita; valori presenti nulli, negativi o non interi interrompono il flusso. Aggiungere al mazzo non scala copie dalla collezione.

`appendCardOccurrence` aggiunge una copia senza quantità e senza PK scelta dal client. `saveDeckChange` conserva gli ID esistenti, assegna un nuovo ID server alle nuove copie e salva `destination` senza conversioni. Verifica ID unici e destinazioni ammesse, senza imporre unicità su carta e destinazione. Salva righe ed eventuali aggregati nello stesso commit; ogni aggregato deve uguagliare il conteggio delle relative righe. PK, `NOT NULL` e `CHECK` restano applicati dal database. Gli ID nuovi sono generati dal database con auto-incremento; non vengono salvate revisioni o versioni.

### Controlli della modifica e validazione completa

`validateDeckChange` applica le condizioni necessarie al salvataggio dell'aggiunta o dello spostamento. `validateDeck` verifica inoltre tutti i requisiti di completamento. Entrambe riutilizzano `checkCompositionConstraints`, che raccoglie dati e violazioni dei vincoli strutturali, di possesso e dei massimi, senza decidere se il mazzo sia pronto a giocare.

```text
function validateDeckChange(proposedDeck, context):
    return checkCompositionConstraints(proposedDeck, context)


function validateDeck(deck, context):
    result = checkCompositionConstraints(deck, context)
    if result.summary is null:
        return result

    // Controlla il completamento anche se sono già presenti altri errori.
    checkMissingCards(result.summary, context.rules, result.errors)
    checkCommonMinimums(result.summary, context.rules, result.errors)
    result.success = result.errors.isEmpty()
    return result


function checkCompositionConstraints(deck, context):
    // Interrompi solo quando struttura o metadati impediscono i calcoli.
    errors = checkCanonicalEntries(deck.entries)
    if errors is not empty:
        return invalidResult(errors, context, deck)
    errors = checkReferencedCardMetadata(deck.entries, context.cards, context.arts, context.rules)
    if errors is not empty:
        return invalidResult(errors, context, deck)

    totals = summarizeOccurrences(deck.entries, context.cards, context.rules)
    checkDestinationsAndEnergy(deck.entries, context, errors)

    // Possesso e limite copie si verificano sull'intero mazzo, non per round.
    for each (cardId, quantity) in totals.quantityByCard:
        card = context.cards[cardId]
        checkMax(errors, COPY_LIMIT_EXCEEDED, cardId,
                 quantity, context.rules.copyLimit[card.type])
    for each (cardArtPair, quantity) in totals.quantityByCardArt:
        checkMax(errors, INSUFFICIENT_OWNERSHIP, cardArtPair,
                 quantity, context.owned.getOrZero(cardArtPair))

    // Le bozze rispettano i massimi; conteggi esatti e minimi attendono submitDeck.
    checkCountMaximums(totals, context.rules, errors)
    checkPowerBudgets(totals, context.rules, errors)
    checkRarityMaximums(totals, context.rules, errors)
    return validationResult(deck, context, totals, errors)
```

Le funzioni di supporto applicano questi controlli, usando i valori della tabella V2.1:

| Funzione | Responsabilità |
| --- | --- |
| `checkCanonicalEntries` | Forma e tipi dei campi, ID salvati non ripetuti, destinazioni testuali presenti nelle configurazioni e ammesse dal servizio; rifiuta quantità, destinazioni nulle o sconosciute, senza deduplicare le copie |
| `checkReferencedCardMetadata` | Esistenza di carte e arti coerenti, tipo/rarità mappati, potenza valida ed energia interpretabile per la configurazione; fasce di potenza per rarità e ulteriori vincoli da completare |
| `summarizeOccurrences` | Conta ogni riga una volta e somma la sua potenza nel mazzo e nella categoria; nelle creature conta anche il round se la destinazione è compatibile. Produce rarità per categoria, copie per carta e per coppia carta/arte e somma energetica per destinazione; inizializza a zero anche gruppi vuoti e rarità assenti e rileva overflow |
| `checkDestinationsAndEnergy` | Destinazioni esistenti e tipo compatibile; energia per carta ≤ `max_card_energy` e potenza aggregata per destinazione ≤ `max_round_power`, letti da `ROUND_CONFIGURATIONS`; seed `EQUIPMENT` con energia 6 e potenza 10 |
| `checkCountMaximums` | Numero per destinazione ≤ `max_cards`; gli ulteriori massimi proposti di 30 carte, 25 creature, 5 equipaggiamenti e 5 creature per round richiedono il raccordo delle regole di gioco |
| `checkPowerBudgets` | Potenza mazzo ≤ 75, creature ≤ 65, equipaggiamenti ≤ 10, creature per round ≤ 14; nessun trasferimento di budget |
| `checkRarityMaximums` | Massimi di rarità per categoria, contando le copie; zero equipaggiamenti leggendari nel primo set. Nessun limite combinato di epiche e leggendarie per round |
| `checkMissingCards` | Aggiunge `CARD_COUNT_MISMATCH` per minimi e conteggi esatti soltanto dalle regole concordate; i target V2.1 proposti non sono ricavati da `max_cards`, che è un massimo |
| `checkCommonMinimums` | Almeno 13 creature comuni e 3 equipaggiamenti comuni, solo nella verifica completa |

`checkMax` aggiunge un errore quando `actual > limit`; i controlli dei minimi quando `actual < expected`. Massimi condivisi e conteggi mancanti impongono insieme le quantità esatte, senza duplicare gli errori sui massimi. Tutti i controlli accumulano gli errori con scope, riferimenti e valori pertinenti. `validationResult` restituisce `success: errors.isEmpty()`, errori e riepilogo; `invalidResult` restituisce lo stesso formato con `success: false` e `summary: null`. Con un riepilogo calcolabile, `validateDeck` controlla il completamento anche in presenza di altre violazioni.

### Verifica completa e collegamento all'utilizzo

```text
function submitDeck(userId, deckId):
    requireAuthenticatedIdentity(userId)

    return inTransaction:
        deck, rules = prepareOwnedDeckValidation(userId, deckId)
        context = loadValidationContext(userId, deck, rules)
        // Verifica completa sui dati correnti, senza salvare un flag di validità.
        result = validateDeck(deck, context)
        commit
        return result


function validateAndFreezeMatchDecks(authenticatedChallenge):
    return inTransaction:
        // Autorizza entrambi i mazzi e blocca le risorse nello stesso ordine di F05.
        decks, rules = prepareMatchDeckValidation(authenticatedChallenge)
        results = []
        for each deck in decks:
            context = loadValidationContext(deck.ownerId, deck, rules)
            results.add(validateDeck(deck, context))

        if any result has success == false:
            rollback
            return validationFailureForAuthorizedRecipients(results)

        // Validazione e snapshot condividono la transazione: niente dati intermedi.
        snapshot = freezeDecksAndReferencedCardData(decks, rules, results)
        saveMatchSnapshotExactlyOnce(authenticatedChallenge, snapshot)
        commit
        return snapshotReference(snapshot)
```

`submitDeck` non persiste un flag «valido» né riserva carte; ripeterlo non duplica effetti. Il successo riguarda solo la lettura coerente appena eseguita. F07 deve rivalidare **entrambi** i mazzi all'accettazione/avvio effettivo e salvare lo snapshot nella stessa transazione: un precedente `submitDeck` esterno non basta.

`prepareMatchDeckValidation` verifica il contesto sfida, acquisisce il guard del catalogo, poi i guard delle collezioni per ID utente crescente e i lock dei mazzi per ID crescente. Carica entrambi i mazzi autorizzati e acquisisce una sola volta le configurazioni dei round dal database e le eventuali regole aggiuntive concordate, verificandole come nel flusso F05 e usando lo stesso insieme per entrambi i mazzi. `saveMatchSnapshotExactlyOnce` richiede un meccanismo di unicità/idempotenza ancora DA DEFINIRE; il nome della funzione esprime la garanzia richiesta, non un meccanismo già disponibile.

Il flusso F07 è un'integrazione **proposta**, non un contratto già approvato. Il contesto sfida autorizza ogni partecipante all'uso del proprio mazzo e filtra gli errori per destinatario, senza esporre collezioni avversarie. Autorizzazioni, persistenza e chiave univoca contro doppi avvii restano da concordare con F07. Lo snapshot conserva assegnazioni, quantità, dati delle carte e valori delle regole necessari al motore, senza introdurre revisioni/versioni dei mazzi o del catalogo. Simulazione e storico usano questi dati immutabili: i soli ID carta non proteggono da successive variazioni delle statistiche.

## Transazioni, scambi e richieste concorrenti

**Protocollo comune adottato nei servizi esistenti il 2026-11-30**: guard catalogo condiviso non attendente, utente esclusivo e mazzo con `NOWAIT`; [componenti e verifiche F06](scambi-mercato.md#infrastruttura-lock-e-validazioni-del-2026-11-30). Il lifecycle del mercato, il regolamento e il cleanup account F06 sono implementati secondo il [contratto corrente](scambi-mercato.md); F07 conserva lo snapshot `REPEATABLE READ`. Le decisioni di gioco sui mazzi restano distinte:

1. Acquisire il guard condiviso sul catalogo e leggere configurazioni dei round e regole correnti dopo i lock, mantenendole immutabili per l'operazione; chi modifica carte o metadati prende lo stesso guard in esclusiva. La primitiva advisory di transazione è approvata il 2026-11-30 e deve coordinare tutti i processi applicativi; la configurazione minima non attendente e la chiave fissa sono definite nel contratto F06, senza nuove opzioni di timeout.
2. Guard stabile per utente, ad esempio la riga `USERS`, per serializzare variazioni della collezione e controlli. Protegge anche righe `COLLECTIONS` assenti, che il lock delle sole righe esistenti non coprirebbe.
3. Ordine unico: guard catalogo → utenti per ID numerico crescente → mazzi per ID crescente → annunci e trattative, se coinvolti, per ID crescente → dettagli in ordine deterministico. Ogni flusso prende i guard necessari prima di modificare le risorse protette.
4. Leggere valori correnti **dopo** l'acquisizione dei guard e mantenerli fino a commit/rollback, con isolamento `READ COMMITTED` come nel protocollo v1.1. La primitiva comune del guard catalogo è implementata; non riutilizzare una snapshot DB anteriore all'attesa dei lock.
5. Conflitto/timeout: rollback. Il protocollo F06 non introduce retry automatici, deduplicazione delle richieste o workflow di recovery; il comportamento delle aggiunte F05 resta quello descritto nella sezione dedicata sotto.

Il lock del mazzo evita aggiornamenti persi; quello della collezione coordina possesso e scambi; quello del catalogo evita variazioni dei metadati a metà verifica. Il protocollo usa lock e letture correnti, senza revisioni dei mazzi o del catalogo; F06 mantiene la propria versione dell’offerta per il consenso. Il DBML non implementa il protocollo: il solo lock del mazzo non è sufficiente e tutti i flussi interessati devono rispettare gli stessi guard. Le letture rispettano il [protocollo transazionale comune v1.1](Database/database-schema-v1.1.md#protocollo-transazionale-comune); la distribuzione delle sole regole aggiuntive non modellate resta DA DEFINIRE.

### Effetti degli scambi

I lock DB brevi sono distinti dalle prenotazioni persistenti. La proposta base usa `owned_replica`, non sottrae `tradable_replica` e non riserva permanentemente carte perché inserite nel mazzo. Non somma quantità di mazzi differenti: riutilizzare le stesse copie in più mazzi è una **proposta da confermare**.

Proposta minima: uno scambio può lasciare il mazzo non idoneo; le righe restano, con rivalidazione al controllo/uso successivo. Un controllo pre-scambio può informare sui mazzi interessati, ma non sostituisce la verifica atomica al trasferimento e non introduce automaticamente un veto. Rifiuto dello scambio o prenotazione delle copie dei mazzi sono alternative **DA DEFINIRE con F06**.

La v1.1 modella `TRADE_TOKEN_RESERVATIONS` e `TRADE_CARD_RESERVATIONS`, collegati alle trattative e alla versione accettata. Decisione dell’utente del **2026-11-30**: le copie prenotate restano giocabili. Il controllo di possesso F05/F07 usa `owned_replica`, senza sottrarre `tradable_replica` o hold F06; gli altri vincoli del mazzo restano applicabili. Prenotare non cambia possesso o composizione. Gli effetti di un trasferimento completato sul mazzo restano distinti e da concordare.

Per la validazione sul possesso, uno scambio committato prima dello snapshot F07 modifica il possesso da verificare e può impedirne l'avvio. Se lo snapshot committa prima, la partita usa la composizione fissata; lo scambio successivo incide sugli utilizzi futuri. Gli effetti del trasferimento sui mazzi restano da concordare; il solo hold F06 non richiede lock delle carte per tutta la partita, secondo il [contratto F06](scambi-mercato.md#operazioni-esterne-e-invalidazione-forzata).

### Cambiamenti di regole/catalogo e retry

Ogni utilizzo futuro ricalcola la validazione usando configurazioni dei round, regole aggiuntive concordate, catalogo e possesso per variante correnti. Nessuna cache di validità viene riutilizzata per autorizzare il gioco. Le partite già fissate mantengono dati delle carte e valori delle regole nello snapshot proposto. Nessuna conversione automatica dei mazzi o deroga alle nuove regole è decisa.

Per le aggiunte non è prevista deduplicazione automatica delle richieste: ogni ripetizione viene trattata come una nuova aggiunta e rivalidata. Se supera un limite viene rifiutata; se tutti i vincoli restano rispettati può salvare un'altra copia con un nuovo ID. La validazione garantisce i vincoli del mazzo, non il riconoscimento dei retry. In caso di esito incerto il client deve rileggere la composizione prima di proporre un nuovo invio; l'utente può rimuovere una copia indesiderata tramite il suo `entryId`, secondo la proposta di riparazione. Questo comportamento non risolve i doppi avvii di partita: la protezione dello snapshot F07 resta separata e DA DEFINIRE.

## Criteri di accettazione e casi limite

Scenari di accettazione con ID locali F05. La copertura corrente e i relativi limiti sono descritti nella sezione di implementazione backend. Preparare fixture con potenza fissa entro fascia e, salvo il vincolo in esame, dati validi.

| ID | Dato / quando | Risultato previsto |
| --- | --- | --- |
| F05-01 | Mazzo vuoto; aggiunta comune posseduta, energia/potenza 1, round 1 | `addCardToDeck` salva la modifica; `submitDeck` restituisce conteggi incompleti e minimi mancanti |
| F05-02 | 25 creature in cinque gruppi + 5 equipaggiamenti distinti, tutti i vincoli rispettati | `submitDeck` positivo, nessuna violazione |
| F05-03 | 29/31 carte; oppure 30 con 24 creature e 6 equipaggiamenti | `submitDeck` fallisce; un'aggiunta che supera un massimo viene rifiutata prima del salvataggio |
| F05-04 | 25 creature ripartite 4/6/5/5/5 | Errori sui primi due gruppi, indipendenti dal totale |
| F05-05 | Energia di una carta uguale/sopra/sotto `max_card_energy` e potenza aggregata uguale/sopra/sotto `max_round_power` | Uguaglianza e valori inferiori ammessi; superamenti producono rispettivamente `CARD_ENERGY_LIMIT_EXCEEDED` e `DESTINATION_POWER_LIMIT_EXCEEDED`; copie contate separatamente |
| F05-06 | Potenza creature 65/66 con gruppi ≤ 14 e totale ≤ 75 | 65 ammesso, 66 respinto senza trasferimenti di budget |
| F05-07 | Potenza equipaggiamenti 10/11 con creature sotto 65 | 10 ammesso, 11 respinto anche con punti creature inutilizzati |
| F05-08 | Gruppo potenza 14/15, totale creature ≤ 65 | 14 ammesso, 15 respinto con riferimento al round |
| F05-09 | Creature: comuni 13/12, rare 8/9, epiche 3/4, leggendarie 1/2 | Soglie ammesse; minimi verificati da `submitDeck`, massimi anche durante l'aggiunta |
| F05-10 | Un'epica + una leggendaria nello stesso gruppo, oppure due copie della stessa epica, entro energia, potenza, possesso, copie e massimi di rarità per categoria | Nessun rifiuto per la sola somma epiche + leggendarie nel round; modifica ammessa se tutti gli altri vincoli sono rispettati |
| F05-11 | Due copie creatura nello stesso gruppo o divise fra round; poi terza | Due copie salvabili con ID distinti se gli altri vincoli sono rispettati; la terza viene rifiutata indipendentemente dalla destinazione |
| F05-12 | Equipaggiamenti: comuni 3/2, rare 2/3, epiche 1/2, leggendarie 0/1; seconda copia uguale | Vincoli separati dalle creature; leggendaria e duplicato respinti |
| F05-13 | Due copie della stessa arte fra round con possesso 1; oppure solo un'altra arte posseduta | Errore sul possesso della variante richiesta; assenza vale zero dopo lettura riuscita, senza sostituzione implicita |
| F05-14 | Campo quantità inviato su una riga, occorrenza malformata, creatura in `EQUIPMENT` oppure equipaggiamento in `ROUND1` | Errori strutturali/assegnazione, nessuna scrittura |
| F05-15 | Carta assente, metadati mancanti, tipo/rarità sconosciuti, potenza fuori fascia o regole indisponibili | Nessuna idoneità, nessun default a zero |
| F05-16 | Identità assente o mazzo altrui | Accesso rifiutato senza esposizione di collezioni né scritture |
| F05-17 | Due aggiunte concorrenti raggiungono terza copia o sesto posto nel round | Esito seriale, nessun superamento salvato né aggiornamento perso |
| F05-18 | Scambio sottrae copie dopo `submitDeck`, prima dell'avvio | F07 rivalida il possesso corrente; vecchio successo insufficiente |
| F05-19 | Scambio e snapshot concorrenti; catalogo/regole cambiano durante verifica | Esito equivalente a un ordine seriale; nessuna lettura mista; snapshot immutabile |
| F05-20 | Variazione possesso, energia, potenza, rarità o budget dopo successo | Nuovo controllo sui dati correnti |
| F05-21 | Guasto scrittura/commit, conflitto o richiesta ripetuta con esito incerto | Nessuna scrittura parziale; rilettura dopo esito incerto. Una richiesta ripetuta può salvare una seconda copia se consentita, oppure essere rifiutata dai vincoli; nessuna garanzia di deduplicazione |
| F05-22 | Bozza invalidata da scambio/carta assente; rimozione di copie | Riparazione consentita nella proposta, diagnostica residua, nessun flag permanente |
| F05-23 | Fazioni tutte uguali o miste; budget non interamente spesi | Nessun vincolo aggiuntivo né obbligo di spendere tutti i 75 punti |
| F05-24 | Creatura in `ROUND1` … `ROUND5` oppure equipaggiamento in `EQUIPMENT` | Destinazione testuale persistita senza conversioni; PK costituita dal solo ID della riga |
| F05-25 | Stessa creatura in destinazioni differenti oppure seconda copia nella stessa destinazione | Due righe con ID distinti in entrambi i casi, entro i vincoli V2.1; nessuna unicità sulla terna e nessuna deduplicazione |
| F05-26 | Modifica righe con aggregati persistiti; guasto durante una delle scritture | Aggregati uguali al conteggio delle righe dopo commit, oppure rollback completo; rimuovere una carta elimina una riga |
| F05-27 | Mazzo incompleto con riepilogo calcolabile e un massimo già superato; richiesta di `submitDeck` | Sono restituiti sia il massimo superato sia i conteggi e i minimi mancanti; nessun controllo di completamento omesso a causa del primo errore |
| F05-28 | Due occorrenze di una comune posseduta nella stessa `ROUND1`, entro tutti gli altri massimi | `validateDeckChange` accetta l'aggiunta e vengono salvate due righe con ID distinti; conteggi e potenza includono entrambe le copie |
| F05-29 | Destinazione nulla, numerica, sconosciuta oppure con grafia diversa dai sei valori ammessi | Richiesta rifiutata dal servizio; `NOT NULL` impedisce valori nulli e la FK a `ROUND_CONFIGURATIONS.round_name` impedisce destinazioni inesistenti; non esiste un `CHECK` sui sei nomi |
| F05-30 | Rimozione o spostamento di una copia per `entryId`, anche con un'altra copia identica nello stesso gruppo; ID appartenente a un altro mazzo | Si modifica solo l'occorrenza autorizzata, preservando l'altra; l'ID di un altro mazzo viene rifiutato senza scritture |

Fixture illustrativa F05-02: 25 creature comuni differenti da 1 punto e con energia 1, cinque per round; cinque equipaggiamenti comuni differenti da 1 punto, tutti posseduti nella precisa arte richiesta. Le configurazioni della fixture seguono il seed V4 per numero di carte, energia individuale e potenza per destinazione. Isolare le frontiere con fixture ammissibili: un gruppo di sole comuni, per esempio, non può raggiungere 14 punti dato il massimo di 2 per carta.

## Decisioni aperte e impatto

| Decisione | Impatto prima dell'implementazione |
| --- | --- |
| Bilanciamento e restanti regole V2.1 | Energia individuale e potenza per destinazione approvate per il prototipo il 2026-11-18; restanti regole e prove definitive da completare |
| Statistiche, potenza fissa, codici tipi/rarità | Catalogo interpretabile senza deduzioni arbitrarie |
| Migrazione delle vecchie quantità e versioni del modello | Distribuzione ai round da fornire esplicitamente; il vecchio `deck_replica` non indica i round e non può essere cancellato dai dati esistenti senza una trasformazione verificata |
| Riutilizzo copie in più mazzi | Rapporto fra copie possedute e occorrenze in mazzi distinti; le copie prenotate F06 restano giocabili |
| Effetti del trasferimento sui mazzi e avviso/veto pre-scambio | Comportamento F06/F07 da concordare; nessun lock per tutta la partita dovuto al solo hold F06 |
| Significato dei flag di eliminazione e di attività delle espansioni | Legalità delle carte dopo variazioni del catalogo |
| Regole aggiuntive | Parametri iniziali in V4; completare budget complessivo delle creature, fasce di potenza per rarità, copie e quote di rarità |
| Protocollo atomico e snapshot | Coerenza fra scambi, avvio e pubblicazione regole |
| Riparazione, API, payload, errori, retry | Integrazione FrontEnd e recupero delle bozze |

La formula del danno non blocca questi controlli di composizione; simulazione ed effetti degli equipaggiamenti restano nelle rispettive fonti. Non sono inventati assegnatari, issue, PR, endpoint o approvazioni.


## Collegamenti

- [Interfaccia mazzi](../FrontEnd/gestione-mazzi.md)
- [Regolamento Versione 2.1](../Digital/regolamento-base.md)
- [Accesso](accesso-utenti.md)
- [Collezione](collezione-carte.md)
- [Scambi](scambi-mercato.md)
- [Sfide e simulazione](sfide-simulazione.md)
- [Gestione amministrativa](gestione-amministrativa.md)
- [Indice BackEnd](README.md)
- [Indice generale e stato delle funzionalità](../README.md)
- [Modello di funzionalità](../modello-funzionalita.md)
