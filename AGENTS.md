# Istruzioni per lavorare sul progetto

## Contesto e fonti

- I backend F01 (autenticazione e profili), F04 (catalogo e collezione),
  F05 (mazzi), F07 (PvE/PvP e premi), F08 (storico), F13 (amicizie) e le scritture catalogo F10 sono implementati
  in `springboot_app/app/` con Java 21,
  Spring Boot 4.1.2, Spring Security e JWT locali; Compose prevede PostgreSQL 18.
  Il frontend React in `cinder-rift/` usa F01, F03, F04, F05, F06 pubblico,
  F07 PvE/PvP, F08, F10 e F13 reali, inclusa la cancellazione del proprio account.
  Il risultato è consultabile in memoria e il client legge lo storico persistito dal backend.
  I contratti correnti sono in `docs/BackEnd/accesso-utenti.md`,
  `docs/BackEnd/gestione-mazzi.md`, `docs/BackEnd/collezione-carte.md`
  e `docs/BackEnd/app-battaglie-api.md`; Flyway applica sedici script: V1–V8, V11–V16, V18 e V19.
  V3 contiene lo schema completo carte/arti e V5 il seed di 90 carte CR01/CR02/CR03 con artwork
  `STANDARD` e URL delle illustrazioni; gli ID carta sono generati dal database.
  V11 crea le amicizie; il cleanup F13 è nella transazione di cancellazione account.
  V12 PvP/storico e V15 premi sono integrate con V18 F06; verificare la compatibilità
  della cronologia esistente prima del deploy. Le vecchie V12/V13 F03 richiedono una conversione separata.
  V13 crea le strutture F03, inizializza `artwork_pull_rates` (81/10/7,5/1,5)
  con FK diretta da `packs` e vincola i quattro tipi di artwork.
  V14 normalizza gli slot in `pack_slots`, `slot_pull_type` e `type_pull_rate`,
  usa percentuali `decimal(7,4)` e aggiunge `packs.is_acquirable`.
  V13 definisce direttamente la FK nullable `packs.mercy_rarity`;
  `user_mercy` conserva soltanto utente, pacchetto e contatore.
  V16 aggiunge la FK nullable `packs.mercy_slot_pull_type`, protegge anche i profili
  usati solo da mercy e inizializza nove pacchetti acquistabili e quattro profili.
  Frattura Instabile usa soglia 10, minimo EPIC e profilo SLOT_PITY_EPICA 95/5;
  lo slot finale usa il profilo quando il contatore in ingresso è 0 o 1.
  Senza profilo resta il mercy a rarità esatta. Catalogo e CRUD sono implementati;
  distribuzioni referenziate immutabili e totali per rarità verificati al commit.
  F03 espone inventario e apertura atomica di 1–10 pacchetti: lock possesso NOWAIT,
  filtri cumulativi, artwork indipendente con fallback Standard e mercy sull’ultimo slot.
  La validazione delle pescate è condivisa fra POST/PUT e apertura; solo il possesso
  delle carte aumenta. Acquisto implementato con `DebitService` e `ReservationReader`
  condivisi in `webapp.economy`; nessuna nuova migrazione, deduplicazione o cronologia
  acquisti. Gli hold monetari F06 riservano Scaglie. Assenza completa delle quattro tabelle
  F06 di hold/negoziazione/annuncio significa zero hold; storage parziale o incoerente blocca la spesa. Ogni futuro
  scrittore di hold usa il medesimo lock esclusivo utente. Seed commerciale V16 disponibile.
  Showcase ed effetti speciali sono esclusi; contratto in `docs/BackEnd/acquisto-pacchetti.md`.
  V1–V8 e V11 di `dev` restano inalterate; la cronologia precedente al cleanup
  richiede una conversione separata. Frontend F13 disponibile; F06 integra il marketplace
  pubblico e le trattative attive, senza trattative private o storico completo.
  V18 crea le cinque tabelle F06. Guard catalogo `(1806, 0)`, lock comuni non attendenti
  e validazioni monetarie/carte sono implementati; coordinati F03/F04/F05/F07/F10,
  cancellazione F01 e scritture F13. Le nove GET F06 sono implementate con DTO canonici,
  visibilità, disponibilità validate e snapshot read-only REPEATABLE READ; nessun seed di scambi.
  Creazione pubblica/privata e annullamento del pubblicatore sono implementati,
  con hold atomici e protezione restrittiva del catalogo anche per carte solo richieste.
  Verifica di questa fase limitata al parsing sintattico Java; nessun test eseguito.
  Le quattro mutazioni di negoziazione e il regolamento dedicato sono implementati,
  con entrambe le uscite validate prima degli accrediti, hold altrui preservati e chiusura atomica.
  Verifica limitata al parsing sintattico dei otto file Java coinvolti, senza test o compilazione completa.
  Cleanup account F06 integrato nella transazione F01/F13, con scoperta delle controparti,
  lock ordinati, rollback senza retry su insieme cambiato e conservazione di storico/trasferimenti.
  Prove e limiti attuali in `docs/report/2026-11-30-cleanup-account-scambi.md`.
  Le precedenti note di sola verifica sintattica descrivono le rispettive fasi storiche.
  Migrazioni precedenti inalterate e
  versioni intermedie non occupate da F06; coordinare la catena dei colleghi prima
  del deploy, senza outOfOrder o repair per nascondere differenze di cronologia.
  La catena combinata comprende V12 PvP/storico, V15 rewards, V16 seed F03, V18 F06
  e V19 vincolo ranking non negativo e delta effettivi Ranked. V6 contiene due account
  dimostrativi distinti dalla registrazione, che assegna 500 Scaglie e un Starting Deck
  fisso giocabile di 30 copie e 45 punti. La campagna ha sei stage, da stage_01 a stage_06.
  Le collisioni V15 descritte nei report precedenti sono storiche; non è presente V17.
  Allineamento ai sorgenti del 2026-12-10; stato e limiti in `docs/README.md`.
