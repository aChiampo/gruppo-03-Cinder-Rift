# Catalogo e collezione delle carte

ID: F04 · Perimetro: confermato; contratto HTTP implementato.
Implementazione: controller, servizi e repository JDBC disponibili; catalogo e collezione React collegati. Otto test API superati il 2026-11-21; verifiche frontend e client contro Spring del 2026-11-22 descritte sotto.
Ultimo aggiornamento significativo: **2026-11-30**, la politica restrittiva F06 sui riferimenti aperti del catalogo è implementata nei servizi di scrittura F10; restano i rifiuti per carte in collezioni o mazzi. Il **2026-11-27** sono stati riscritti schema V3 e seed V5 con ID generati e arti definitive, rimossi i tre campi carta e le migrazioni V9/V10. Il contratto HTTP backend resta invariato. Contratto iniziale: 2026-11-15; importazione del branch `feature/api-collezione-catalogo`: 2026-11-21. Schema persistente: [database v1.1](Database/database-schema-v1.1.md).

Verifica del **2026-11-30** su PostgreSQL 17.10 isolato: eseguiti i dodici script SQL in ordine, confrontati i dati delle 60 nuove carte con i JSON sorgente e verificati 90 asset WebP, collezione dimostrativa di 90 carte, 13 associazioni effetto e i pool dei due pacchetti. Verificata anche un’installazione con nomi preesistenti e salti nelle sequenze. Flyway, test Java, API e PostgreSQL 18 non eseguiti. Schema: [database v1.1](Database/database-schema-v1.1.md).

## Obiettivo e decisioni note

