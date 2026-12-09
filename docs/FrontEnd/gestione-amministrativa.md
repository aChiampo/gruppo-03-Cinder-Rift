# Interfaccia di backoffice

ID: F10 · Perimetro: confermato; specifica in approfondimento.
Implementazione: interfaccia non iniziata. Le API amministrative utenti sono disponibili nel backend dal **2026-12-09**; integrazione client e UI restano da realizzare. Responsabile: DA DEFINIRE (Web Developer).
Fonte: traccia, risposte e chiarimenti del gruppo; le decisioni note sono riportate sotto.
Fonte dell'approfondimento: regolamento Versione 2.1, proposta per il prototipo e le prove di bilanciamento; integrazione documentale approvata, regole definitive da confermare.
Ultimo aggiornamento significativo: **2026-12-09**, aggiornato lo stato delle API amministrative utenti disponibili nel backend; UI e verifiche FrontEnd non eseguite. La propagazione dei confini F13 e dei requisiti di cleanup account risale al 2026-11-18; l'allineamento al regolamento Versione 2.1 al 2026-11-09; la decisione F03 del 2026-11-04 conferma un solo pacchetto per offerta.

Aggiornamento del **2026-11-24**: il backend dispone del [CRUD pacchetti F03](../BackEnd/acquisto-pacchetti.md#catalogo-implementato-migrazione-e-api), riservato ad `ADMIN`; l’interfaccia resta da implementare. Formato della descrizione, anteprime complete F04, validazioni e rifiuto di modifiche ai pacchetti utilizzati seguono quel contratto. Acquisto, apertura e seed restano esclusi.

## Obiettivo e decisioni note

- Interfacce di gestione delle carte e dei pacchetti.
- Consentire agli utenti autorizzati di gestire prezzo e configurazione del singolo pacchetto, secondo i contratti canonici BackEnd di F03/F10; ogni offerta contiene un solo pacchetto.
- Il backend riserva il namespace amministrativo ad `ADMIN`, come indicato nel [contratto F10](../BackEnd/gestione-amministrativa.md#obiettivo-e-decisioni-note). Il client deve gestire `401` e `403`; nascondere le funzioni nell’interfaccia non sostituisce il controllo server. Allineamento documentale: **2026-11-12**, su richiesta dell’utente.
- Le API F01 per elenco, filtro, cambio ruolo e cancellazione amministrativa sono descritte nel [contratto backend](../BackEnd/gestione-amministrativa.md#gestione-amministrativa-utenti-f01). Per la cancellazione amministrativa il client invia Bearer JWT senza CSRF; l'ultimo amministratore attivo non può essere retrocesso o cancellato.
- Le [amicizie F13](amicizie.md) restano funzioni personali anche per `ADMIN`: non è prevista un'interfaccia per eliminare richieste o amicizie tra altri utenti. La cancellazione account F01 mantiene i propri permessi distinti; il cleanup F13/F06 è integrato nella stessa transazione server-side.

## Implicazioni della proposta di regolamento

- Le [caratteristiche delle creature](../Digital/regolamento-base.md#5-caratteristiche-delle-creature) e gli [equipaggiamenti](../Digital/regolamento-base.md#7-equipaggiamenti) sono riferimenti di dominio proposti per la futura gestione delle carte.
- Campi modificabili, validazioni ed esiti delle API carte e pacchetti sono definiti nei contratti canonici [F10](../BackEnd/gestione-amministrativa.md) e [F03](../BackEnd/acquisto-pacchetti.md#catalogo-implementato-migrazione-e-api); altre operazioni restano da definire. La proposta non assegna privilegi ai ruoli e non approva un modulo amministrativo.

## Configurazione artwork

Per i pacchetti selezionare una configurazione esistente tramite la FK diretta definita in [F03](../BackEnd/acquisto-pacchetti.md#tipi-e-probabilità-degli-artwork); non inviare percentuali come proprietà scrivibili del pacchetto. Per le carte, usare soltanto i quattro `artCode` ammessi dal [contratto F10](../BackEnd/gestione-amministrativa.md). Non sono previsti Showcase o livelli di effetti speciali. La UI amministrativa resta da implementare.

## Da definire

- Permessi di dettaglio per le operazioni amministrative, schermate e validazioni; accesso di `USER` al namespace amministrativo escluso.

## Collegamenti

- [Servizio backoffice](../BackEnd/gestione-amministrativa.md)
- [Accesso](accesso-utenti.md)
- [Offerte di pacchetti](acquisto-pacchetti.md)
- [Regolamento Versione 2.1](../Digital/regolamento-base.md)
- [Indice FrontEnd](README.md)
