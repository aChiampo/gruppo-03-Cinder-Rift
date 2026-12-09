# Interfaccia di backoffice

ID: F10 · Perimetro: confermato; specifica in approfondimento.
Implementazione: il backoffice amministrativo in `cinder-rift/` ([BackofficeScreen](../../cinder-rift/src/screens/BackofficeScreen.jsx)) espone le schede **Gestione Carte** (`F10`), **Gestione Pacchetti** (`F03`) e **Gestione Utenti** (`F01`, integrata il **2026-12-09** su `/api/admin/users` tramite [UserManagementTab](../../cinder-rift/src/components/backoffice/UserManagementTab.jsx) e [adminUserService](../../cinder-rift/src/services/adminUserService.js)). Responsabile: DA DEFINIRE (Web Developer).
Fonte: traccia, risposte e chiarimenti del gruppo; le decisioni note sono riportate sotto.
Fonte dell'approfondimento: regolamento Versione 2.1, proposta per il prototipo e le prove di bilanciamento; integrazione documentale approvata, regole definitive da confermare.
Ultimo aggiornamento significativo: **2026-12-09**, integrata nel client React la terza scheda **Gestione Utenti** collegata alle API `/api/admin/users` con verifica della build di produzione Vite (`npm run build`); verifiche end-to-end su browser e backend live non eseguite. La propagazione dei confini F13 e dei requisiti di cleanup account risale al 2026-11-18; l'allineamento al regolamento Versione 2.1 al 2026-11-09; la decisione F03 del 2026-11-04 conferma un solo pacchetto per offerta.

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

## Importazione carte da CSV (F10)

Implementazione del **2026-12-09**, su richiesta dell'utente: nella scheda
**Gestione Carte**, il pannello espandibile **IMPORTA CARTE DA CSV** permette di
scaricare il modello, selezionare un file e inviarlo. Il formato e le regole
server sono definiti esclusivamente nel [contratto canonico CSV](../BackEnd/importazione-carte-csv.md).

[CardImportPanel](../../cinder-rift/src/components/backoffice/CardImportPanel.jsx)
mostra istruzioni, nome e dimensione del file. Il client verifica estensione,
dimensione e file vuoto prima dell'invio; contenuti, riferimenti e unicità sono
validati dal server. Durante l'upload disabilita selezione e invio; il pulsante
resta disabilitato senza un file valido. Gli errori mostrano il dettaglio server
e, se disponibili, record e campo da correggere.

Il successo mostra il numero di carte create, svuota la selezione, notifica
l'esito e aggiorna elenco e lookup. Un errore nel successivo aggiornamento non
viene presentato come un fallimento dell'importazione già salvata. Restano
applicati i filtri dell'elenco; una carta appena creata può non corrispondervi.
Il testo invita a verificare il catalogo dopo errori di rete o timeout prima
di ripetere un invio che potrebbe essere già stato completato.

`cardImportService` invia `FormData` attraverso il client F01 condiviso,
lasciando al browser l'intestazione multipart e il boundary. Il budget client
dell'importazione è 60 secondi; il rinnovo dopo `401` riusa il file una sola
volta, senza introdurre retry per rete o altri errori. Le richieste JSON
esistenti mantengono il comportamento precedente. La visibilità resta limitata
al backoffice ADMIN, con autorizzazione effettiva sul server.

## Verifiche

- **2026-12-09, import CSV**: `node --test tests/cardImport.test.js` da `cinder-rift/`, **7 test superati**; build `npm.cmd run build -- --outDir ../.csv-import-build` riuscita (**1.594 moduli**), in una cartella temporanea per preservare le modifiche locali a `dist/`. Verifica API/DB separata: **89 test backend mirati superati**. Comandi, ambiente e limiti nel [contratto CSV](../BackEnd/importazione-carte-csv.md#implementazione-e-verifiche-del-2026-12-09). Browser ed end-to-end React/Spring live non verificati.

- **2026-12-09**: `npm --prefix cinder-rift run build` (`vite build`) completato con esito positivo (`1592 modules transformed`, bundle aggiornato in `cinder-rift/dist/`). Non sono stati eseguiti test automatizzati di componente o verifiche integrate in browser contro un backend avviato.

## Implicazioni della proposta di regolamento

- Le [caratteristiche delle creature](../Digital/regolamento-base.md#5-caratteristiche-delle-creature) e gli [equipaggiamenti](../Digital/regolamento-base.md#7-equipaggiamenti) sono riferimenti di dominio proposti per la futura gestione delle carte.
- Campi modificabili, validazioni ed esiti delle API carte e pacchetti sono definiti nei contratti canonici [F10](../BackEnd/gestione-amministrativa.md) e [F03](../BackEnd/acquisto-pacchetti.md#catalogo-implementato-migrazione-e-api); altre operazioni restano da definire. La proposta non assegna privilegi ai ruoli e non approva un modulo amministrativo.

## Configurazione artwork

Per i pacchetti selezionare una configurazione esistente tramite la FK diretta definita in [F03](../BackEnd/acquisto-pacchetti.md#tipi-e-probabilità-degli-artwork); non inviare percentuali come proprietà scrivibili del pacchetto. Per le carte, usare soltanto i quattro `artCode` ammessi dal [contratto F10](../BackEnd/gestione-amministrativa.md). Non sono previsti Showcase o livelli di effetti speciali. Il modulo carte e l'importazione CSV gestiscono queste varianti; il CRUD HTTP delle probabilità resta escluso.

## Da definire

- Permessi di dettaglio per le operazioni amministrative, schermate e validazioni; accesso di `USER` al namespace amministrativo escluso.

## Collegamenti

- [Servizio backoffice](../BackEnd/gestione-amministrativa.md)
- [Accesso](accesso-utenti.md)
- [Offerte di pacchetti](acquisto-pacchetti.md)
- [Regolamento Versione 2.1](../Digital/regolamento-base.md)
- [Indice FrontEnd](README.md)
