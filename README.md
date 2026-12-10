# Gioco di carte collezionabili digitale

Allineamento documentale del **2026-12-10** ai sorgenti locali: React integra accesso e profilo, cancellazione del proprio account, negozio e apertura pacchetti, collezione, mazzi, marketplace pubblico, PvE/PvP, storico, amicizie e backoffice. La campagna comprende sei stage; la catena Flyway comprende 16 migrazioni fino a V19. Stato, verifiche e limiti nell'[indice corrente](docs/README.md#stato-delle-funzionalità).

Gli aggiornamenti datati seguenti conservano lo stato e le verifiche delle rispettive attività; non sostituiscono il riepilogo corrente.

Aggiornamento F10/F04 del **2026-12-09**: importazione atomica di nuove carte da
CSV disponibile nel backoffice, con effetti esistenti nella colonna finale
facoltativa `effects`, modello scaricabile e diagnostica per record e parametro.
[Formato, endpoint e verifiche](docs/BackEnd/importazione-carte-csv.md):
136 test backend mirati, 7 test client e build Vite superati; browser non verificato.

Aggiornamento F07/D03 del **2026-12-06**: completati gli effetti di Induction Sight, Containment Shell, Arc Knuckles, Parity Coupler e Lastlight Bracers. V8 aggiornata direttamente su richiesta dell'utente, senza nuove migrazioni: sette codici e venti associazioni coprono tutti i quindici equipaggiamenti CR01–CR03. Verificati 75 test del motore, 63 test backend mirati, 8 test del replay, 9 test del benchmark e i cinque snapshot sul vero mapper/motore. Il benchmark ripetuto conta 5.000 partite. Una V8 precedente già applicata richiede gestione separata. [Contratto](docs/BackEnd/app-battaglie.md#attivazione-e-responsabilità-degli-effetti) · [Verifiche e limiti](docs/report/2026-12-06-effetti-equipaggiamenti.md).

