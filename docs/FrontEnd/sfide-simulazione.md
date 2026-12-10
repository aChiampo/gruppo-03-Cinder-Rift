# Sfide tra utenti

ID: F07 · Perimetro: confermato; client PvE, PvP/Ranked e Amichevoli integrati.
Implementazione: React usa i contratti F07/F08 esistenti e conserva l'ultimo report in memoria. Responsabile: DA DEFINIRE (Web Developer).
Ultimo aggiornamento significativo: **2026-12-10**, introduzione narrativa, schede delle missioni e sesto stage della campagna.

## Integrazione PvE implementata

Per endpoint, header, payload, codici di errore e vincoli temporali usare esclusivamente [API delle battaglie PvE](../BackEnd/app-battaglie-api.md). `BattleScreen` e `battleService` chiamano l'endpoint applicativo con la sessione F01; questa pagina descrive soltanto il client. Orchestrazione, validazione, pulizia del resoconto, lock e recupero sono definiti in [App battaglie](../BackEnd/app-battaglie.md).

La schermata carica i mazzi dell'utente e mostra nome e numero di carte, mantenendo l'ID solo come valore della richiesta. Lo stage è scelto da un menu con gli alias numerici documentati da `1` a `6`, che inviano `POST /api/battle/pve/{stageId}`; non esiste un endpoint di scoperta degli stage. La mappa dei nomi e degli ID è definita nel [contratto API PvE](../BackEnd/app-battaglie-api.md). Al successo apre `BattleResultScreen`; il backend conserva l'esito e attribuisce il premio, mentre la lettura dello storico resta separata.

