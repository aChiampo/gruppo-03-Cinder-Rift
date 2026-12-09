# Interfaccia di backoffice

ID: F10 · Perimetro: confermato; specifica in approfondimento.
Implementazione: il backoffice amministrativo in `cinder-rift/` ([BackofficeScreen](../../cinder-rift/src/screens/BackofficeScreen.jsx)) espone le schede **Gestione Carte** (`F10`), **Gestione Pacchetti** (`F03`) e **Gestione Utenti** (`F01`). La scheda carte usa lookup amministrativi completi, crea espansioni e rarità, visualizza e assegna effetti con parametri guidati; la scheda pacchetti crea e seleziona profili di probabilità degli slot. La scheda utenti usa `/api/admin/users` tramite [UserManagementTab](../../cinder-rift/src/components/backoffice/UserManagementTab.jsx) e [adminUserService](../../cinder-rift/src/services/adminUserService.js). Responsabile: DA DEFINIRE (Web Developer).
Fonte: traccia, risposte e chiarimenti del gruppo; le decisioni note sono riportate sotto.
Fonte dell'approfondimento: regolamento Versione 2.1, proposta per il prototipo e le prove di bilanciamento; integrazione documentale approvata, regole definitive da confermare.
Ultimo aggiornamento significativo: **2026-12-09**, integrazione della gestione amministrativa di lookup, espansioni, rarità, profili slot ed effetti carta con le API disponibili. Verifiche end-to-end su browser e backend live non eseguite. La scheda utenti era stata integrata il 2026-12-09; la propagazione dei confini F13 e dei requisiti di cleanup account risale al 2026-11-18; l'allineamento al regolamento Versione 2.1 al 2026-11-09; la decisione F03 del 2026-11-04 conferma un solo pacchetto per offerta.