- Fornire il catalogo attivo delle carte e la collezione dell'utente autenticato.
- Esporre identificativo, nome, fazione, rarità, tipo, espansione, energia, attacco, difesa, punti potenza e immagini quando i dati sono presenti.
- Restituire tutte le varianti grafiche del catalogo. Nella collezione ogni riga corrisponde a una carta e alla sua variante, con i contatori persistiti delle copie.
- La collezione è privata: il backend usa l'ID del principal autenticato; il client non può specificare l'ID di un altro proprietario.
- Filtri concordati: nome, fazione, rarità, tipo, espansione e intervalli inclusivi di energia, attacco, difesa e punti potenza.
- Ordinamenti concordati: nome, fazione, rarità, energia, attacco, difesa e punti potenza, con direzione crescente o decrescente.
- Le rotte di consultazione richiedono un bearer token valido secondo F01. La scrittura del catalogo è amministrativa e descritta nel contratto [F10](gestione-amministrativa.md).
- La collezione non espone scritture dirette: le copie sono gestite dai flussi di dominio, non dal client.
- Pianificazione F03 del **2026-11-26**: la [proposta di apertura differita](acquisto-pacchetti.md#Inventario%20e%20apertura%20differita%3A%20contratto%20HTTP) prevede accrediti aggregati per carta/arte, lotto atomico e lock non attendente sul possesso; le carte sono restituite direttamente senza persistere il risultato della pesca. Su annotazione dell’utente, le copie estratte incrementano solo `ownedReplica`: `tradableReplica` resta invariato su righe esistenti ed è `0` su righe nuove, anche per duplicati. Le scritture di apertura sono implementate dal 2026-11-27: incremento atomico del solo possesso, in ordine carta/arte, senza cambiare la scambiabilità.

## Contratto HTTP condiviso

| Metodo e percorso | Accesso | Esito |
| --- | --- | --- |
| `GET /api/cards` | Bearer richiesto | Carte non cancellate logicamente, filtrate e paginate; ogni carta include l'elenco delle varianti grafiche. |
| `GET /api/cards/{cardId}` | Bearer richiesto | Dettaglio di una carta attiva con tutte le varianti grafiche; `404` se non disponibile. |
| `GET /api/users/me/collections` | Bearer richiesto | Collezione dell'utente autenticato, filtrata e paginata per carta e variante grafica. |
| `GET /api/users/me/collections/{cardId}/{cardArtId}` | Bearer richiesto | Singola variante posseduta dal chiamante; `404` se assente. |

Le risposte degli elenchi hanno forma `CardPage<T>`: `items`, `page`, `size`, `totalElements`, `totalPages`. Gli ID sono interi. Nessun parametro di percorso o query seleziona il proprietario della collezione.

### Parametri di ricerca

I parametri sono facoltativi e combinabili su entrambe le rotte.

| Parametro | Significato |
| --- | --- |
| `name` | Ricerca parziale senza distinzione tra maiuscole e minuscole; massimo 100 caratteri. |
| `faction`, `rarity`, `type`, `expansion` | Codice esatto del relativo catalogo; confronto senza distinzione tra maiuscole e minuscole; massimo 100 caratteri. |
| `energyMin`, `energyMax` | Limiti inclusivi del costo energia. |
| `attackMin`, `attackMax` | Limiti inclusivi dell'attacco. |
| `defenseMin`, `defenseMax` | Limiti inclusivi della difesa. |
| `powerMin`, `powerMax` | Limiti inclusivi dei punti potenza. |
| `sort` | `name`, `faction`, `rarity`, `energy`, `attack`, `defense` o `power`; predefinito `name`. |
| `direction` | `asc` o `desc`; predefinito `asc`. |
| `page` | Indice pagina a base zero; predefinito `0`. |
| `size` | Elementi per pagina da 1 a 100; predefinito `20`. |

Gli intervalli devono avere limiti non negativi e il minimo non può superare il massimo. L'ordinamento tratta i valori nulli come ultimi e usa l'ID carta come spareggio stabile; nella collezione usa anche l'ID della variante.

### Risposta catalogo

La riscrittura delle migrazioni del **2026-11-27** non cambia richieste o risposte HTTP. I campi rimossi `cards.code`, `transfer_and_discard` e `duration` non facevano parte dei payload; `flavor_text` resta nel database e non è esposto. Le proprietà `code` nei riferimenti di tipo, fazione, rarità ed espansione restano valide: appartengono ai relativi cataloghi, non a `cards`.

Ogni elemento contiene `id`, `name`, `faction`, `rarity`, `energyCost`, `attack`, `defense`, `power`, `type`, `expansion` e `artworks`. Un riferimento ha `id`, `code` e `name`; statistiche e riferimenti opzionali possono essere `null`. Ogni elemento di `artworks` contiene `cardArtId`, `artCode` e `imageUrl`, che può essere `null`. `artCode` ammette soltanto `STANDARD`, `EXTENDED_ART`, `FULL_ART`, `ALTERNATE_ART`, vincolati da V13; V5 crea già `STANDARD`. Showcase e livelli di effetti speciali sono esclusi. [Tipi e probabilità F03](acquisto-pacchetti.md#tipi-e-probabilità-degli-artwork).

Dal **2026-11-30**, V5 inserisce 30 carte per ciascuna espansione `CR01`, `CR02` e `CR03`. Le nuove fonti `Carte/Cinder_Rift_CR02` e `Carte/Cinder_Rift_CR03` forniscono nomi inglesi, rarità, energia, potenza, attacco e difesa; `lore` confluisce in `flavor_text` ed `effect` degli equipaggiamenti in `description`. Gli equipaggiamenti usano energia 0, attacco/difesa nulli e fazione `NEUTRAL`. Le 60 nuove arti `STANDARD` sono ritagli del solo riquadro centrale, con URL `/img/cards/cr02-...webp` o `/img/cards/cr03-...webp` e nome PNG originale in `source_image`. I nomi ripetuti sono risolti con la coppia espansione/nome. V6 assegna una copia di tutte le 90 carte all’utente dimostrativo. V8 aggiunge sei associazioni per cinque equipaggiamenti: Salvage Blade, Slagproof Plate, Cobalt Accelerator, Layered Aegis e Breach Hammer. Induction Sight, Containment Shell, Arc Knuckles, Parity Coupler e Lastlight Bracers conservano il testo completo, ma richiedono nuovi comportamenti nel motore per condizioni dinamiche o attacco minimo: non sono associati a effetti non supportati o approssimati. I bonus di fazione delle creature restano nel motore.

Esempio illustrativo:

```json
{
  "items": [
    {
      "id": 101,
      "name": "Creatura dimostrativa",
      "faction": {"id": 1, "code": "SAP", "name": "Sapiens"},
      "rarity": {"id": 1, "code": "COMMON", "name": "Common"},
      "energyCost": 1,
      "attack": null,
      "defense": null,
      "power": 1,
      "type": {"id": 1, "code": "CREATURE", "name": null},
      "expansion": null,
      "artworks": [
        {"cardArtId": 201, "artCode": "STANDARD", "imageUrl": null}
      ]
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

### Risposta collezione

Ogni elemento contiene `cardId`, `cardArtId`, `artCode`, `imageUrl`, i campi descrittivi del catalogo e i contatori `ownedReplica` e `tradableReplica`. La chiave persistente identifica la terna `(id_user, id_card, id_card_art)`; copie della stessa variante sono aggregate nella riga e non hanno un `copyId` individuale.

Esempio illustrativo:

```json
{
  "items": [
    {
      "cardId": 101,
      "cardArtId": 201,
      "artCode": "STANDARD",
      "imageUrl": null,
      "name": "Creatura dimostrativa",
      "faction": {"id": 1, "code": "SAP", "name": "Sapiens"},
      "rarity": {"id": 1, "code": "COMMON", "name": "Common"},
      "energyCost": 1,
      "attack": null,
      "defense": null,
      "power": 1,
      "type": {"id": 1, "code": "CREATURE", "name": null},
      "expansion": null,
      "ownedReplica": 2,
      "tradableReplica": 1
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

`tradableReplica` è il contatore salvato in `COLLECTIONS`; non sottrae gli hold attivi di F06 e non rappresenta, da solo, la disponibilità netta agli scambi. Su decisione dell’utente del **2026-11-30**, l’aggiornamento di tale contatore compete alla collezione ed è assunto disponibile come dipendenza F06; la funzione manca nel codice corrente e non è implementata da questa attività. Il futuro scrittore usa il medesimo lock esclusivo utente e rifiuta riduzioni sotto gli hold vivi; questa nota non introduce endpoint di scrittura o nuove regole di incremento. Una collezione vuota restituisce `200` con `items: []` e conteggi a zero.

## Errori e persistenza

| Stato | Condizione |
| --- | --- |
| `200` | Lettura riuscita, anche senza risultati. |
| `400` | Parametri non validi, intervalli invertiti, ordinamento o direzione non supportati, pagina o dimensione fuori limite. |
| `401` | Bearer assente o non valido, secondo F01. |
| `404` | Carta non attiva o variante non appartenente alla collezione del chiamante. |
| `500` | Errore interno, compreso un errore di persistenza. |

Il catalogo legge `CARDS` non cancellate logicamente, i riferimenti dei cataloghi e tutte le righe `CARDS_ARTS`. `EXPANSIONS.is_active` non è usato come filtro: l'inattività non equivale alla cancellazione logica secondo lo schema v1.1. La collezione legge solo le righe `COLLECTIONS` del principal e la variante corrispondente in `CARDS_ARTS`; anche le carte cancellate logicamente sono escluse. Le letture sono JDBC e paginano lato database. `CARDS` ammette campi descrittivi nullabili nello schema: il contratto conserva tale nullabilità.

La composizione e il bilanciamento delle carte non sono approvati definitivamente. Le statistiche dimostrative non attestano valori di gioco definitivi. Le operazioni di scrittura amministrative del catalogo appartengono al contratto F10.

## Dati dimostrativi e verifica

Il set CR01 locale e la collezione dimostrativa sono inseriti dalle migrazioni V5/V6. Le fixture API descritte sotto restano isolate dai dati applicativi. [Seed corrente](../../springboot_app/app/README.md#set-iniziale-e-utente-dimostrativo-f01f05).

I test database usano fixture isolate: 25 creature ripartite in cinque gruppi da cinque e cinque equipaggiamenti. La proposta V2.1 è rispettata per distribuzione di rarità, energia dei gruppi e budget punti potenza; attacco e difesa sono solo valori di prova perché le statistiche non sono bilanciate. Le fixture creano due varianti grafiche e conteggi di collezione, lasciando intenzionalmente una carta solo nel catalogo per verificare che non compaia nella collezione del chiamante. Non sono account o righe demo inseriti nelle migrazioni di produzione; le URL usano il dominio riservato `example.invalid`.

Evidenza storica del branch sorgente: la prima esecuzione mirata del **2026-11-15** si è fermata al caricamento del contesto Spring per un conflitto nel nome del bean `cardCatalogRepository`; il nome del bean del repository F04 è stato reso esplicito. La ripetizione dei test non è stata eseguita. La compilazione di test è arrivata all'avvio del contesto, ma non costituisce esito positivo dei test. Restano da verificare query, risposte HTTP, filtri, proprietà della collezione e dati su PostgreSQL.

## Verifica dell’integrazione del 2026-11-21

Su richiesta dell’utente, integrate le modifiche di `feature/api-collezione-catalogo` (`3f01878`) in `test-connessione`, con base `8b358bd`. Risolti sei conflitti documentali conservando i contratti e le evidenze F01/F05/F07 più recenti. Adeguati i test importati a `/api/auth/signin`, Jackson 3, codici fazione `SAP`/`CYB`/`ALN`/`CLT`/`RAD` e filtro sull’espansione della fixture per non contare il seed CR01.

Ambiente: Windows, JDK 21.0.11 e PostgreSQL 18.6 in un container temporaneo dedicato, con database e chiave JWT di prova separati dall’applicazione. Il tentativo iniziale della suite si è fermato per una chiave JWT di prova non Base64; corretto il formato prima delle prove successive.

- `mvnw.cmd -o verify`: 212 test esistenti superati; gli otto test importati inizialmente non eseguibili per la dipendenza Jackson 2. Dopo l’adeguamento, due asserzioni hanno evidenziato i vecchi codici fazione nelle fixture, poi corretti.
- `mvnw.cmd -o "-Dtest=CardCollectionControllerDatabaseTests" verify`: otto test superati, senza fallimenti, errori o casi saltati; prodotto il JAR. Coperti letture catalogo e collezione, autenticazione, proprietà, varianti, filtri, paginazione, input non valido e CRUD amministrativo.
- `git diff --check` e controllo dei collegamenti relativi nei documenti modificati superati; nessun marcatore di conflitto residuo.

I 220 test sono passati in esecuzioni distinte: la suite completa non è stata ripetuta dopo le sole correzioni ai test importati. Browser, integrazione React, immagini Compose e distribuzione sul database applicativo non verificati da questa attività.

## Verifica dell'importazione parziale del 2026-11-22

Evidenza storica. Sul branch `feature/backend-catalog-and-tutorial`, con base `dev` (`73ad701`) e sorgente `test-connessione` (`19c97f4`), eseguito `mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" clean verify` con JDK 21.0.11 e PostgreSQL 18.6 in un container temporaneo dedicato: **220 test applicativi superati**, zero fallimenti, errori o casi saltati; JAR prodotto. Inclusi gli otto test `CardCollectionControllerDatabaseTests` e il test di migrazione originale, che verifica le nove migrazioni V1-V9. Il container di prova viene rimosso al termine; il database applicativo non viene usato.

Il build pulito elimina una copia obsoleta di V10 presente in `target/classes`: la migrazione non fa parte dei sorgenti importati o del JAR prodotto. Nessuna modifica al test `RoundConfigurationMigrationDatabaseTests`. Il motore supera separatamente **51 test JUnit**, inclusi i due controlli del mescolamento tutorial. [Verifica corrente del motore](../../springboot_app/game_engine/README.md#campagna).

Importati i 30 file selezionati sotto `springboot_app/` e otto documenti condivisi; il codice coincide con il branch sorgente. Escluse tutte le modifiche in `cinder-rift/`, `docs/FrontEnd/` e nelle migrazioni. Le immagini CR01 restano quelle disponibili prima dell'importazione; `imageUrl` conserva la nullabilità del contratto. Non eseguite prove browser o nuove chiamate HTTP tra i due servizi in questa attività.

## Integrazione React e verifica del 2026-11-22

Il client usa le due rotte di elenco, senza body nelle richieste GET né scelta del proprietario. Conserva `CardPage<T>` e i DTO canonici; la sola conversione della paginazione avviene tra interfaccia a base uno e query a base zero. La UI richiede `size=15`, nome crescente come default e filtri singoli per i codici categoriali. Nessun limite numerico è implicito; i campi vuoti sono omessi e zero viene conservato.

Catalogo e collezione hanno sorgenti distinte: il catalogo conserva tutte le arti nella stessa carta e consente di selezionarle nel dettaglio; la collezione conserva una riga per variante e i due contatori persistiti, senza dedurre gli hold F06. Gli elenchi contengono già i dettagli necessari: le rotte di dettaglio rimangono implementate solo nel backend. [Comportamento dell'interfaccia, verifiche e limiti](../FrontEnd/collezione-carte.md).

Nella copia di lavoro di `test-connessione` con base `9e0dd83` e modifiche non committate, `npm test` ha superato 33 test frontend e `npm run build` ha prodotto il bundle. Il client sorgente è stato verificato anche contro Spring locale: catalogo e collezione da 30 righe, filtro combinato, seconda pagina, intervallo invertito `400` e accesso senza Bearer `401`. Dopo la ricostruzione del solo frontend con Compose, gli stessi controlli sono passati attraverso Nginx sulla porta 8082, insieme alla lettura dei cinque equipaggiamenti, alla conservazione dei payload e al controllo del bundle e della salute. Usato l'account dimostrativo già documentato; sessioni di prova chiuse, nessuna scrittura su carte o copie. Nessuna modifica al codice Java o al contratto HTTP; suite backend non ripetuta. Browser non verificato: host di accesso non disponibile.

## Immagini del set CR01

Aggiornamento del **2026-11-27**. [V3](../../springboot_app/app/src/main/resources/db/migration/V3__create_f05_cards_and_decks_schema.sql) definisce lo schema completo delle carte e delle arti. [V5](../../springboot_app/app/src/main/resources/db/migration/V5__seed_initial_card_set.sql) crea direttamente le 30 carte CR01 e le arti `STANDARD` con URL `/img/cards/<nome-carta>.webp`, usando gli ID generati restituiti dall’inserimento delle carte. `source_image` conserva il nome originale. Non sono presenti `cards.code`, `transfer_and_discard` o `duration`; `flavor_text` rimane nello schema. V9/V10 sono rimosse e non servono riparazioni successive del seed.

I 30 file in [public/img/cards](../../cinder-rift/public/img/cards/) contengono soltanto l'illustrazione centrale ritagliata dagli originali forniti nella cartella locale `Carte/`, con nomi stampati verificati contro il seed V5. Sono WebP lossless, senza ridimensionamento o rigenerazione dell'illustrazione; cornici, pannelli del titolo, statistiche e testi sono esclusi. Il retro comune non rappresenta una carta e non entra nella migrazione. Gli originali restano esterni al repository; `source_image` ne conserva il nome originale.

La catena combinata V1–V8, V11–V15 e V18 è destinata a un database nuovo; non aggiorna automaticamente una vecchia cronologia Flyway. V12 aggiunge soltanto le tabelle PvP/storico e non modifica il catalogo o gli asset F04; V13/V14 aggiungono lo schema F03, V15 il ledger premi e V18 lo schema F06. Gli URL sono relativi all’origine del frontend: Vite e Nginx servono gli asset da `/img/cards/`. Ricostruire e distribuire anche il frontend con i file; il backend non serve queste immagini. La ricreazione del database applicativo resta un’operazione separata. Le verifiche datate sotto precedono questa riscrittura.

Verifica locale del **2026-11-22**, copia di lavoro di `test-connessione`: il test `RoundConfigurationMigrationDatabaseTests` passa con JDK 21.0.11 e PostgreSQL 18.6 in un container temporaneo dedicato. Flyway applica V1–V10 su schema vuoto e non applica ulteriori migrazioni al secondo avvio. Comando dalla cartella backend, con le variabili di prova documentate: `mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" "-Dtest=RoundConfigurationMigrationDatabaseTests" test`.

Controlli SQL separati, nello stesso database isolato, verificano tutte le 30 associazioni dopo l'installazione e l'aggiornamento di uno schema a V9: sostituzione di un URL precedente, conservazione di ID e metadati delle arti, carte, collezioni, mazzi e relative copie, esclusione di un'arte alternativa e di una carta esterna con lo stesso nome, rispetto del nome esatto e seconda esecuzione senza aggiornamenti. Le fixture di aggiornamento sono annullate con rollback; il database applicativo non è modificato. Suite backend completa, distribuzione Compose e browser non verificati da questa attività.

## Dati, copie e varianti grafiche

- Gli ID generati di utenti, carte e arti sono `int` auto-incrementali. `COLLECTIONS` eredita gli interi nella PK `(id_user, id_card, id_card_art)` e non genera nuovi identificativi.
- `CARDS_ARTS` ha PK `(id_card, art_code)`, `id_art` auto-incrementale univoco e unicità `(id_card, id_art)`. La FK composta della collezione garantisce che l'arte appartenga alla carta; l'URL dell'arte rimane nullable.
- `owned_replica` è obbligatorio e maggiore di zero; `tradable_replica` è obbligatorio e compreso fra zero e il possesso. Una tripla assente significa zero solo dopo una lettura riuscita. Il trasferimento dell'ultima copia elimina la riga.
- Le copie scambiabili disponibili sono `tradable_replica` meno la somma degli hold non scaduti della stessa tripla. Prenotare non modifica i due contatori. Prima di eliminare una riga occorre consumare o rilasciare gli hold attivi; non esiste una FK degli hold alla riga volatile di possesso.
- Al completamento F06, per ogni variante il cedente perde la quantità ceduta da entrambi i contatori; il ricevente aumenta soltanto `owned_replica`, con `tradable_replica` invariato o inizializzato a zero. Entrate e uscite della stessa variante non compensano il consumo di scambiabilità. [Regola canonica F06](scambi-mercato.md#copie-trasferite-al-completamento), documentata e non implementata.
- I mazzi scelgono esplicitamente `id_card_art`. Possesso per variante, effetti dei trasferimenti sui mazzi e disponibilità per il gioco richiedono validazione backend; le copie prenotate restano giocabili su decisione dell’utente del 2026-11-30, senza sottrarre gli hold dal possesso.
- Il [protocollo transazionale comune](Database/database-schema-v1.1.md#protocollo-transazionale-comune) usa il guard catalogo advisory di transazione approvato e implementato il 2026-11-30 nei servizi esistenti. [Lock e validazioni disponibili](scambi-mercato.md#infrastruttura-lock-e-validazioni-del-2026-11-30). La [prima versione F06](scambi-mercato.md#operazioni-esterne-e-invalidazione-forzata) estende il rifiuto delle cancellazioni/sostituzioni arti ai riferimenti aperti non scaduti; resta il rifiuto corrente per carte in collezioni o mazzi. Conversione forzata e pulizia automatica dei mazzi rinviate; integrazione F06 soltanto documentata.

## Da definire

- Conferma definitiva del regolamento V2.1, dei valori numerici e dei contenuti delle carte.
- Verifica browser di immagini mancanti, filtri, varianti e paginazione; comportamento implementato e descritto nella pagina FrontEnd, verifica browser ancora da eseguire.
- Compatibilità delle modifiche amministrative con flussi e dati di gioco non ancora presenti, da coordinare nelle funzionalità F03, F05 e F06.

## Collegamenti

- [Interfaccia catalogo e collezione](../FrontEnd/collezione-carte.md)
- [Schema dati v1.1](Database/database-schema-v1.1.md)
- [Catalogo e backoffice F10](gestione-amministrativa.md)
- [Accesso utenti F01](accesso-utenti.md)
- [Apertura pacchetti F03](acquisto-pacchetti.md)
- [Scambi F06](scambi-mercato.md)
- [Regolamento Versione 2.1](../Digital/regolamento-base.md)
- [Indice BackEnd](README.md)
