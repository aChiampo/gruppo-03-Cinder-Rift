# Scambi privati e marketplace

Correzione accesso del **2026-12-09**: `ADMIN` può raggiungere Scambi dal Negozio. Il blocco derivava dalle letture di inventario F03 richieste prima di mostrare le sezioni, ora autorizzate anche per gli amministratori secondo il [contratto F03](../BackEnd/acquisto-pacchetti.md#autorizzazioni-e-percorsi); i permessi di visibilità F06 restano quelli del [contratto scambi](../BackEnd/scambi-mercato.md).

ID: F06 · Perimetro: confermato; specifica tecnica nel contratto BackEnd.
Implementazione: marketplace pubblico, pubblicazione, consultazione dei propri annunci e lista/dettaglio delle trattative attive integrati nel Negozio.
Fonte: traccia, risposte e chiarimenti del gruppo; le decisioni note sono riportate sotto.
Ultimo aggiornamento significativo: **2026-12-09**, aggiunta la scheda “I miei annunci” e l’annullamento delle proprie pubblicazioni tramite API F06; il contratto canonico e il report backend restano invariati. La UI non mostra il livello perché `PublicUserProfile` espone `rankingPoints`, non `level`, e non mostra richieste rifiutate perché F06 le rimuove dalle trattative attive senza conservarne uno storico. Build frontend verificata; test API/browser non eseguiti.

## Obiettivo e decisioni note

- Presentare proposte private oppure pubbliche nel marketplace. La UI attuale copre annunci pubblici, pubblicazione, avvio di trattative pubbliche, dettaglio delle proposte attive e azioni F06 di consenso, rifiuto e controproposta.
- Mostrare carte e crediti offerti/richiesti, consenso delle parti e scadenza autorevole restituita dal server per proposte pubbliche e private, secondo il [contratto canonico F06](../BackEnd/scambi-mercato.md#flussi). La durata confermata è due giorni dalla creazione dell’annuncio; avvio, controproposte e ripubblicazione non rinnovano il termine.
- Lo scambio di carte e crediti è approvato dal committente.
- L'avvio di scambi privati e la prosecuzione di quelli esistenti dopo rimozione dell'amicizia seguono il [contratto F06](../BackEnd/scambi-mercato.md#amicizie-e-cancellazione-degli-account), collegato a [F13](amicizie.md). L'interfaccia deve distinguere l'impossibilità di avviare un nuovo privato dalla possibilità di proseguire una trattativa già esistente, senza rinnovarne la scadenza.
- Il client segue il cleanup account aggiornato il **2026-11-30** nel [contratto F06](../BackEnd/scambi-mercato.md#amicizie-e-cancellazione-degli-account): gli annunci aperti coinvolti sono eliminati senza ripubblicazione e lo storico completato è conservato. Messaggi e notifiche restano rinviati.

## Integrazione del contratto definito

Le rotte, i payload, i limiti e i filtri sono definiti nel [contratto canonico HTTP](../BackEnd/scambi-mercato.md#endpoint-necessari). Le viste usano il marketplace paginato, i propri annunci (`GET /api/announcements?scope=mine`), il catalogo F04 completo, le varianti scambiabili del principal, i profili pubblici F01 e le trattative attive F06. La scheda “I miei annunci” mostra le offerte originali, la visibilità e lo stato restituito dall’API. Per un annuncio ancora aperto, il pubblicatore può annullarlo con `POST /api/announcements/{announceId}/cancellations`; l’annuncio scompare dal marketplace e il server ne conserva lo stato `CANCELLED` (oppure `EXPIRED` se la scadenza è già trascorsa). Non viene effettuata una cancellazione fisica. La pubblicazione invia entrambe le offerte richieste dal contratto, con Scaglie `"0"` e quantità carta limitate alla disponibilità restituita. Il pulsante “Scambia” esegue `START`, poi apre il dettaglio della trattativa; da lì il client legge la versione corrente, visualizza offerte e consensi e può accettare, rifiutare o sostituire l’intera proposta quando negoziabile. Le azioni usano gli endpoint F06 già documentati; dati, pagine, disponibilità e consensi restano autorevoli sul server.

L’accettazione invia la versione corrente e mostra il trade restituito dal server se si registra il secondo consenso. Il rifiuto visualizza l’esito e aggiorna gli elenchi; una controproposta invia entrambi i lati, le Scaglie e la versione attesa, quindi mostra la versione e i consensi aggiornati. Un conflitto di versione ricarica il dettaglio autorevole. Il catalogo è usato per scegliere le carte dell’altro partecipante; le nuove carte offerte dal principal provengono dalle varianti scambiabili F06, mentre il lato corrente può essere mantenuto nell’editor. Non viene dedotta disponibilità per il lato dell’altro partecipante.

Gli elenchi di annunci e trattative consumano la paginazione server; il catalogo F04 e le varianti scambiabili sono letti attraverso pagine API. Il client non calcola disponibilità né modifica consensi. Un hold F06 non disabilita l’uso della carta nei mazzi o nel gioco.

Su richiesta dell’utente, niente chiavi di idempotenza, deduplicazione, retry automatici o workflow di recovery; errori e normali aggiornamenti delle viste restano necessari. L’aggiornamento della scambiabilità compete alla collezione: dal **2026-12-07** è disponibile il [PATCH F04 della propria variante](../BackEnd/collezione-carte.md#aggiornamento-della-scambiabilita). F06 non espone uno storico dei rifiuti: il client mostra le sole trattative attive e i relativi consensi, non inventa un filtro “Rifiutate”. Il profilo pubblico non espone un livello utente; non si deduce un livello dai punti classifica.

## Attività rinviate

- Creazione e avvio di annunci privati e consultazione dello storico degli scambi completati.
- Presentazione dedicata degli errori di conflitto e degli stati terminali restituiti dal server.
- Rappresentazione dello storico con un partecipante eliminato e aggiornamento delle viste dopo cleanup account o rimozione amicizia, senza duplicare il contratto server.

## Collegamenti

- [Servizio scambi](../BackEnd/scambi-mercato.md)
- [Amicizie F13](amicizie.md)
- [Accesso e cancellazione account F01](accesso-utenti.md)
- [Collezione](collezione-carte.md)
- [Indice FrontEnd](README.md)
