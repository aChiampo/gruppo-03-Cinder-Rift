# Verifica del cleanup account e degli scambi

Data: **2026-11-30**. Funzionalità: **F01/F06/F13**, con regressioni F03/F04/F05/F07/F10. Branch `feature/trades`, base `b5dc75e`; modifiche destinate al commit `feat(trades): integrate account deletion cleanup`, su richiesta dell’utente. Questo report descrive le prove dell’attività, separatamente dalle precedenti verifiche soltanto sintattiche delle mutazioni F06.

## Ambiente e comandi

Windows, JDK **21.0.11**, Maven Wrapper del repository, dipendenze in cache e PostgreSQL **18.6** (`postgres:18-alpine`) in container temporaneo `cinder-f06-account-verification`, senza volumi applicativi. Database di prova `f06_account_verification`, pubblicato soltanto su `127.0.0.1:55439`. Nessuna modifica al database applicativo, al POM o alle migrazioni versionate.

Prerequisiti delle prove: `JAVA_HOME` sul JDK 21; `SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:55439/f06_account_verification`, utente PostgreSQL di prova con permesso `CREATE`; `APP_SECURITY_JWT_SECRET` casuale di almeno 32 byte in Base64; `SPRING_DOCKER_COMPOSE_ENABLED=false`; entrambi i cron di cleanup token disabilitati con `-`. Il container di prova usa autenticazione locale `trust`; nessuna credenziale applicativa è stata letta o usata. Java e Docker sono stati eseguiti con accesso autorizzato ai socket locali.

Selezione iniziale, dalla cartella `springboot_app/app/`:

```powershell
.\mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" "-Dtest=TradeAccountDeletionDatabaseTests,AccountDeletionDatabaseTests,AccountDeletionTests" test
```

La prima esecuzione ha rilevato dieci richieste HTTP delle nuove fixture prive del CSRF richiesto da F01: risposta `403`, senza esercitare il cleanup. Corrette le fixture senza modificare il contratto CSRF. La selezione successiva dei nuovi test ha superato **21 casi**, zero fallimenti, errori o casi saltati:

```powershell
.\mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" "-Dtest=TradeAccountDeletionDatabaseTests" test
```

Verifica applicativa completa, includendo successivamente anche il caso amministratore e le asserzioni aggiornate F01:

```powershell
.\mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" clean verify
```

Esito finale: **608 test applicativi superati in 39 classi**, zero fallimenti, errori o casi saltati, con JAR prodotto. Inclusi **22 casi di cleanup F06**, anche amministratore con chiamante, destinatario e controparti distinti, e tutti i test preesistenti: cancellazione/autorizzazioni/sessioni/recupero F01, amicizie e concorrenza F13, catalogo/collezione F04 e scritture F10, mazzi F05, flusso PvE F07, pacchetti F03, lock e prenotazioni condivisi. Fra questi: 49 acquisti e 52 aperture pacchetti, 46 letture prenotazioni, 24 casi di lock, 72 query F06 e 28 casi SQL V18. Questi numeri sono sottoinsiemi dei 608, non esecuzioni da sommare.

Le dodici migrazioni nel JAR coincidono byte per byte con i sorgenti; nessuno script dei colleghi è stato importato nel JAR o nel branch. Verificati anche `git diff --check` e **516 collegamenti Markdown relativi e frammenti** nei documenti modificati, compresa la notazione dei titoli codificati usata per Obsidian.

Dopo la suite completa è stato rafforzato soltanto lo snapshot di verifica della trattativa non coinvolta: comprende anche negoziazione e hold monetari/carte. Rieseguiti i **sette casi interessati**, tutti superati senza fallimenti/errori/casi saltati, con `-Dtest=TradeAccountDeletionDatabaseTests#removesAllInvolvedOpenTradesAndBothHoldsButPreservesUnrelatedResources` e gli stessi parametri Maven. Nessun sorgente applicativo è cambiato dopo il `clean verify`; il controllo aggiuntivo è un sottoinsieme rieseguito, non aumenta i 608 casi distinti.

Dal modulo `springboot_app/game_engine/`, eseguito separatamente `clean test` con gli stessi parametri Maven offline: **51 test JUnit superati**, zero fallimenti, errori o casi saltati, su H2. Non è una prova HTTP fra i due JAR reali.

## Copertura del cleanup

I test [TradeAccountDeletionDatabaseTests](../../springboot_app/app/src/test/java/webapp/auth/TradeAccountDeletionDatabaseTests.java) usano transazioni realmente committate, JWT e connessioni concorrenti PostgreSQL. Le fixture sono rimosse per ID dei soli utenti creati dal test. I [test F01 preesistenti](../../springboot_app/app/src/test/java/webapp/auth/AccountDeletionDatabaseTests.java) installano ora tutte le dodici migrazioni in ciascuno schema isolato, anziché il solo sottoinsieme F01/F13.

