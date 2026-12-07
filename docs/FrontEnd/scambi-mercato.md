# Scambi privati e marketplace

ID: F06 · Perimetro: confermato; specifica sintetica.
Implementazione: non iniziata; attività rinviata su richiesta dell’utente del **2026-11-30**. Responsabile: DA DEFINIRE (Web Developer).
Fonte: traccia, risposte e chiarimenti del gruppo; le decisioni note sono riportate sotto.
Ultimo aggiornamento significativo: **2026-11-30**, contratto HTTP e liste F06 definiti su delega; carte prenotate giocabili e retry/recovery esclusi, senza implementazione frontend. Tutte le quindici rotte e il regolamento F06 sono ora disponibili nel backend; cleanup account verificato con prove backend; copertura e limiti delle scritture nel [report](../report/2026-11-30-cleanup-account-scambi.md). Cleanup account aggiornato con eliminazione degli annunci aperti coinvolti senza ripubblicazione e conservazione dello storico completato; sostituisce la precedente ripubblicazione prevista il **2026-11-18**. La rimozione dell’amicizia conserva gli scambi esistenti. La durata di due giorni è confermata dal 2026-11-09. Verifiche applicative: non eseguite.

## Obiettivo e decisioni note

- Presentare proposte private oppure pubbliche nel marketplace.
- Mostrare carte e crediti offerti/richiesti, consenso delle parti e scadenza autorevole restituita dal server per proposte pubbliche e private, secondo il [contratto canonico F06](../BackEnd/scambi-mercato.md#flussi). La durata confermata è due giorni dalla creazione dell’annuncio; avvio, controproposte e ripubblicazione non rinnovano il termine.
- Lo scambio di carte e crediti è approvato dal committente.
- L'avvio di scambi privati e la prosecuzione di quelli esistenti dopo rimozione dell'amicizia seguono il [contratto F06](../BackEnd/scambi-mercato.md#amicizie-e-cancellazione-degli-account), collegato a [F13](amicizie.md). L'interfaccia deve distinguere l'impossibilità di avviare un nuovo privato dalla possibilità di proseguire una trattativa già esistente, senza rinnovarne la scadenza.
- Il futuro client seguirà il cleanup account aggiornato il **2026-11-30** nel [contratto F06](../BackEnd/scambi-mercato.md#amicizie-e-cancellazione-degli-account): annunci aperti coinvolti eliminati senza ripubblicazione, storico completato conservato. Messaggi, notifiche e FrontEnd sono rinviati; nessuna schermata viene realizzata da questa attività.

## Integrazione del contratto definito

Le rotte, i payload, i limiti e i filtri sono definiti nel [contratto canonico HTTP](../BackEnd/scambi-mercato.md#endpoint-necessari). Dal **2026-11-30** le nove GET sono disponibili nel backend; tutte le sei mutazioni sono disponibili, inclusi negoziazione e regolamento atomico; cleanup account F06 integrato nella transazione F01/F13. Prove di cleanup, regolamento coinvolto e regressioni nel [report backend](../report/2026-11-30-cleanup-account-scambi.md); nessuna verifica frontend eseguita. Il frontend resta rinviato e non viene introdotta una modalità simulata. Il futuro client conserva come stringhe le versioni e gli importi F06 e usa i codici Problem Details descritti dal contratto per gli errori.

Gli elenchi consumano la pagina server e i filtri ammessi; il client non scarica tutti i dati per ricostruire paginazione o disponibilità. Consenso e modifica usano la versione corrente ricevuta. Un hold F06 non disabilita l’uso della carta nei mazzi o nel gioco.

Su richiesta dell’utente, niente chiavi di idempotenza, deduplicazione, retry automatici o workflow di recovery; errori e normali aggiornamenti delle viste restano necessari. L’aggiornamento della scambiabilità compete alla collezione: dal **2026-12-07** è disponibile il [PATCH F04 della propria variante](../BackEnd/collezione-carte.md#aggiornamento-della-scambiabilita), ancora da integrare nell'interfaccia. La UI F06 resta da realizzare.

## Attività rinviate

- Schermate e presentazione del doppio consenso, degli stati e della scadenza secondo il contratto canonico F06.
- Modifica, annullamento, scadenza e gestione dei conflitti indicati dal server.
- Rappresentazione dello storico con un partecipante eliminato e aggiornamento delle viste dopo cleanup account o rimozione amicizia, senza duplicare il contratto server.

## Collegamenti

- [Servizio scambi](../BackEnd/scambi-mercato.md)
- [Amicizie F13](amicizie.md)
- [Accesso e cancellazione account F01](accesso-utenti.md)
- [Collezione](collezione-carte.md)
- [Indice FrontEnd](README.md)
