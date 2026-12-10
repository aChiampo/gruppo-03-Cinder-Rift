# Cinder-Rift — Frontend (collegato al backend Spring Boot)

Aggiornamento F10 del **2026-12-09**: nella scheda Gestione Carte del backoffice
ADMIN è disponibile [l'importazione CSV](../docs/FrontEnd/gestione-amministrativa.md#importazione-carte-da-csv-f10),
con modello, upload, esiti e aggiornamento catalogo. Il
[contratto server](../docs/BackEnd/importazione-carte-csv.md) definisce il formato.
Verificati 7 test con `node --test tests/cardImport.test.js` e build con
`npm.cmd run build -- --outDir ../.csv-import-build`, preservando `dist/` modificata.
Browser e flusso React/Spring live non verificati.

Il frontend comunica con il backend del gruppo (`gruppo-03-Cinder-Rift`) tramite le stesse chiamate API del frontend di riferimento.
Non esiste più la modalità "mock": per accedere serve il backend acceso.

## Pagine e integrazione

Stato allineato ai sorgenti il **2026-12-10**; le evidenze datate mantengono il proprio ambito originario.

| Pagina | Comportamento |
| --- | --- |
| Accesso e registrazione | Email/password; nickname e conferma password per la registrazione; CSRF e creazione sessione F01. |
| Home | Campagna, mazzi, richieste di amicizia, sfide pendenti e storico reali; contenuti editoriali separati dai dati account. |
| Catalogo e collezione | Letture F04 autenticate e distinte; filtri server, ordinamento crescente/decrescente, paginazione, varianti e copie persistite. |
| Mazzi | CRUD F05, copie per variante e destinazione, validazione del server. |
| Campagna e risultato | Selezione di un mazzo del server e codice stage; simulazione PvE F07; pagina risultato con round, scambi, replay e log originale. Ultimo risultato riapribile durante la sessione. |
| Negozio e dettaglio pacchetto | Catalogo F03, saldo, acquisto, pacchetti posseduti e apertura con rivelazione delle carte; marketplace pubblico F06 e trattative attive. |
| Profilo e impostazioni | Dati reali, modifica nickname/email/icona, storico e statistiche F08, logout e cancellazione del proprio account con conferma. |
| PvP e Amichevoli | Matchmaking Ranked con polling e sfide tra amici tramite F07/F13; risultato condiviso con PvE. |
| Backoffice | Schede carte, pacchetti e utenti riservate ad ADMIN; CRUD, CSV, cataloghi, effetti e profili slot secondo le API disponibili. |

Navigazione tramite hash URL, con cronologia e ricaricamento. JWT solo in memoria, rinnovo tramite cookie dopo ricaricamento, prima della scadenza e dopo rifiuto Bearer; rinnovo e uscita serializzati. Un rinnovo rifiutato con `401` riporta all’accesso. Nessun saldo economico viene dedotto dai punti classifica.

Il catalogo e la collezione usano il [contratto F04](../docs/BackEnd/collezione-carte.md); i dettagli sono già inclusi nelle risposte degli elenchi. La UI conserva riferimenti e valori nulli del backend, mostra un segnaposto per immagini mancanti e distingue ogni variante posseduta. Richiede 15 righe per pagina e traduce la numerazione della UI in base zero. I filtri categoriali hanno un solo valore; i limiti numerici vuoti sono omessi, senza escludere implicitamente statistiche nulle. [Comportamento completo F04](../docs/FrontEnd/collezione-carte.md).

Aggiornamento F05 del **2026-11-22**, su richiesta dell'utente: il builder mostra le varianti possedute tramite F04, in formato compatto, filtrate per il gruppo attivo (creature con energia non superiore al numero del round, equipaggiamenti nel gruppo dedicato). Il selettore unico include Round 1–5 ed Equipaggiamenti. Un clic riempie il primo dei cinque slot vuoti; il trascinamento sceglie lo slot. Sono gestiti copie disponibili nell'intero mazzo, rimozione, ricerca, caricamento ed errori. I metadati delle copie salvate provengono da F04; la validazione completa resta al server. Il contratto F05 persiste copie e destinazioni, senza le posizioni locali degli slot. [Comportamento e limiti](../docs/FrontEnd/gestione-mazzi.md).

## Risultato della battaglia F07

Aggiornamento del **2026-11-22**, su richiesta dell'utente: pagina dedicata ispirata a `mock-up-pagine/battle-result.png`, con banner dell'esito, partecipanti, creature, equipaggiamenti, selezione round e navigazione degli scambi. Il risultato della partita rimane quello del campo `outcome`; i dettagli visuali interpretano esclusivamente i marcatori correnti del log del motore. Valori assenti o ambigui sono indicati come non disponibili. Le immagini facoltative dal catalogo F04 non sostituiscono le statistiche del report.

Dopo una simulazione la pagina si apre automaticamente. Home e Campagna riaprono l'ultimo risultato della sessione; `#risultato-battaglia?round=1&scambio=2` seleziona una posizione nel risultato presente in memoria. Il replay non richiama il POST. Ricaricando la pagina il report in memoria non è più disponibile. Home, PVP e profilo leggono però lo storico persistito F08 e consentono di aprire i dettagli dei record disponibili; per PvE il record non contiene il titolo dello stage.

- [Comportamento del visualizzatore e limiti del log testuale](../docs/FrontEnd/sfide-simulazione.md#risultati-e-replay).
- [Verifica documentale e frontend del 2026-11-23](../docs/report/2026-11-23-allineamento-documentazione.md).

Verifica frontend: **54 test superati**, build Vite riuscita. Il browser non è disponibile nell'ambiente: confronto visivo, controlli interattivi e integrazione con Spring non verificati in questa attività. Payload, servizi API e backend invariati.

## Immagini delle carte CR01

Aggiornamento del **2026-11-22**, su richiesta dell'utente: le 30 illustrazioni centrali del set CR01 sono ritagliate dagli originali `Carte/` e salvate come WebP lossless in [public/img/cards](public/img/cards/), con nomi descrittivi distinti. Il retro comune è escluso. I file conservano i pixel del ritaglio originale senza ridimensionamento; non contengono cornici, pannelli dei nomi, statistiche o testi di gioco.

`npm run build` copia i file in `dist/img/cards/`. Dal 2026-11-27 la migrazione backend V5 crea direttamente le arti `STANDARD` con gli URL della stessa origine `/img/cards/<nome-carta>.webp`, usando gli ID generati delle carte. V9/V10 sono rimosse e la catena corrente comprende 16 migrazioni, V1–V8, V11–V16, V18 e V19. V12 aggiunge tabelle PvP; le versioni già applicate con checksum diversi richiedono un riallineamento concordato, secondo il [README backend](../springboot_app/app/README.md#migrazioni-flyway-f01). Distribuire insieme backend aggiornato e frontend ricostruito. Il componente F04 legge già `imageUrl` e conserva il segnaposto per immagini assenti o non caricabili. [Associazione e aggiornamento dei dati](../docs/BackEnd/collezione-carte.md#immagini-del-set-cr01).

## Verifiche

Dalla cartella `cinder-rift/`, con Node.js e le dipendenze installate:

```text
node --test tests/*.test.js
npm run build
```

Non è definito uno script npm `test`: il comando Node esegue i file di test presenti nel checkout. Verifica del **2026-12-10** durante l’allineamento documentale: **11 test superati** (7 CSV e 4 di rendering/accesso al backoffice). Il primo tentativo nel sandbox era bloccato da `spawn EPERM`; la ripetizione autorizzata fuori dal sandbox è riuscita. Nessuna nuova build, prova browser o integrazione live in questa revisione. I conteggi datati sotto si riferiscono alle rispettive versioni storiche della suite.

I test verificano servizi e rendering statico con fixture isolate nei test. Non sostituiscono una verifica browser contro Spring/PostgreSQL. Il build aggiorna `dist/`, già versionata. Per servire il build localmente: `npm run preview`.

Verifica F05 del **2026-11-22**: 44 test frontend superati e build riuscita, incluse le verifiche del selettore, degli slot e dei limiti energetici inclusivi dei cinque round. Trascinamento nativo e flusso browser contro il backend non verificati in questa attività.

Verifica F04 del **2026-11-22**: 33 test frontend superati e build riuscita. Client sorgente verificato contro Spring locale: 30 carte nel catalogo e 30 righe nella collezione dimostrativa, filtro combinato, seconda pagina, `400` per intervallo invertito e `401` senza token. Nessuna modifica ai payload o al codice backend. Browser non verificato perché l'host di accesso non è disponibile.

## Avvio con Docker Compose

Usare la procedura Compose esistente dalla radice del repository. Il Dockerfile di questa cartella accetta solo `VITE_API_URL` e serve il build con Nginx sulla porta 8082; il proxy inoltra `/api/` a Spring mantenendo il prefisso.

Per applicare modifiche del frontend in locale: `docker compose --file compose.yaml up --detach --build --no-deps --wait react` dalla radice. Eventuali argomenti obsoleti di modalità dimostrativa non attivano modalità alternative: l'app usa il backend reale.

## Fonti e limiti

- [API frontend e stato degli endpoint](../docs/BackEnd/GUIDA-API-FRONTEND.md)
- [Autenticazione e profili F01](../docs/BackEnd/accesso-utenti.md)
- [Mazzi F05](../docs/BackEnd/gestione-mazzi.md)
- [Battaglie PvE F07](../docs/BackEnd/app-battaglie-api.md)
- [Collezione F04](../docs/BackEnd/collezione-carte.md)
- [Pacchetti F03](../docs/BackEnd/acquisto-pacchetti.md)