La pagina affianca l'introduzione di THE COBALT SOVEREIGN al pannello «NUOVA BATTAGLIA PvE» in due colonne di uguale larghezza; fino a 1100 px i pannelli sono impilati. Lo sfondo della sola pagina Campagna usa `public/img/Sfondi/fase-3.webp`, con un livello scuro per mantenere leggibili i contenuti. Il menu conserva la selezione del mazzo e propone i cinque miniboss e il boss finale. Dopo la selezione compaiono nome, area, fazione, ruolo e lore, senza il testo «Missione» della versione precedente, rimosso su richiesta dell'utente. «GESTISCI I MAZZI» precede il pulsante battaglia e usa lo stile delineato compatto; «BATTAGLIA» usa lo stile primario blu a tutta larghezza e resta associato al form anche se collocato dopo di esso. Il pulsante avvia lo stage selezionato ed è disabilitato senza mazzo o durante la simulazione. La lore resta consultabile anche senza mazzi disponibili; gli aggiornamenti narrativi sono annunciati tramite una regione live. [Fonte e adattamento narrativo](../Digital/lore-identita-carte.md#campagna-the-cobalt-sovereign).

Verifica del **2026-12-10**: build Vite e quattro test esistenti di rendering/navigazione di `App` superati dopo lo scambio dei pulsanti e l'aggiunta dello sfondo. Rendering server con sessione e mazzi simulati: contenitore condiviso dei pannelli, corrispondenza dei sei nomi con le configurazioni del motore, lore di ogni selezione e assenza del testo «Missione», ordine e stili scambiati dei pulsanti, associazione del submit al form, pulsante disabilitato senza mazzo e durante la simulazione, consultazione della lore senza mazzi. Nella verifica iniziale erano superati anche 11 test frontend e 87 test JUnit del motore; la suite motore non è stata rieseguita per queste modifiche di presentazione. Browser non disponibile; interazioni reali, responsive visivo e flusso React/applicazione live non verificati.

## Flusso client PvP implementato

Le API richiedono Bearer JWT F01 e derivano l'utente dal token. Il browser chiama l'applicazione, mai direttamente `game_engine`. Le schermate React consumano i report restituiti dagli endpoint; per payload e codici autorevoli vedere [contratto BackEnd F07](../BackEnd/sfide-simulazione.md).

### Coda Ranked

1. Selezionare un mazzo e inviare `POST /api/pvp/queue` con `{"deckId": 17}`.
2. Se la risposta è `202`, il body contiene `ticketId`, `status: "WAITING"` e nessun `battle`. Conservare l'ID e interrogare `GET /api/pvp/queue/{ticketId}` per il polling.
3. `GET` restituisce `200` con `WAITING`, `MATCHED` o `CANCELLED`. Quando `MATCHED`, il campo `battle` contiene il report persistito; presentarlo all'utente senza ricostruire il risultato dal solo stato.
4. Se `POST` trova e completa subito un match, restituisce direttamente `200` con `status: "MATCHED"` e `battle`, senza necessità di polling.
5. Per interrompere l'attesa inviare `DELETE /api/pvp/queue/{ticketId}`. Se ancora `WAITING`, la risposta `200` ha stato `CANCELLED`; se il ticket è già stato preso o abbinato, gestire `409` e leggere lo stato con `GET`.

In caso di errore del motore, la richiesta che ha avviato il match fallisce: il ticket del chiamante passa a `CANCELLED` e quello dell'avversario torna `WAITING`. Il client deve mostrare l'errore e consentire una nuova iscrizione; il backend non definisce retry automatici o un intervallo di polling.

### Sfide Amichevoli

1. Scegliere un amico con relazione accettata (F13 lo espone nell'elenco `friends`) e inviare `POST /api/pvp/challenges` con `{"opponentUserId": 24, "deckId": 17}`. `201` restituisce la sfida `PENDING`.
2. Usare `GET /api/pvp/challenges` per ricevere `{ "incoming": [...], "outgoing": [...] }`; gli elenchi contengono le sfide pendenti in entrata e in uscita.
3. Interrogare `GET /api/pvp/challenges/{challengeId}` per il polling. Entrambi i partecipanti possono leggere la sfida; dopo l'accettazione il body include anche `battle`.
4. L'opponent sceglie il proprio mazzo e invia `POST /api/pvp/challenges/{challengeId}/accept` con `{"deckId": 31}`. Il `200` restituisce lo stato `COMPLETED` e il report `FRIENDLY`.
5. L'opponent può rifiutare inviando `POST /api/pvp/challenges/{challengeId}/decline` senza body: risposta `200`, stato `DECLINED`. Il challenger usa la stessa rotta per annullare la propria sfida: risposta `200`, stato `CANCELLED`.

Auto-sfida produce `400`; un utente non amico o non partecipante non può accedere alle operazioni protette (`403`); ID inesistente produce `404`; transizioni non più valide producono `409`; mazzi non giocabili producono `422`. Una chiamata al motore fallita durante l'accettazione lascia la sfida `PENDING`, senza report, e il client può mostrare l'errore senza simulare un esito.

Il polling è HTTP; il backend non dichiara un intervallo o una strategia di backoff da imporre al client. Non ci sono WebSocket o SSE. I payload non comprendono snapshot inviati dal browser: il server valida e fotografa i mazzi selezionati.

## Report e storico

Il report PvP è contenuto in `battle` ed è una voce F08 con `mode`, `playerAId`, `playerBId`, `winnerId`, `outcome`, `deckASnapshot`, `deckBSnapshot`, `battleLog`, `rankingDelta` e `createdAt` (oltre all'ID). Per Ranked l'oggetto include anche `rewards`; per Friendly la proprietà è assente e non vengono accreditate Scaglie. `rankingDelta` è fisso a `0`, senza Elo o classifica.

L'interfaccia React carica `GET /api/battles/history` per la Home e la sezione statistiche del profilo. Un account senza partite mostra uno stato vuoto; per i record esistenti usa esito, modalità, data e profili pubblici reali disponibili. L'API non espone punteggio round di una partita né nome dell'avversario PvE, quindi il frontend non li inventa. Il contratto è canonico in [Storico F08](../BackEnd/storico-partite.md). Non esiste un indicatore backend dello stato online: la schermata PVP mostra esclusivamente «ricerca in corso» o «avversario trovato» dopo un match reale.

## Risultati e replay

`BattleResultScreen` è condivisa dai risultati PvE, PvP e Amichevoli. `parseBattleReport` interpreta i marcatori riconosciuti del log per mostrare round, creature, equipaggiamenti, statistiche e scambi simultanei; non deduce il vincitore dai nomi. Dati mancanti, ambigui o non riconosciuti restano indisponibili e il log originale è sempre consultabile. Il replay è locale e non effettua nuove simulazioni: Play riproduce gli scambi e al termine mostra l'esito e il resoconto; `>` avanza di uno scambio e sull'ultimo mostra subito l'esito; `|>` salta direttamente al risultato completo.

Lo storico F08 non restituisce `stageId` o `stageTitle`, quindi le partite PvE archiviate sono indicate come “Campagna”. La Home può aggiungere il titolo restituito dalla risposta PvE solo quando il log coincide con l'ultimo record dello storico e la risposta è ancora disponibile nella sessione corrente; il frontend non deduce lo stage dal log.

Aggiornamento F07 del **2026-12-06**: il motore include anche la valutazione dei bonus condizionali nelle righe `[EFFECT]`. Il formato `Scambio` resta invariato e le statistiche mostrate sono quelle effettive prima dei danni. Le condizioni e il minimo d'attacco sono definiti nel [contratto backend](../BackEnd/app-battaglie.md#attivazione-e-responsabilità-degli-effetti); il client conserva il log senza ricalcolare gli effetti.

## Collegamenti

- [Servizio e contratto PvP F07](../BackEnd/sfide-simulazione.md)
- [Storico F08](storico-partite.md)
- [API PvE](../BackEnd/app-battaglie-api.md)
- [Amicizie F13](amicizie.md)
- [Indice FrontEnd](README.md)