- Pubblicatore pubblico/privato, destinatario privato e rispondente pubblico: eliminazione fisica degli aperti coinvolti, compresi annunci altrui e record scaduti ancora `PUBLISHED`/`PENDING`; nessuna ripubblicazione. Pubblici senza trattativa verificati sia vivi sia scaduti.
- Rilascio dei due tipi di hold per entrambi i lati; una fixture con doppio consenso persistito verifica anche residui che normalmente verrebbero consumati immediatamente dal regolamento. Trigger di sola prova impediscono di eliminare una trattativa prima degli hold o un annuncio prima della trattativa: non basta affidarsi alle cascate.
- Eliminazione di più operazioni coinvolte nello stesso commit, conservazione degli annunci non coinvolti e delle prenotazioni di un’altra trattativa; saldi, possesso e scambiabilità restano identici al precedente snapshot.
- Regolamento reale di carte e Scaglie prima della cancellazione: confronto integrale dello storico, dell’economia e degli annunci terminali dopo ripetute cancellazioni amministrative; lettura dello storico ancora disponibile alla controparte attiva. Non vengono invertiti trasferimenti o ripristinate copie scambiabili.
- Errori iniettati nelle eliminazioni di hold monetari, hold carte, trattativa, annuncio e nella fase finale di soft delete: snapshot identico di account, sessioni, recovery token, amicizie, offerte, hold, economia e storico dopo rollback.
- Partecipazione pubblica aggiunta fra scoperta e lock, e completamento committato nello stesso intervallo: `503 TEMPORARILY_UNAVAILABLE`, una sola chiamata di scoperta, nessun retry e rollback delle scritture di cancellazione. Il completamento concorrente già riuscito resta conservato.
- Regolamento concorrente con cancellazione, in entrambi gli ordini: il contendente fallisce senza attesa sul lock utente, nessun trasferimento/storico parziale; il vincitore completa il proprio commit. Se vince il regolamento, la successiva cancellazione conserva economia e storico conclusi.
- Controparte occupata: errore non attendente entro il limite di tre secondi usato dal test, con tutti gli snapshot preservati. Autorizzazioni e revoche F01 restano coperte dalle suite preesistenti.

Questa copertura riguarda F06-21 e F06-26–29, F06-37 e i conflitti pertinenti F06-47. Non dichiara eseguita l’intera matrice F06: avvio/cambio/rifiuto/annullamento e tutti i casi economici del regolamento richiedono una suite dedicata più estesa. Le chiamate di creazione e consenso qui usate verificano i percorsi necessari alle fixture e alla concorrenza del cleanup.

## Migrazioni combinate disponibili localmente

Enumerati i file SQL nei branch e nei riferimenti remoti già presenti localmente, senza fetch. V12 è assente dal checkout F06 ma disponibile nel riferimento locale `dev` (`a51a8c4`). V15 ricompense è disponibile in `origin/feature/battle-shard-rewards` (`aecd3ba`); V15 seed CR02 e V16 pacchetti in `origin/feature/seedCR02` (`019178e`). Non sono state importate o rinumerate nel branch F06.

Estratti gli script con `git show <riferimento>:springboot_app/app/src/main/resources/db/migration/<file>`, copiandoli insieme alle dodici migrazioni F06 correnti in directory di prova separate. Un probe Java usa il Flyway già incluso nel classpath Maven, `locations("filesystem:<directory>")`, schema casuale dedicato, `migrate()`, `validate()` e un secondo `migrate()`; ogni schema viene eliminato al termine. Nessuna baseline, `repair` o `outOfOrder`.

| Insieme verificato su schema vuoto | Esito |
| --- | --- |
| Catena corrente + V12 PvP/storico | **13 migrazioni applicate**, validate; riavvio con zero nuove migrazioni |
| Catena corrente + V12 + V15 ricompense | **14 migrazioni applicate**, validate; riavvio con zero nuove migrazioni |
| Catena corrente + V12 + V15 seed CR02 + V16 pacchetti | **15 migrazioni applicate**, validate; riavvio con zero nuove migrazioni e due pacchetti standard presenti |
| Tutti gli script sopra, incluse entrambe le V15 | **Rifiuto atteso di Flyway**: più di una migrazione con versione 15 |

Tutti gli insiemi compatibili terminano a V18. La suite SQL del repository verifica separatamente installazione della catena corrente, aggiornamento da V14 con conservazione di dati/checksum e riavvio. Le combinazioni dei colleghi sono verificate per installazione vuota e riavvio, non per conversione di database già migrati a V18.

**Limite di integrazione concreto:** `V15__create_battle_rewards.sql` e `V15__seed_second_card_series.sql` collidono. Non esiste ancora una singola catena integrata utilizzabile con tutti questi script: occorre coordinare le versioni fra colleghi prima del deploy, poi rieseguire le prove. **V17 non è disponibile in alcun riferimento locale esaminato**; contenuto e assegnazione non sono certificabili da questa copia. Non mancano localmente V12, V15 ricompense o V15/V16 seed. I vecchi V9/V10 appartengono alle cronologie precedenti alla riscrittura e non sono stati mescolati alla catena corrente. Le prove non attestano eventuali revisioni dei colleghi non ancora disponibili nei riferimenti locali.

## Limiti e perimetro

Nessuna nuova migrazione, schermata frontend, messaggistica, notifica, purge dello storico o pulizia periodica degli scaduti. Nessun retry, recovery o deduplicazione aggiunto. Frontend, browser e distribuzione Compose non verificati in questa attività. La funzione di modifica della scambiabilità resta una dipendenza della collezione; gli effetti di trasferimenti sui mazzi e il riutilizzo delle copie restano da concordare. Le regressioni backend non equivalgono a consegna integrata o copertura completa di F06.

Le modifiche preesistenti a `.gitignore` e `docs/BackEnd/Database/db_schema-v1.1.dbdiagram` sono escluse dal commit dell’attività. Nessun push.

[Contratto F06](../BackEnd/scambi-mercato.md#cleanup-account-del-2026-11-30) · [F01](../BackEnd/accesso-utenti.md#integrazione-prevista-con-f13-e-f06) · [F13](../BackEnd/amicizie.md#cancellazione-degli-account-e-notifiche) · [Stato delle funzionalità](../README.md#stato-delle-funzionalità)
