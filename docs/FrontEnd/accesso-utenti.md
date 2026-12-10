# Registrazione e accesso

Aggiornamento del **2026-12-09**, su richiesta dell'utente: `ADMIN` può accedere a tutte le pagine applicative, compresi Negozio e Scambi, secondo il [contratto F01](../BackEnd/accesso-utenti.md#attori-autorizzazioni-e-precondizioni). Il saldo viene caricato anche per gli amministratori; l'accesso al backoffice resta riservato ad `ADMIN`.

ID: F01 · Perimetro: confermato; specifica in approfondimento.
Implementazione: accesso, registrazione, rinnovo, uscita e aggiornamento profilo integrati con Spring; cancellazione del proprio account integrata; recupero password UI da realizzare. Responsabile: DA DEFINIRE (Web Developer).
Fonte: traccia, risposte e chiarimenti del gruppo; le decisioni note sono riportate sotto.
Ultimo aggiornamento significativo: **2026-12-10**, allineamento documentale a cancellazione account e Starting Deck presenti nei sorgenti. Il benvenuto è del 2026-12-09; le verifiche storiche restano datate e non attestano una nuova prova browser.

## Obiettivo e decisioni note

- Interfacce di registrazione e accesso con email e password.
- Integrazione con il servizio JWT nell'app Spring Boot e con i ruoli `ADMIN` e `USER`.
- Profilo e impostazioni offrono la cancellazione del proprio account con conferma e stato di attesa/errore, secondo il [contratto F01](../BackEnd/accesso-utenti.md#cancellazione-account). Dopo il successo `AuthContext` chiude la sessione locale; `App` rimuove il risultato in memoria e torna alla landing, da cui si accede o ci si registra. La gestione degli altri account è nel [backoffice F01](gestione-amministrativa.md#scheda-gestione-utenti-f01).
- La pulizia di richieste, amicizie e scambi aperti, con conservazione degli scambi completati, è integrata nel backend dal **2026-11-30** secondo il [contratto F01/F13/F06](../BackEnd/accesso-utenti.md#integrazione-prevista-con-f13-e-f06). Il client mostra gli errori della cancellazione, incluso `503 TEMPORARILY_UNAVAILABLE`, senza retry automatici; [copertura backend e limiti](../report/2026-11-30-cleanup-account-scambi.md). La conferma della cancellazione è presente; la rappresentazione dello storico F06 completo resta da integrare.
- L’interfaccia integra CSRF, rinnovo e uscita secondo il [contratto F01](../BackEnd/accesso-utenti.md#contratto-tecnico-condiviso) e il [comportamento del client](../BackEnd/accesso-utenti.md#comportamento-del-client). Le chiamate usano i percorsi correnti `/api/auth`; il profilo è aggiornato tramite F01.
- Il client conserva il JWT di accesso in memoria e include i cookie nelle richieste di autenticazione; il segreto di rinnovo e il cookie CSRF sono HttpOnly. Il token CSRF leggibile si ottiene dal bootstrap previsto nel contratto. Dopo un rinnovo riuscito sostituisce il JWT in memoria; serializza rinnovo e uscita e scarta il JWT all’uscita o dopo un rinnovo rifiutato con `401`.
- Usare l’origine frontend configurata nel backend, lo stesso nome host in sviluppo e HTTPS nello stesso sito in distribuzione, secondo i requisiti CORS e cookie del contratto. Non è previsto un accesso tramite provider OAuth2 esterno.
- Il backend dispone della [base del recupero password](../BackEnd/accesso-utenti.md#recupero-password-base-backend). L’interfaccia di recupero è esclusa dall’attività backend corrente; l’[invio email con Thymeleaf](../BackEnd/invio-mail.md) è rinviato, quindi il flusso utente completo non è disponibile. I client futuri dovranno seguire il contratto canonico anche per CSRF e fine della sessione, senza dedurre la consegna email dal solo esito della richiesta.

## Comportamento implementato e verifiche

`LoginScreen` presenta accesso e registrazione con conferma password; dopo una registrazione riuscita mostra il benvenuto e apre la Home solo quando l'utente seleziona «Inizia la tua avventura !». Il benvenuto non viene mostrato per gli accessi o il ripristino di sessione. `ProfileScreen` mostra i dati dell'utente e salva nickname, email e icona, con stati di attesa, errore e conferma. La gestione della sessione in `AuthContext` ripristina tramite cookie dopo il ricaricamento e rinnova prima della scadenza; un Bearer rifiutato viene ritentato una volta dopo il rinnovo. Un errore di trasporto sulle scritture non provoca retry automatico. Il fallimento dell'uscita server viene segnalato dopo la chiusura locale della sessione.

Il benvenuto richiama lo Starter Deck: la registrazione backend assegna realmente 500 Scaglie e un `Starting Deck` fisso già giocabile di 30 copie e 45 punti, salvato atomicamente con account e sessione. Lista, distribuzione nei round e limiti sono nella [dotazione iniziale canonica](../BackEnd/accesso-utenti.md#dotazione-iniziale-f01f04f05d03--2026-12-09).

Verifica del **2026-11-23**: 54 test frontend e build superati, inclusi servizi F01 e rendering statico. Gestione interattiva della sessione in browser e integrazione runtime Spring/PostgreSQL non verificate in questa revisione. [Ambiente e limiti](../report/2026-11-23-allineamento-documentazione.md).

## Da definire

- Verifica browser della cancellazione del proprio account e delle azioni amministrative utenti.
- Verifica browser della gestione della sessione, di CSRF e dei cookie.
- Schermate e integrazione del recupero password in un’attività frontend separata.

## Collegamenti

- [Servizio di accesso](../BackEnd/accesso-utenti.md)
- [Amicizie F13](amicizie.md)
- [Scambi F06](scambi-mercato.md)
- [Accessibilità](accessibilita-responsive.md)
- [Indice FrontEnd](README.md)
