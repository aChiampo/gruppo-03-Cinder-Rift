# Implementazione e verifica dell’invio mail F01

Data: **2026-12-06**. Branch: `feature/mail-service`; base locale `6cf9805`, modifiche non committate. Fonte: richiesta esplicita dell’utente di implementare il [contratto email](../BackEnd/invio-mail.md), successiva all’approvazione della specifica. Questo report registra le verifiche di questa attività, non quelle storiche della pianificazione.

## Ambito e ambiente

Implementati `webapp.mail`, i sei template approvati HTML/TEXT, le quattordici mappature `MAIL_*`, l’esempio `.env.mail.example`, l’executor limitato in memoria e i tre punti di integrazione in `AuthenticationService`. Nessuna dipendenza, migrazione, rotta HTTP o modifica frontend aggiunta. `.env` locale non modificato.

Verifiche su Windows, Java **21.0.11**, Maven Wrapper **3.10.0**, Spring Boot **4.1.2** e PostgreSQL **18.6** in un container temporaneo `postgres:18-alpine`, con storage tmpfs e database dedicato `cinder_mail_tests`. La suite usa esclusivamente dati e credenziali di prova. Il database applicativo non viene utilizzato. Il container temporaneo e il suo storage sono stati rimossi al termine delle verifiche.

## Verifiche automatiche

Prima selezione mirata: **117 test superati**, zero fallimenti, errori o casi saltati. Comprende 45 casi mail (configurazione, rendering, MIME, dispatcher e integrazione HTTP) e 72 regressioni F01: cancellazione account senza database, recupero PostgreSQL, richieste di registrazione, sicurezza e dotazione iniziale. I tentativi intermedi hanno individuato e permesso di correggere l’uso del motore Thymeleaf senza integrazione Spring e la composizione MIME; non costituiscono l’esito finale.

Comando della selezione iniziale, dalla directory `springboot_app/app/`, con le variabili del database di prova, la chiave JWT Base64 di prova e l’integrazione Docker Compose disabilitata:

```powershell
.\mvnw.cmd -o '-Daether.syncContext.named.factory=rwlock-local' '-Dtest=MailConfigurationTests,EmailSenderServiceTests,MailDispatcherTests,MailAuthenticationDatabaseTests,PasswordResetDatabaseTests,AccountDeletionTests,SecurityConfigurationTests,RegistrationRequestTests,StartingResourcesDatabaseTests' test
```

La suite completa `mvnw.cmd -o '-Daether.syncContext.named.factory=rwlock-local' verify` ha eseguito **713 test: 640 superati, un fallimento e 72 errori**, senza casi saltati. Il fallimento è `BattleSeedMigrationDatabaseTests.laterMigrationsPreserveCustomizationsGeneratedIdsAndOwnership`: attese 90 righe, trovate 30. È il problema di seed già documentato nell’indice del 2026-12-02; test e migrazioni coinvolti sono inalterati da questa attività. I sette casi `CardEffectsMigrationDatabaseTests`, anch’essi menzionati nelle verifiche storiche, sono invece superati in questa esecuzione.

I 72 errori riguardano il bootstrap di `TradeReadDatabaseTests`: PostgreSQL ha raggiunto il limite predefinito delle connessioni (`FATAL: sorry, too many clients already`) dopo l’accumulo dei pool dei contesti di test. Non sono fallimenti delle relative asserzioni. La selezione finale include l’intera classe trade e usa soltanto nell’ambiente di prova `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=5`; nessuna impostazione del pool applicativo viene modificata nei sorgenti.

Dopo la suite completa sono stati aggiunti controlli mirati per label host invalide, parametro `token` percent-encoded e indirizzi di gruppo; questi ultimi non sono destinatari singoli. La selezione finale verifica il codice e i template definitivi, inclusi questi casi. La verifica finale ha terminato con **BUILD SUCCESS: 194 test superati**, zero fallimenti, errori o casi saltati: **50 casi mail**, **72 regressioni F01** e tutti i **72 casi trade** prima bloccati dalle connessioni. Il JAR eseguibile `springboot_app/app/target/app-0.0.1-SNAPSHOT.jar` è stato prodotto; contiene tutti i sei template, confrontati byte per byte con le risorse definitive, e le classi del dispatcher. La suite completa non è stata rieseguita dopo il rafforzamento del validatore: la selezione finale copre queste modifiche e tutti i casi precedentemente bloccati.