Aggiornamento del **2026-11-24**: il backend dispone del [CRUD pacchetti F03](../BackEnd/acquisto-pacchetti.md#catalogo-implementato-migrazione-e-api), riservato ad `ADMIN`; l’interfaccia amministrativa è presente in `cinder-rift/`. Formato della descrizione, anteprime complete F04, validazioni e rifiuto di modifiche ai pacchetti utilizzati seguono quel contratto.

## Obiettivo e decisioni note

- Interfacce di gestione delle carte, dei pacchetti e degli account utente (`F01`).
- Consentire agli utenti autorizzati di gestire prezzo e configurazione del singolo pacchetto, secondo i contratti canonici BackEnd di F03/F10; ogni offerta contiene un solo pacchetto.
- Il backend riserva il namespace amministrativo ad `ADMIN`, come indicato nel [contratto F10](../BackEnd/gestione-amministrativa.md#obiettivo-e-decisioni-note). Il client deve gestire `401` e `403`; nascondere le funzioni nell’interfaccia non sostituisce il controllo server. Allineamento documentale: **2026-11-12**, su richiesta dell’utente.
- Le API F01 per elenco, filtro, cambio ruolo e cancellazione amministrativa sono descritte nel [contratto backend](../BackEnd/gestione-amministrativa.md#gestione-amministrativa-utenti-f01). Per cambio ruolo e cancellazione amministrativa il client invia Bearer JWT senza CSRF; l'ultimo amministratore attivo non può essere retrocesso o cancellato.
- Le [amicizie F13](amicizie.md) restano funzioni personali anche per `ADMIN`: non è prevista un'interfaccia per eliminare richieste o amicizie tra altri utenti. La cancellazione account F01 mantiene i propri permessi distinti; il cleanup F13/F06 è integrato nella stessa transazione server-side.

## Scheda Gestione Utenti (F01)

La terza tab **GESTIONE UTENTI** in [BackofficeScreen](../../cinder-rift/src/screens/BackofficeScreen.jsx) è accessibile esclusivamente agli account con ruolo `ADMIN` (`canAccessBackoffice`) e utilizza il client reale senza modalità mock:

- **Ricerca, filtri e paginazione:** barra di ricerca testuale su `nickname` o `email` (max 100 caratteri, con debounce a 300 ms e invio immediato tramite pulsante `Cerca` o tasto Invio), filtro ruolo (`Tutti i ruoli`, `USER`, `ADMIN`), opzione `Mostra account eliminati` (`includeDeleted`), pulsante `Reset`, pulsante `Aggiorna` e paginazione tramite il componente condiviso `Pagination` (20 elementi per pagina, mappati su `page` 0-based verso il backend).
- **Elenco utenti:** mostra per ciascun record `#id`, avatar (`iconUrl` con fallback), `nickname`, `email`, badge ruolo (`ADMIN` evidenziato rispetto a `USER`), badge stato (`Attivo` / `Eliminato` da `deleted`), `rankingPoints`, `registrationDate` formattata secondo la locale `it-IT` e il contrassegno `Account corrente` quando `item.id === user?.id`.
- **Azioni amministrative e conferme:** per gli account attivi (`deleted === false`) espone `Promuovi ad ADMIN` / `Retrocedi a USER` e `Elimina account`; sugli account eliminati (`deleted === true`) le azioni sono nascoste, mentre sull’account attualmente autenticato (`item.id === user?.id`) restano disabilitate con spiegazione. Entrambe le mutazioni richiedono conferma tramite finestra modale accessibile (`role="dialog"`, `aria-modal="true"`), evidenziando per la cancellazione la revoca immediata delle sessioni e dei token di recupero nonché il cleanup di amicizie e annunci/trattative aperti.
- **Stati UI e feedback:** caricamento, elenco vuoto ed errori HTTP (`403`, `404`, `409` da `ProblemDetail`) sono resi tramite `RequestState` e `AdminErrorBanner`; promozioni, retrocessioni ed eliminazioni riuscite mostrano una notifica `Toast` e ricaricano l’elenco.

Per payload, parametri ammessi, vincoli di sicurezza e codici di errore fa fede il [contratto canonico BackEnd](../BackEnd/gestione-amministrativa.md#gestione-amministrativa-utenti-f01).

## Scheda Gestione Carte e cataloghi (F10)

La scheda usa `GET /api/admin/catalog-lookups` per popolare i filtri e i selettori con tutte le fazioni, i tipi, le rarità e le espansioni attive, anche se non sono ancora associate a carte. I pulsanti **Nuova Espansione** e **Nuova Rarità** aprono modali collegate a `GET/POST /api/admin/expansions` e `GET/POST /api/admin/rarities`; il salvataggio ricarica i lookup e mostra conferma via `Toast`. Gli errori della richiesta, inclusi `400` e `409`, sono mostrati con `AdminErrorBanner`.

La modale carta usa gli stessi lookup completi e carica il catalogo effetti da `GET /api/admin/effects`. La sezione **Effetti carta** precompila le associazioni esistenti, rende i campi a partire da `parameterSpecs`, offre selezioni guidate delle fazioni quando richieste, permette di riordinare o rimuovere gli effetti e invia `effects` tramite `POST/PUT /api/admin/cards`. Le righe del catalogo mostrano badge compatti per gli effetti associati.

## Scheda Gestione Pacchetti e profili slot (F03)

I selettori di rarità, fazione, tipo ed espansione usano i lookup completi del catalogo amministrativo. I profili slot sono caricati indipendentemente dai pacchetti tramite `GET /api/admin/slot-pull-types`, così sono selezionabili anche prima di essere referenziati. **Nuovo Tipo di Slot** invia `POST /api/admin/slot-pull-types` da una modale con un campo per ogni rarità attiva; il totale, calcolato a quattro decimali, è visibile in tempo reale e l’invio resta disabilitato finché non è esattamente `100.0000`. Dopo la creazione, i profili vengono ricaricati e resi disponibili nei selettori.

Per endpoint, payload, autorizzazioni e regole server fanno fede i contratti canonici [gestione amministrativa F10](../BackEnd/gestione-amministrativa.md) e [configurazione pacchetti F03](../BackEnd/acquisto-pacchetti.md).

## Verifiche

- **2026-12-09**: `npm --prefix cinder-rift run build` (`vite build`) completato con esito positivo: 1595 moduli trasformati, bundle aggiornato in `cinder-rift/dist/`. `git diff --check` superato. Non sono stati eseguiti test automatizzati di componente né verifiche integrate in browser contro un backend avviato.

## Implicazioni della proposta di regolamento

- Le [caratteristiche delle creature](../Digital/regolamento-base.md#5-caratteristiche-delle-creature) e gli [equipaggiamenti](../Digital/regolamento-base.md#7-equipaggiamenti) sono riferimenti di dominio proposti per la futura gestione delle carte.
- Campi modificabili, validazioni ed esiti delle API carte e pacchetti sono definiti nei contratti canonici [F10](../BackEnd/gestione-amministrativa.md) e [F03](../BackEnd/acquisto-pacchetti.md#catalogo-implementato-migrazione-e-api); altre operazioni restano da definire. La proposta non assegna privilegi ai ruoli e non approva un modulo amministrativo.

## Configurazione artwork

Per i pacchetti selezionare una configurazione artwork esistente tramite la FK diretta definita in [F03](../BackEnd/acquisto-pacchetti.md#tipi-e-probabilità-degli-artwork); non inviare percentuali artwork come proprietà scrivibili del pacchetto. I profili di probabilità degli slot sono invece consultabili e creabili nella UI. Per le carte, usare soltanto i quattro `artCode` ammessi dal [contratto F10](../BackEnd/gestione-amministrativa.md). Non sono previsti Showcase o livelli di effetti speciali.

## Da definire

- Permessi di dettaglio per le operazioni amministrative, schermate e validazioni; accesso di `USER` al namespace amministrativo escluso.

## Collegamenti

- [Servizio backoffice](../BackEnd/gestione-amministrativa.md)
- [Accesso](accesso-utenti.md)
- [Offerte di pacchetti](acquisto-pacchetti.md)
- [Regolamento Versione 2.1](../Digital/regolamento-base.md)
- [Indice FrontEnd](README.md)
