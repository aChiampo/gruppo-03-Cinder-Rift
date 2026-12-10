# Area FrontEnd

Aggiornamento F10 del **2026-12-09**: il backoffice carte include
[upload CSV e modello scaricabile](gestione-amministrativa.md#importazione-carte-da-csv-f10),
con feedback, aggiornamento catalogo e client multipart autenticato.
Superati 7 test client e build Vite; browser integrato non verificato.

Documentazione dei Web Developer: interfacce e flussi del portale. Il frontend React 18/Vite 5 è in `cinder-rift/` e dispone di [build Docker e istruzioni](../../cinder-rift/README.md#avvio-con-docker-compose). Aggiornamento documentale sui sorgenti locali: **2026-12-10**. Accesso, registrazione, sessione e profilo usano [F01 reale](accesso-utenti.md); catalogo/collezione, editor mazzi e campagna PvE usano rispettivamente F04, F05 e F07. F03 integra negozio, acquisto, pacchetti posseduti e apertura con rivelazione delle carte, oltre alla gestione backoffice dei profili slot. F10 integra nel backoffice catalogo carte, lookup completi, creazione di espansioni e rarità, assegnazione effetti e gestione utenti. F06 integra marketplace pubblico, pubblicazione, avvio e dettaglio delle trattative attive, con azioni di consenso, rifiuto e controproposta basate sulle API esistenti. Trattative private e storico completo F06 restano da integrare. F13 integra le azioni personali per nickname; F07 integra anche Ranked e Amichevoli, e F08 alimenta Home, PVP e profilo. F01 include la cancellazione del proprio account. Il visualizzatore conserva l’ultimo risultato in memoria e può aprire i record F08. La landing include le sezioni informative F09 e gli asset SEO F12. Non esiste una modalità mock nell’app autenticata.

Nell’app autenticata, le schermate aggiornano il frammento URL (per esempio `#gioca` o `#collezione`) e supportano la navigazione indietro/avanti del browser. Gli anchor informativi della landing restano invariati finché l’utente non accede.

Quando saranno disponibili le decisioni, approfondire flussi e stati UI, errori,
accessibilità e verifiche secondo il [modello](../modello-funzionalita.md).
Per API e dati collegare il contratto canonico nella pagina BackEnd pertinente.
Le attività FrontEnd hanno branch distinti da quelle BackEnd, collegati allo stesso
ID funzionalità e contratto. Stato corrente nell'[indice generale](../README.md#stato-delle-funzionalità).

## Funzionalità

- [F01 — Registrazione, accesso e recupero password](accesso-utenti.md) — accesso, registrazione, sessione, profilo e cancellazione del proprio account integrati; recupero password UI e invio email rinviati.
- [F03 — Negozio delle offerte di pacchetti](acquisto-pacchetti.md) — negozio, acquisto, inventario, apertura e rivelazione delle carte collegati alle API F03.
- [F04 — Consultazione della collezione](collezione-carte.md)
- [F05 — Composizione dei mazzi](gestione-mazzi.md)
- [F06 — Scambi privati e marketplace](scambi-mercato.md)
- [F07 — Sfide tra utenti](sfide-simulazione.md) — PvE integrato; PVP con matchmaking, amici reali, inviti amichevoli e storico reale integrati nel frontend. Stato online e dettaglio round non sono esposti dalle API disponibili.
- [F07 — Endpoint e payload PvE](../BackEnd/app-battaglie-api.md) — endpoint applicativo e chiamata React implementati; risultato con round, scambi e replay locale. Comportamento server descritto esclusivamente nell'area BackEnd.
- [F08 — Consultazione dello storico](storico-partite.md) — Home e profilo consultano lo storico reale; un account nuovo mostra uno stato vuoto.
- [F09 — Pagine informative](pagine-informative.md) — sezioni della landing presenti; contatto simulato e contenuti da finalizzare prima della pubblicazione.
- [F10 — Interfaccia di backoffice](gestione-amministrativa.md) — lookup catalogo, creazione espansioni/rarità, effetti carta e gestione utenti integrati; la gestione pacchetti F03 include la creazione dei profili slot.
- [F11 — Accessibilità e interfacce responsive](accessibilita-responsive.md)
- [F12 — SEO e prestazioni](seo-prestazioni.md)
- [F13 — Richieste e amicizie reciproche](amicizie.md) — pannello React con elenchi, invio per nickname, accettazione, rifiuto, annullamento e rimozione; ricerca assistita non integrata. Verifiche e limiti nella pagina di funzionalità.

## Collegamenti

- [Indice generale e stato delle funzionalità](../README.md)
- [Area Digital](../Digital/README.md)
- [Area BackEnd](../BackEnd/README.md)
- [Modello di documentazione](../modello-funzionalita.md)
- [Linee guida](../../Linee-Guida-e-Regole.md)
- [README del progetto](../../README.md)