Comando finale, con il pool di prova impostato a cinque connessioni:

```powershell
$env:SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE='5'
.\mvnw.cmd -o '-Daether.syncContext.named.factory=rwlock-local' '-Dtest=MailConfigurationTests,EmailSenderServiceTests,MailDispatcherTests,MailAuthenticationDatabaseTests,MailUnavailableDatabaseTests,PasswordResetDatabaseTests,AccountDeletionTests,SecurityConfigurationTests,RegistrationRequestTests,StartingResourcesDatabaseTests,TradeReadDatabaseTests' verify
```

## Criteri e limiti delle prove

| Criterio | Evidenza automatica |
| --- | --- |
| F01-MAIL-01 | Tre operazioni HTTP F01 reali, tre oggetti approvati e un messaggio per evento; nessun ulteriore benvenuto al conflitto di registrazione. |
| F01-MAIL-02 | Registrazione in transazione PostgreSQL con rollback: nessuna submission all’executor; rollback del dispatcher verificato anche senza database. |
| F01-MAIL-03 | Rendering dei sei template; italiano UTF-8, MIME `multipart/alternative`, nickname con caratteri speciali, scadenza UTC assoluta e link completo. Nessuna password applicativa inclusa. |
| F01-MAIL-04 | Destinatari, nickname e dati di recupero invalidi saltati; renderer che solleva eccezione senza chiamare SMTP; lista chiusa di template e oggetti applicativi fissi. |
| F01-MAIL-05 | Un solo tentativo con trasporto che solleva eccezione; errori del worker, saturazione, rifiuto e shutdown senza esecuzione sul chiamante. Perdita al riavvio determinata dall’assenza di persistenza, senza prova di arresto forzato del processo. |
| F01-MAIL-06 | Quattordici mappature controllate in properties, Compose ed esempio; validazione Compose. Nessuna distribuzione o autenticazione Gmail provata. |
| F01-MAIL-07 | Account sconosciuto, cancellato e con ruolo non ammesso: risposta HTTP generica identica, nessuna chiamata al dispatcher. |
| F01-MAIL-08 | Doppio SMTP bloccato mediante latch: la registrazione risponde `201` e il nuovo account è già visibile nel database prima dello sblocco del trasporto. |
| F01-MAIL-09 | Link `base#token=...`, token di 43 caratteri, solo hash SHA-256 nel database; scadenza verificata contro quella persistita. |
| F01-MAIL-10 | Contesti con impostazioni mancanti o malformate, disabilitazione separata dell’URL, bootstrap completo con proprietà numeriche/booleane malformate e salute HTTP positiva; controllo di connessione differito con server SMTP locale che risponde `421`, senza retry. |

I timeout SMTP sono verificati come proprietà positive e configurate sul sender; non è misurata la durata dei timeout reali Gmail. La prova del trasporto usa un doppio controllato e, per il controllo di connessione opzionale, soltanto loopback. Non sono usati indirizzi o account reali.

## Rendering e controlli locali

I tre HTML renderizzati da Thymeleaf sono stati ispezionati con Chrome headless a **360 × 900** e **1000 × 900**. Corretta la disposizione delle tabelle con `table-layout:fixed`; tutti e sei i layout hanno `scrollWidth` uguale alla larghezza della finestra, senza overflow orizzontale. Verificati intestazione, saluto con caratteri speciali, accenti, firma, pulsante e link copiabile. Le anteprime sintetiche sono in `springboot_app/app/target/mail-preview/`, ignorate da Git. Questa prova non certifica la resa in Gmail, Outlook o altri client email.

`docker compose config --quiet` superato. Controllate tutte le quattordici mappature di configurazione; nessun segreto reale negli esempi. Controllati 378 collegamenti relativi a file negli otto documenti modificati, incluso questo report, senza destinazioni mancanti; `git diff --check` superato.

## Limiti operativi

La prova reale Gmail richiede indirizzo mittente, App password, URL base dell’ambiente e destinatario di prova esterni. Non è stata eseguita. Il recupero completo dell’utente finale richiede ancora la pagina frontend, esclusa da questa attività. Non sono verificati deploy Compose, client email reali, frontend o motore separato. Nessun commit, push o PR creato.

[Contratto email](../BackEnd/invio-mail.md) · [F01](../BackEnd/accesso-utenti.md) · [Guida backend](../../springboot_app/app/README.md) · [Stato corrente](../README.md)