Aggiornamento F03/D03 del **2026-12-02**: V16 riscritta con nove prodotti, tutti acquistabili sul catalogo corrente, Archivio Stagionale CR03 e quattro profili di probabilità. Pool di fazione completi e Frattura Instabile con mercy pesato 95% EPIC / 5% LEGENDARY, soglia 10. Le composizioni precedenti sono sostituite. [Fattibilità, proposta di estensione e compatibilità Flyway](docs/BackEnd/acquisto-pacchetti.md#seed-del-negozio-e-mercy-pesato--2026-12-02).

Aggiornamento F03/F04/D03 del **2026-11-30**, su richiesta dell’utente: V5 consolida 90 carte, 30 per ciascuna espansione CR01/CR02/CR03, con ID generati e illustrazioni WebP individuali. I dati CR02/CR03 provengono dalle nuove cartelle sorgente; il precedente seed separato è rimosso. V6 include tutte le espansioni nella collezione dimostrativa; V8 associa gli effetti già supportati dal motore. Il precedente seed V16 dei due standard CR01/CR02 è sostituito dall’aggiornamento del 2026-12-01.


Aggiornamento F07/F08/D03 del **2026-11-30**: Ranked PvP e PvE registrano le partite completate in `battle_history` e attribuiscono Scaglie tramite `battle_rewards` V15: 35 al vincitore e 10 allo sconfitto, oppure 10 a ciascun partecipante in pareggio; PvE assegna 35/10 al solo utente. Friendly non assegna premi e `ADMIN` è incluso. Il vincolo univoco impedisce doppio accredito della stessa risorsa sullo stesso match. La catena Flyway comprende **15 migrazioni**, V1–V8, V11–V16 e V18. V18 crea le cinque tabelle F06. V12 aggiunge matchmaking PvP, sfide e storico; V13/V14 aggiungono pacchetti e slot F03. Le API PvP e lo storico sono disponibili nel backend, ma non nel client React; resta assente anche il token interno app→motore. [Contratti F03](docs/BackEnd/acquisto-pacchetti.md) · [F07](docs/BackEnd/sfide-simulazione.md) · [F08](docs/BackEnd/storico-partite.md).

Cleanup account F01/F13/F06 integrato il **2026-11-30** su `feature/trades`: eliminati gli annunci aperti coinvolti, anche pubblici altrui con il destinatario come rispondente e record a TTL esaurito; rilasciati gli hold di entrambi prima di trattative e annunci. Guard catalogo, scoperta delle controparti, lock utenti ordinati e rilettura dell’insieme coordinano il cleanup con il regolamento; un insieme cambiato produce rollback e `503`, senza retry. Amicizie, token e soft delete condividono il commit; storico e trasferimenti conclusi restano invariati. [Verifiche effettive, catene locali e collisione V15](docs/report/2026-11-30-cleanup-account-scambi.md).

Negoziazioni e regolamento F06 implementati il **2026-11-30** su `feature/trades`: START, ACCEPT e COUNTEROFFER pubblici, sostituzione integrale, accettazione e rifiuto con versione, consensi, hold e TTL originali. Regolamento dedicato nella transazione del secondo consenso: entrambe le uscite validate prima degli accrediti, hold altrui preservati, entrate al solo possesso e uscite da possesso/scambiabilità, storico univoco e chiusura atomica. Verifica limitata al parsing sintattico dei otto file Java creati o modificati; nessun test o compilazione completa eseguito, su richiesta. In questa fase precedente cleanup account F06 e frontend restavano da completare. [Dettagli e limiti](docs/BackEnd/scambi-mercato.md#negoziazioni-e-regolamento-del-2026-11-30).

Annunci F06 implementati il **2026-11-30** su `feature/trades`: creazione pubblica senza trattativa o hold, creazione privata atomica verso amici accettati con prenotazioni del pubblicatore e annullamento con rilascio di entrambi i lati. Protezione catalogo estesa alle offerte originali/correnti aperte non scadute, incluse le carte soltanto richieste. Verifica limitata al parsing sintattico degli otto file Java modificati o creati; nessun test o compilazione completa eseguito, su richiesta. In questa fase precedente quattro mutazioni, regolamento, cleanup account F06 e frontend restavano da implementare. [Dettagli e limiti](docs/BackEnd/scambi-mercato.md#creazione-e-annullamento-annunci-del-2026-11-30).

Query F06 implementate il **2026-11-30** su `feature/trades`: nove GET per annunci, trattative, storico, carte scambiabili e disponibilità del principal; DTO canonici, Bearer USER/ADMIN, visibilità, filtri e paginazione. Scadenze e hold verificati senza worker; nessun dato privato altrui esposto. In questa fase precedente le sei mutazioni, il lifecycle, il regolamento, il cleanup F06 e il frontend restavano da implementare; nessun seed di scambi. [Implementazione e verifica mirata](docs/BackEnd/scambi-mercato.md#query-f06-del-2026-11-30).

Infrastruttura F06 implementata il **2026-11-30** su `feature/trades`: guard catalogo di transazione `(1806, 0)` non attendente, lock ordinati e validazione riutilizzabile degli hold monetari e delle carte. Coordinati i servizi esistenti; conservati il conflitto possesso `NOWAIT` F03 e snapshot `REPEATABLE READ`/guard battaglia F07. Nessuna nuova migrazione. In questa fase precedente lifecycle, endpoint, regolamento, cleanup F06 e controllo restrittivo dei riferimenti catalogo restavano da implementare; la scrittura della scambiabilità resta una dipendenza assunta. [Implementazione e verifiche](docs/BackEnd/scambi-mercato.md#infrastruttura-lock-e-validazioni-del-2026-11-30).

Fase schema F06 del **2026-11-30** su `feature/trades`: V18 crea le cinque tabelle canoniche, con migrazioni precedenti preservate e versioni intermedie non occupate da F06. In questa fase precedente il lifecycle e le quindici rotte F06 restavano `Planned`; infrastruttura e validazioni sono descritte nell’aggiornamento sopra. Database applicativo non modificato. [Migrazione, coordinamento e limiti](docs/BackEnd/scambi-mercato.md#migrazione-f06-v18).

Rinumerazione F03 del **2026-11-27**: pacchetti e slot diventano V13/V14; V12 è riservata all’altra PR e non è inclusa in questo branch. Gli undici script allora presenti erano V1–V8, V11 e V13–V14. [Compatibilità, ordine di integrazione e limiti](docs/BackEnd/acquisto-pacchetti.md). Le verifiche precedenti descrivono la numerazione precedente.

Verifica dell’integrazione premi del **2026-11-30**: `./mvnw test-compile` superato; `./mvnw -Dtest=PvpQueueDatabaseTests,BattleFlowDatabaseTests,PvpChallengeDatabaseTests,CreditServiceDatabaseTests,BattleRewardsMigrationDatabaseTests,AccountDeletionDatabaseTests,BattleRewardPolicyTests test` ha superato **60 test**, senza fallimenti, errori o casi saltati, su PostgreSQL 18 temporaneo isolato. Coperti accrediti Ranked/PvE, esiti, `ADMIN`, polling dello storico, ripetizioni PvE senza idempotenza, errori/timeout senza premi, Friendly senza accredito, overflow/lock del credito, migrazione e cleanup account. Frontend e motore separato non rieseguiti. La precedente verifica integrata pre-V15 resta storica: 421 test su PostgreSQL 18.7 e 12 migrazioni; il primo tentativo dei test V15 senza JDBC non partì.

Verifica completa del **2026-11-30**: `./mvnw test` in `springboot_app/app/` ha terminato con `BUILD SUCCESS`: **434 test**, zero fallimenti, errori o casi saltati. Eseguita su PostgreSQL 18.7 nel database temporaneo isolato `cinder_reward_suite_20261130` sul container `cinder-pg`; database e ruolo temporanei rimossi al termine. La suite ha applicato e verificato le 13 migrazioni correnti. Nessuna modifica al database applicativo `cinder_rift`; nessun commit o push.

Verifica Step 4 F07/F08 del **2026-11-27**, prima dell’integrazione F03: **272 test backend** superati senza fallimenti, errori o casi saltati. Verifica Step 5: `./mvnw test` in `springboot_app/game_engine/` ha superato **59 test JUnit** (`BUILD SUCCESS`). Frontend, browser e distribuzione Compose non verificati in quell’attività.

Verifica finale F03 del **2026-11-27**, prima dell’integrazione PvP: **412 test backend superati**, zero fallimenti/errori/casi saltati, e JAR prodotto con JDK 21.0.11 e PostgreSQL 18.6 isolato. Includeva 49 prove di acquisto e 5 del lettore prenotazioni condiviso; non includeva V12.

Verifica pre-V12 del **2026-11-27**: **263 test backend** e **51 del motore** superati; JAR backend prodotto e catena V1–V8 e V11 verificata su PostgreSQL 18.6 isolato. [Comandi, copertura e limiti](springboot_app/app/README.md#verifica-storica-pre-v12-della-riscrittura-del-2026-11-27). Tale verifica non include V12 né F03.

Verifica storica del **2026-11-24**: **262 test backend**, **51 del motore** e **54 frontend** superati; build e stack Compose verificati con artwork `STANDARD` e amicizie V11. [Ambiente, controlli HTTP e limiti](docs/README.md).

Aggiornamento F13 del **2026-11-24**: backend richieste e amicizie, migrazione V11 e cleanup amicizie nella transazione F01 disponibili. Frontend F13 e scambi F06 restano da completare. [Verifiche storiche F13](docs/report/2026-11-22-implementazione-amicizie.md).

Evidenza storica dell'importazione parziale del **2026-11-22** in `dev`: **220 test applicativi** e **51 test JUnit del motore** superati; a quella data frontend e V10 immagini erano esclusi. [Ambito e limiti](docs/BackEnd/collezione-carte.md#verifica-dellimportazione-parziale-del-2026-11-22).

> Nome progetto e numero gruppo: **DA DEFINIRE**. Configurazione Docker aggiornata il **2026-11-16**, su richiesta dell’utente: backend F01/F05, prototipo React e motore dimostrativo dispongono di build Compose. Nota storica: a quella data invio email e integrazione React erano da completare; vedere l'aggiornamento corrente sotto.

Aggiornamento del **2026-11-21**: importate le API F04 di [catalogo e collezione](docs/BackEnd/collezione-carte.md) e le scritture amministrative F10 da `feature/api-collezione-catalogo`. Verificati 212 test esistenti e 8 test API importati in esecuzioni distinte; JAR prodotto su PostgreSQL 18.6 isolato.

Aggiornamento del **2026-11-22**, su richiesta dell'utente: catalogo e collezione React collegati alle API F04 esistenti, con filtri, ordinamenti, paginazione e varianti; 33 test frontend superati, build riuscita e client sorgente verificato contro Spring locale. [Comportamento e limiti della verifica F04](docs/FrontEnd/collezione-carte.md). Le note precedenti descrivono lo stato alle rispettive date; il frontend corrente usa autenticazione F01 reale, senza modalità mock.

Verifica documentale del **2026-11-23** sulla copia locale `test-connessione`, base `936708e`: allineati indici, guide e schede al codice corrente. React integra F01/F04/F05/F07 e include il risultato PvE con round, scambi e replay locale; il report resta in memoria, senza storico F08. **54 test frontend e build superati**; backend, database e browser non rieseguiti. [Discrepanze corrette, controlli e limiti](docs/report/2026-11-23-allineamento-documentazione.md).

## Indice generale

- [Gioco di carte collezionabili digitale](#gioco-di-carte-collezionabili-digitale)
  - [Indice generale](#indice-generale)
  - [Funzionamento previsto](#funzionamento-previsto)
  - [Terminologia commerciale](#terminologia-commerciale)
  - [Tecnologie](#tecnologie)
  - [Componenti del gruppo](#componenti-del-gruppo)
  - [Lore](#lore)
  - [Regole del gioco](#regole-del-gioco)
  - [Struttura del repository](#struttura-del-repository)
  - [Collaborazione Git](#collaborazione-git)
  - [Avvio e verifica](#avvio-e-verifica)



## Funzionamento previsto

1. Registrazione e accesso con email e password. Il backend Spring Boot implementa JWT locali, rinnovo tramite cookie, ruoli `ADMIN` e `USER` e cancellazione logica degli account con revoca dei token. Gli endpoint usano `/api/auth`. È disponibile anche la base del recupero password, con consegna email e interfaccia rinviate. [Contratto F01](docs/BackEnd/accesso-utenti.md) · [Invio mail futuro con Thymeleaf](docs/BackEnd/invio-mail.md).
2. Acquisto con crediti di offerte contenenti ciascuna esattamente un pacchetto; prezzo e configurazione del singolo pacchetto sono gestibili dal backoffice.
3. Apertura dei pacchetti e consultazione della collezione; composizione e validazione dei mazzi.
4. Scambi privati o pubblici nel marketplace, con carte e crediti, consenso di entrambe le parti e durata di due giorni dalla creazione dell’annuncio, secondo il [contratto F06](docs/BackEnd/scambi-mercato.md).
5. Sfide con scelta dei mazzi, simulazione sul server e storico con risultati turno per turno.
6. Richieste e amicizie reciproche F13: `USER` e `ADMIN` gestiscono soltanto le proprie relazioni tramite Bearer JWT; elenchi completi senza paginazione. Il pannello React integra elenchi, invio per nickname, accettazione, rifiuto, annullamento e rimozione; ricerca assistita e notifiche dedicate restano escluse. [Contratto API F13](docs/BackEnd/amicizie.md) · [Client e verifiche](docs/FrontEnd/amicizie.md).

Aggiornamento F13/F01 del **2026-11-22**: il soft delete elimina richieste e amicizie nella stessa transazione. Dal 2026-11-30 il [cleanup F06](docs/BackEnd/accesso-utenti.md#integrazione-prevista-con-f13-e-f06) condivide questa transazione. Rimuovere una sola amicizia non introduce operazioni sugli scambi.

La registrazione assegna la [dotazione iniziale F01/F04/F05/D03](docs/BackEnd/accesso-utenti.md#dotazione-iniziale-f01f04f05d03--2026-12-09): 500 Scaglie e un `Starting Deck` fisso già giocabile di 30 carte e 45 punti potenza, con tutte le copie in collezione: 20 creature energia 1, 5 energia 2 e i cinque equipaggiamenti CR01. La lista iniziale forma gruppi di cinque creature, poi i gruppi 3 e 5 vengono scambiati per anticipare le creature più potenti al terzo round; gli equipaggiamenti restano in EQUIPMENT. I premi battaglia sono descritti sopra; ulteriori modalità di assegnazione restano **DA DEFINIRE**. I pagamenti reali sono esclusi dallo sviluppo previsto dalla traccia.

### Terminologia commerciale

| Termine | Significato | Esempio illustrativo, non configurazione approvata |
| --- | --- | --- |
| Offerta di un pacchetto | Crediti in cambio di una sola unità di un pacchetto | 1.000 crediti → 1 pacchetto «Rare» |
| Pacchetto | Contenitore di carte con slot configurabili e apertura implementata; nove prodotti iniziali definiti nel seed V16 | Un pacchetto del tipo «Rare» |
| Carta | Elemento della collezione utilizzabile nei mazzi | Creatura con attacco, difesa e fazione |

Ogni offerta contiene esattamente un pacchetto; gli insiemi di più pacchetti non rientrano nel perimetro. Gli esempi non stabiliscono prezzi, nomi commerciali, rarità o quantità definitive. Catalogo, CRUD, inventario, acquisto e apertura F03 disponibili con il seed V16 e i limiti indicati nell’aggiornamento del 2026-12-02. [Contratto canonico](docs/BackEnd/acquisto-pacchetti.md).

## Tecnologie

Il backend usa Java 21, Spring Boot 4.1.2, Spring MVC, Spring Security e PostgreSQL tramite JDBC. Implementa F01, F03, F04, F05, F06, F07, F08, F10 e F13 secondo i [contratti canonici](docs/BackEnd/README.md). Le **16 migrazioni V1–V8, V11–V16, V18 e V19** includono 90 carte CR01/CR02/CR03, due account dimostrativi, effetti, amicizie, pacchetti, PvP/storico, premi e scambi. V19 conserva i delta ranking effettivi Ranked e impone punti non negativi; V9, V10 e V17 non sono presenti. Il client React integra questi flussi, con marketplace pubblico ma senza trattative private o storico completo F06. I report di battaglia archiviati sono consultati dal client; l'ultimo risultato resta anche in memoria. Il modello v1.1 completo resta parzialmente implementato e il token interno app→motore è assente. [Asset F04](docs/BackEnd/collezione-carte.md#immagini-del-set-cr01) · [Seed e compatibilità](springboot_app/app/README.md#set-iniziale-e-utente-dimostrativo-f01f05) · [Stato client](docs/FrontEnd/README.md).

La traccia prevede GitHub, GitHub Projects, Swagger, JSDoc per JS/TS e motore Java isolato con test JUnit.

## Componenti del gruppo

| Nome e cognome           | GitHub                | Ruolo              |
| ------------------------ | --------------------- | ------------------ |
| Gennaro Raffaele         | @Raffo-DSG1           | Digital Strategist |
| Belvedere Paolo          | @DA_DEFINIRE_2        | Digital Strategist |
| Cortese Giovanni         | @giovannicortese-dot  | Digital Strategist |
| Brancato Benedetto       | @benedettobrancato    | Software Developer |
| Chiampo Andrea           | @aChiampo             | Software Developer |
| Serrain Gabriele         | @bibriserra           | Software Developer |
| Panigari Federico        | @Federico-Panigari    | Web Developer      |
| Nigra-Gattinotta Daniele | @danielenigra-creator | Web Developer      |
| Borra Mirko              | @mirkoborra-pixel     | Web Developer      |

**Team Leader:** @Raffo-DSG1
## Lore

**DA DEFINIRE:** nome, ambientazione, personaggi e asset definitivi. Le fazioni e le caratteristiche delle carte sono descritte nella proposta di regolamento Versione 2.1, ancora da confermare. Le carte non saranno interamente generate con intelligenza artificiale.

Riferimento: [Lore, identità e carte](docs/Digital/lore-identita-carte.md).

## Regole del gioco

È disponibile la **Versione 2.1 — Proposta per il prototipo e le prove di bilanciamento**. L’integrazione documentale iniziale risale al **2026-10-27**; i riferimenti correnti sono allineati alla Versione 2.1 su richiesta dell’utente del **2026-11-09**. Il regolamento descrive composizione dei mazzi, energia e punti potenza, fazioni, equipaggiamenti, combattimento automatico, round e conclusione della partita.

L'integrazione documentale è approvata; l'approvazione definitiva delle regole, il bilanciamento e la conferma della formula del danno restano aperti. Il prototipo descritto nel [README del motore e della campagna](springboot_app/game_engine/README.md) non equivale all'implementazione completa delle funzionalità; consultare quel documento per i comandi e le verifiche del modulo. Le verifiche del backend F01 non verificano il regolamento o il motore di gioco.

Riferimento: [Regolamento e svolgimento del gioco — Versione 2.1](docs/Digital/regolamento-base.md), con [elementi da completare e testare](docs/Digital/regolamento-base.md#15-elementi-da-completare-e-testare). Le modalità aggiuntive non sono confermate.

## Struttura del repository

```text
/
├── README.md
├── Linee-Guida-e-Regole.md
├── AGENTS.md
├── CLAUDE.md
├── .gitignore
├── .github/
│   ├── ISSUE_TEMPLATE/
│   │   ├── funzionalita.md
│   │   ├── problema.md
│   │   └── documentazione.md
│   └── pull_request_template.md
├── docs/
│   ├── README.md
│   ├── modello-funzionalita.md
│   ├── lista-verifica-consegna.md
│   ├── Digital/
│   ├── FrontEnd/
│   └── BackEnd/
├── compose.yaml
├── cinder-rift/
│   ├── Dockerfile
│   ├── nginx.conf
│   └── src/
└── springboot_app/
    ├── app/
    └── game_engine/
```

`react_app/` resta un segnaposto e non è usata da Compose. I documenti di funzionalità usano nomi italiani e si collegano tra aree; codice, commenti nel codice e risorse tecniche usano l'inglese.

Il modulo `springboot_app/game_engine/` contiene il motore e il package dimostrativo della campagna nella stessa applicazione Spring Boot; non esiste più un modulo `game_campaign` separato. Per dettagli e comandi consultare il [README del motore e della campagna](springboot_app/game_engine/README.md).

Le istruzioni condivise per gli assistenti sono in [AGENTS.md](AGENTS.md);
[CLAUDE.md](CLAUDE.md) importa lo stesso file. Le regole complete restano nelle
[linee guida](Linee-Guida-e-Regole.md). Le specifiche si approfondiscono
progressivamente: il [modello](docs/modello-funzionalita.md) distingue le proposte
dalle decisioni confermate e definisce il dettaglio tecnico atteso. L'[indice documentale](docs/README.md#stato-delle-funzionalità)
riepiloga lo stato corrente, distinguendolo dalle evidenze storiche di verifica.

## Collaborazione Git

- `main`: versione approvata per la produzione.
- `dev`: versione integrata più completa, ancora da approvare come finale.
- Branch distinti per attività di area: `feature/<id-attivita>-<descrizione-inglese>`.
- FrontEnd e BackEnd della stessa funzionalità condividono il contratto nella pagina BackEnd, mantenendo branch separati e collegati all'ID Fxx/Dxx.
- Funzionalità verso `dev` tramite pull request; promozione da `dev` a `main` tramite pull request.
- Nessun commit diretto su `main` o `dev`.

Le [regole Git](Linee-Guida-e-Regole.md#collaborazione-git) includono esempi. Le protezioni remote sono ancora da configurare; numero di approvazioni e strategia di merge restano da decidere. `main` non implica un deploy automatico.

Esempio illustrativo: `feature/fa06-marketplace` e
`feature/ba07-trade-logic-implementation` sono attività distinte collegate a F06
e al medesimo contratto. Gli ID attività non sostituiscono l'ID della funzionalità.

## Avvio e verifica

La [strategia di recupero PostgreSQL](docs/BackEnd/Database/recovery-strategy.md)
si attiva con il normale `docker compose up --build --wait`: Spring avvia i backup
locali alle 01:00 UTC, con sette giorni di giornalieri e otto settimane di settimanali.
Destinazione predefinita `../cinder-rift-backups`, esterna al repository e al volume
dati. Commit ricavato automaticamente durante la build; nessun cron host da installare.
Backup non cifrati su richiesta di Chiampo del 2026-12-09. Con il backend fermo anche
i backup si fermano, come accettato dall'utente. Ripristino e verifiche nella guida.

Per il primo utilizzo esegui [set-up-windows.bat](set-up-windows.bat) o [set-up-macos.command](set-up-macos.command): preparano Git e Docker Desktop e clonano `dev` sul Desktop. Dopo aver completato le eventuali installazioni e rilanciato il set-up, usa [start-up-windows.bat](start-up-windows.bat) o [start-up-macos.command](start-up-macos.command) dalla cartella clonata: aggiornano il progetto, preparano `.env` e la chiave JWT e ricostruiscono i container. [Procedura completa e destinazioni](guida-avvio.md#preparare-il-computer-e-scaricare-il-progetto). Modifica documentale del **2026-11-17**, su richiesta dell’utente di separare preparazione e avvio.

Per l’avvio manuale, configura la chiave JWT e segui la procedura Flyway per un database nuovo o esistente, poi esegui dalla radice:

```text
docker compose --file compose.yaml up --build --wait
```

Il frontend è disponibile su `http://localhost:8082`; `/api/` viene inoltrato al backend. Login e registrazione usano F01 reale; catalogo e collezione usano F04 con Bearer, filtri e paginazione server. Non è disponibile una modalità mock. Mazzi F05 e simulazione PvE F07 dispongono di chiamate React; il builder mostra la collezione privata con inserimento tramite clic o trascinamento negli slot. [Comportamento e limiti F05](docs/FrontEnd/gestione-mazzi.md). Il motore usa H2 per la campagna e non salva i risultati. [Verifiche F04 e limiti](docs/FrontEnd/collezione-carte.md#verifiche-e-limiti) · [Evidenze backend F05/F07 del 2026-11-20](https://github.com/aChiampo/gruppo-03-Cinder-Rift/blob/73ad701a20b4fbd3e540689e92b5569a4c1e4da0/docs/report/2026-11-20-orchestrazione-pve.md) · [Guida di avvio locale](guida-avvio.md).

Build e comandi specifici: [backend](springboot_app/app/README.md#build-dellimmagine-docker), [frontend](cinder-rift/README.md#avvio-con-docker-compose), [motore](springboot_app/game_engine/README.md#avvio-con-docker-compose). [Migrazioni Flyway F01](springboot_app/app/README.md#migrazioni-flyway-f01).

Con il backend avviato sulla porta locale predefinita `8081`, puoi consultare e provare le API in [Swagger UI](http://localhost:8081/swagger-ui/index.html). Se hai impostato `APPLICATION_PORT` in Compose, usa quella porta. [Configurazione del backend](springboot_app/app/README.md#configurazione-f01).

Non inserire credenziali reali. Gli esempi di ambiente, i lockfile e i wrapper di build restano versionabili secondo la `.gitignore`.