- Leggi [README](README.md), [linee guida](Linee-Guida-e-Regole.md) e
  [indice della documentazione](docs/README.md) prima di intervenire.
- Per ogni attività consulta le pagine pertinenti di `docs/Digital/`,
  `docs/FrontEnd/` e `docs/BackEnd/`, seguendo i collegamenti tra aree.
- Conserva gli ID condivisi Fxx/Dxx, il perimetro confermato e le decisioni
  aperte. Non inventare responsabili, issue, contratti o risultati di verifica.

## Convenzioni e confini

- Prosa, titoli e nomi dei documenti sono in italiano; codice, commenti e
  risorse tecniche sono in inglese. Rispetta le eccezioni nelle linee guida.
- Rispettare stack e configurazioni esistenti; non introdurre nuove applicazioni,
  versioni, dipendenze o strumenti senza un incarico pertinente.
- Per autenticazione, permessi e proprietà delle risorse consulta le regole
  concordate. Non assumere gerarchie tra ADMIN e USER.
- Non inserire segreti, credenziali reali o dati personali nei sorgenti,
  nella documentazione, nei log o negli esempi.

## Documentazione e contratti

- Usa il [modello di funzionalità](docs/modello-funzionalita.md). Mantieni le
  pagine sintetiche finché mancano le decisioni; approfondisci le sezioni
  pertinenti quando diventano disponibili e marca gli altri punti DA DEFINIRE.
- Il contratto tecnico condiviso di una funzionalità è descritto nella pagina
  BackEnd pertinente. FrontEnd vi rimanda e descrive il proprio comportamento.
  Le regole editoriali, economiche e di gioco restano nelle pagine Digital.
- Coordina gli aggiornamenti del contratto tra le aree; non duplicare payload,
  permessi o regole server in specifiche concorrenti.
- Lo stato corrente è riepilogato in `docs/README.md`. Distingui sempre
  maturità della specifica, implementazione e verifica. Riporta date reali di
  aggiornamento e riferimenti verificabili, senza presentare report storici
  come nuove verifiche. Crea report datati separati solo quando servono evidenze.

## Collaborazione Git

- Segui il flusso e il naming delle linee guida: attività FrontEnd e BackEnd
  hanno branch distinti anche quando appartengono alla stessa funzionalità.
- Collega ciascun branch/PR all'ID condiviso, al contratto canonico e alle
  attività dipendenti. Gli ID di attività non sostituiscono gli ID Fxx/Dxx.
- Funzionalità e correzioni partono da `dev` e rientrano in `dev` tramite PR;
  la promozione da `dev` a `main` passa da PR. Non fare commit diretti su questi
  branch. I documenti non configurano le protezioni remote.
- Aggiorna nella PR il codice e la documentazione della porzione interessata;
  coordina le PR collegate quando cambia il contratto condiviso.

## Verifiche

- Il backend dispone di Maven Wrapper e test di autenticazione, autorizzazione,
  cancellazione account, profili, mazzi e pulizie dei token. Distinguere i report già presenti dalle verifiche eseguite
  nell'attività corrente; riportare esiti, prerequisiti e limiti reali.
- Per modifiche documentali controlla link relativi, indici, ID, coerenza tra
  aree e assenza di decisioni inventate; riporta controlli effettivi e limiti.
- Usa i comandi documentati per i componenti disponibili e verifiche
  proporzionate al rischio. Il motore Java richiede test JUnit.
- Consulta la [lista di consegna](docs/lista-verifica-consegna.md); segna un
  elemento come completato solo con evidenze pertinenti.
