# Invio mail

ID funzionalità: F01, registrazione e recupero password; eventuali altri utilizzatori DA DEFINIRE.
Perimetro: approvato per i tre messaggi sotto; implementazione backend autorizzata dalla successiva richiesta esplicita dell’utente del 2026-12-06.
Specifica: concordata, inclusi contenuti, presentazione e template approvati dall’utente il 2026-12-06.
Implementazione: servizio `webapp.mail`, sei template, configurazione e integrazione F01 presenti su `feature/mail-service`; verifica automatica locale completata, invio reale Gmail da eseguire.
Responsabile: DA DEFINIRE.
Fonte delle decisioni: richiesta dell’utente del 2026-11-12 di usare template Thymeleaf; richiesta, annotazioni e materiale di riferimento del 2026-12-06 su perimetro, Gmail personale con App password, ambienti, assenza di retry e log persistenti, contenuti e configurazione.
Ultimo aggiornamento significativo: 2026-12-06.
Ultima verifica funzionale: 2026-12-06, 194 test mirati superati e JAR prodotto; dettagli, esito della suite completa e limiti nella verifica corrente sotto. Nessun invio reale Gmail.

## Obiettivo, perimetro e dipendenze

Il servizio renderizza template **Thymeleaf** per creare il contenuto delle email e ne gestisce la consegna. Il frontend resta React: Thymeleaf è destinato ai messaggi e non introduce pagine di autenticazione lato server. `spring-boot-starter-mail` e `spring-boot-starter-thymeleaf` sono già dichiarati nel [POM](../../springboot_app/app/pom.xml); la presenza delle dipendenze non equivale a un servizio configurato.

Il perimetro concordato il **2026-12-06** comprende esattamente questi tre tipi di email:

| Messaggio | Evento applicativo | Contenuto e decisioni confermate |
| --- | --- | --- |
| Conferma registrazione e benvenuto | Registrazione riuscita | Un solo messaggio di benvenuto; nessun link di verifica o attivazione. |
| Recupero password | Creazione di un token di recupero per un account idoneo | Link per il recupero secondo il contratto F01. |
| Notifica cambio password | Completamento del recupero con cambio password | Conferma del cambio avvenuto; nessuna password nel messaggio. |

La registrazione non richiede verifica dell’indirizzo email: il benvenuto non introduce un passaggio di attivazione. Il [contratto canonico F01](accesso-utenti.md) resta la fonte delle regole di accesso; la [sezione recupero](accesso-utenti.md#recupero-password-base-backend) definisce token, durata, API, transazione e sessioni, senza copia concorrente in questa pagina.

I tre punti di integrazione F01 attivano un solo tentativo di consegna asincrono in memoria dopo il commit dell’operazione corrispondente. La risposta HTTP segue il commit senza attendere rendering o SMTP e conserva il normale esito positivo anche se l’invio fallisce. Non sono previsti retry, log persistenti del servizio email, storico degli invii, coda persistente o outbox. Altri eventi o notifiche non sono specificati in questa fase. Nessuna implementazione frontend è inclusa, nemmeno le schermate di recupero password.

Il mittente usa un account **Gmail personale dedicato**, con autenticazione SMTP tramite **App password**, fornita in seguito dall’utente. L’invio reale è previsto sia nello sviluppo locale sia nell’applicazione distribuita. Nessuna API Gmail, service account o integrazione Google Workspace è prevista. Indirizzo effettivo e segreto restano esterni ai documenti e ai sorgenti.

## Struttura del servizio e materiale di riferimento

L’utente ha fornito `EmailSenderService.java` dal progetto esterno `LBP-App-Vet`, insieme a un blocco di configurazione mail e alle variabili d’ambiente. È un riferimento per la struttura desiderata, non codice da importare integralmente. L’autorizzazione all’implementazione deriva dalla successiva richiesta esplicita dell’utente del 2026-12-06. Le istruzioni e i commenti del file descrivono quel progetto e non aggiungono requisiti a F01.

La struttura implementata comprende un servizio di invio con metodi dedicati ai tre eventi F01, un’operazione comune di rendering/invio, un servizio di template basato su Thymeleaf, `JavaMailSender` e composizione MIME con `MimeMessageHelper`. Il mittente è letto da `app.mail.from`. Come nel riferimento, si validano destinatario, oggetto e identificativo del template prima del rendering; il contenuto viene renderizzato prima di costruire il messaggio. Codice, commenti e variabili restano in inglese secondo le convenzioni del repository. I nomi italiani dei template seguono invece l’esplicita richiesta dell’utente riportata sotto.

Il riferimento invia soltanto HTML e rilancia gli errori come eccezioni: per F01 deve essere adattato al requisito di testo alternativo e all’esecuzione asincrona dopo commit. Gli errori del lavoro email non si propagano alla risposta HTTP dell’operazione applicativa, secondo l’ulteriore chiarimento dell’utente del 2026-12-06. Template, DTO e notifiche per appuntamenti, fatture e vaccinazioni, compresa `MAIL_FIRST_APPOINTMENT_RECIPIENTS`, appartengono all’altro progetto e sono esclusi.

## Contenuti dei messaggi

Tutti e tre i messaggi sono in **italiano**, codificati **UTF-8**, con corpo HTML e alternativa di testo semplice nello stesso messaggio MIME (`multipart/alternative`). La versione testuale deve contenere le stesse informazioni essenziali, compreso il link completo quando presente. La password non compare mai nei messaggi.

Il requisito HTML con testo alternativo è confermato. Il percorso del template di registrazione è stato indicato dall’utente; nomi degli altri file, variabili, oggetti, testi, tono e presentazione sotto sono **APPROVATI** dall’utente il 2026-12-06. La successiva richiesta esplicita dell’utente ha autorizzato l’implementazione: i sei template sotto sono ora presenti nei percorsi approvati.

### Percorsi dei template

Percorso richiesto dall’utente per il messaggio di registrazione:

```text
\gruppo-03-Cinder-Rift\springboot_app\app\src\main\resources\templates\mail\conferma-registrazione.html
```

È un percorso relativo alla cartella di lavoro che contiene il repository. All’interno del repository, la directory è `springboot_app/app/src/main/resources/templates/mail/`. La richiesta prevale sulla convenzione generale dei nomi tecnici in inglese per questi template.

| Messaggio | File HTML nella directory `templates/mail/` | File testuale nella stessa directory | Identificativo logico HTML |
| --- | --- | --- | --- |
| Registrazione e benvenuto | `conferma-registrazione.html` — richiesto dall’utente | `conferma-registrazione.txt` | `mail/conferma-registrazione` |
| Recupero password | `recupero-password.html` — approvato | `recupero-password.txt` | `mail/recupero-password` |
| Conferma cambio password | `conferma-cambio-password.html` — approvato | `conferma-cambio-password.txt` | `mail/conferma-cambio-password` |

La specifica approvata prevede rendering Thymeleaf in modalità HTML per i file `.html` e TEXT per i `.txt`, con lo stesso insieme di variabili per le due versioni di ciascun messaggio. Il servizio usa due resolver separati, HTML e TEXT, configurati in `MailTemplateService`; il resolver MVC predefinito non viene usato per la mail.

### Identità e presentazione approvate

- Nome visualizzato del mittente: **Cinder Rift**; indirizzo effettivo da `MAIL_FROM`, da fornire esternamente. La specifica non introduce un ulteriore destinatario o indirizzo di assistenza.
- Tono: italiano diretto e cordiale, dando del «tu», con frasi brevi e senza elementi promozionali.
- HTML: sfondo grigio chiaro, riquadro bianco con larghezza massima di 600 px adattabile alla finestra, intestazione testuale «Cinder Rift», testo scuro e accento color rame. Nessun logo o font remoto richiesto.
- Un solo pulsante d’azione nel messaggio di recupero, etichettato **«Reimposta la password»**, seguito dal link completo copiabile. Benvenuto e conferma cambio password non richiedono pulsanti o nuove destinazioni web.
- Corpo HTML e testo semplice conservano la stessa sequenza e le stesse informazioni. La versione testuale sostituisce il pulsante con il link completo. La firma è «Il team di Cinder Rift».
- Le variabili sono inserite come testo con escaping nell’HTML; `passwordResetUrl` è il link composto dal servizio secondo il formato concordato, non un URL fornito dal client della richiesta di recupero.

### Variabili approvate

| Variabile | Tipo e fonte | Messaggi |
| --- | --- | --- |
| `nickname` | Stringa obbligatoria dal profilo F01; acquisita insieme ai dati dell’evento applicativo. | Tutti. |
| `passwordResetUrl` | Stringa obbligatoria, costruita da `MAIL_PASSWORD_RESET_URL` e `#token=...`. Il token in chiaro non è esposto come variabile separata del template. | Solo recupero. |
| `expiresAtText` | Stringa obbligatoria con data/ora assoluta di scadenza del token F01, formato approvato `dd/MM/yyyy HH:mm:ss 'UTC'`. La scadenza non viene ricalcolata dal momento dell’invio. | Solo recupero. |

La specifica usa la scadenza assoluta perché il lavoro asincrono può iniziare dopo la creazione del token. Il contratto F01 resta la fonte della sua durata; la mail non promette dieci minuti aggiuntivi dalla ricezione. Non sono necessarie password, indirizzi di assistenza, dati di sessione o il saldo dell’inventario nei template.

### Testi approvati

**Registrazione e benvenuto** — oggetto: **«Benvenuto in Cinder Rift!»**

```text
Ciao {{nickname}},

la tua registrazione a Cinder Rift è completata.
Il tuo account è pronto: puoi iniziare a giocare.

Ti aspettiamo nel Rift!

Il team di Cinder Rift
```

**Recupero password** — oggetto: **«Reimposta la password di Cinder Rift»**

```text
Ciao {{nickname}},

abbiamo ricevuto una richiesta per reimpostare la password del tuo account.
Per scegliere una nuova password, apri questo link:

{{passwordResetUrl}}

Il link è utilizzabile una sola volta e scade il {{expiresAtText}}.

Se non hai richiesto il recupero, ignora questa email:
la tua password non verrà modificata.

Il team di Cinder Rift
```

**Conferma cambio password** — oggetto: **«La tua password di Cinder Rift è stata modificata»**

```text
Ciao {{nickname}},

la password del tuo account Cinder Rift è stata modificata.
Le sessioni precedenti sono state revocate: per continuare,
accedi di nuovo con la nuova password.

Il team di Cinder Rift
```

Le parentesi `{{...}}` indicano segnaposto documentali, non sintassi Thymeleaf già implementata. I testi non attribuiscono al servizio funzionalità frontend, verifica email o canali di assistenza non concordati.

## Stato corrente e confine transazionale

`AuthenticationService` integra ora i tre messaggi tramite `MailDispatcher`. Il token in chiaro viene acquisito soltanto nella closure transitoria del recupero, non è restituito dall’API e non è recuperabile dal suo hash. La coda è limitata e soltanto in memoria: non esistono outbox, registri di invio o retry.

L’implementazione acquisisce in memoria il materiale necessario durante la richiesta e attiva l’invio **dopo il commit**, senza inviare in caso di rollback. Il token in chiaro necessario al link resta transitorio: non viene aggiunto al database o ai log per consentire l’invio. Le regole di persistenza dell’hash del token restano quelle di F01.

### Flusso previsto e fallimenti

1. F01 esegue la registrazione, crea il token di recupero oppure completa il cambio password nella propria transazione.
2. Solo dopo un commit riuscito, il punto di integrazione programma il lavoro email asincrono usando destinatario e variabili disponibili in memoria. L’API restituisce il normale esito di successo senza attendere rendering o consegna SMTP.
3. Nel lavoro asincrono il servizio valida l’input, renderizza HTML e testo, compone il messaggio UTF-8 e invoca una sola volta il trasporto SMTP. Un errore di validazione o rendering impedisce il tentativo SMTP. Errori di schedulazione, rendering o invio restano isolati dal normale esito HTTP dopo commit; non si aggiunge una gestione dei fallimenti rivolta all’utente.
4. Non vengono creati registri persistenti di invio o errore, payload salvati, code persistenti, outbox o job di retry. Non sono previsti reinvio automatico o recupero dopo riavvio. La diagnostica del servizio non deve produrre log persistenti; nessuna diagnostica aggiuntiva solo in console è concordata.
5. Un errore SMTP, un timeout o un arresto possono lasciare il messaggio non consegnato, senza ripresa automatica. Se l’esito SMTP è incerto non si ritenta e non si assume che il destinatario abbia ricevuto il messaggio. Il commit applicativo già eseguito non può essere annullato dall’errore di invio.

Decisione dell’utente del **2026-12-06**: risposta immediata dopo il commit, invio asincrono in memoria e nessun effetto dei fallimenti email sulla risposta applicativa. Non dichiarare la consegna sulla sola base del `202`; restano gli esiti F01 già definiti (`201` alla registrazione, `202` alla richiesta valida di recupero, `204` al reset riuscito). Gli errori propri di validazione, autenticazione e transazione F01 conservano il trattamento corrente. Ogni nuova richiesta di recupero resta una nuova operazione secondo F01, non un retry automatico del servizio email. Non è introdotta una garanzia di consegna esattamente una volta.

## Configurazione prevista

Decisione dell’utente del **2026-12-06**: configurazione mail mancante o non valida significa **saltare la consegna**, senza impedire l’avvio dell’applicazione o il normale esito delle operazioni F01. L’obbligatorietà nella tabella vale per abilitare l’invio interessato, non per avviare l’intera applicazione. Mancanze o errori comuni di trasporto/mittente impediscono i tre tipi di invio; un URL di recupero mancante o non valido impedisce soltanto l’invio del link di recupero. Non si aggiungono retry, log persistenti o risposte d’errore all’utente per questo caso.

La validazione isola anche gli errori di binding o inizializzazione delle proprietà mail dal resto dell’applicazione. Un eventuale controllo di connessione abilitato non deve trasformare un guasto email in un blocco all’avvio. Le configurazioni indipendenti da questo servizio, come database o autenticazione, mantengono le proprie regole.

Le variabili e i default sotto riprendono il materiale fornito dall’utente. Il blocco `mail:` dell’esempio appartiene al namespace **`spring.mail`**, quindi in YAML va sotto `spring:`; il progetto corrente usa `application.properties`, dove si manterranno le proprietà equivalenti senza richiedere una conversione a YAML. Le quattordici mappature sono presenti in `application.properties`, Compose e nell’esempio versionabile [.env.mail.example](../../.env.mail.example); il `.env` locale non viene modificato.

| Variabile d’ambiente | Proprietà applicativa | Valore/default concordato o significato |
| --- | --- | --- |
| `MAIL_HOST` | `spring.mail.host` | Obbligatoria, senza default; per il provider scelto `smtp.gmail.com`. |
| `MAIL_PORT` | `spring.mail.port` | Obbligatoria, senza default; profilo Gmail STARTTLS: `587`. |
| `MAIL_USERNAME` | `spring.mail.username` | Obbligatoria; indirizzo completo dell’account Gmail dedicato, da fornire esternamente. |
| `MAIL_PASSWORD` | `spring.mail.password` | Obbligatoria; App password fornita esternamente, nessun valore reale negli esempi. |
| `MAIL_PROTOCOL` | `spring.mail.protocol` | Default `smtp`. |
| `MAIL_FROM` | `app.mail.from` | Obbligatoria; mittente configurato, indirizzo effettivo da fornire. Alias o mittenti diversi dall’account autenticato non sono specificati. |
| `MAIL_TEST_CONNECTION` | `spring.mail.test-connection` | Default `false`, come nel riferimento: controllo della connessione all’avvio disabilitato. Non configura un’email di prova. |
| `MAIL_SMTP_AUTH` | `spring.mail.properties.mail.smtp.auth` | Default `true`. |
| `MAIL_SMTP_CONNECTION_TIMEOUT` | `spring.mail.properties.mail.smtp.connectiontimeout` | Default `5000` millisecondi, connessione. |
| `MAIL_SMTP_TIMEOUT` | `spring.mail.properties.mail.smtp.timeout` | Default `5000` millisecondi, lettura. |
| `MAIL_SMTP_WRITE_TIMEOUT` | `spring.mail.properties.mail.smtp.writetimeout` | Default `5000` millisecondi, scrittura. |
| `MAIL_SMTP_STARTTLS_ENABLE` | `spring.mail.properties.mail.smtp.starttls.enable` | Default `true`. |
| `MAIL_SMTP_STARTTLS_REQUIRED` | `spring.mail.properties.mail.smtp.starttls.required` | Default `true`. |
| `MAIL_PASSWORD_RESET_URL` | `app.mail.password-reset-url` | URL completo della pagina di recupero, obbligatorio per il flusso di invio del link, senza dominio o percorso predefinito. Il valore configurato non contiene il token o un frammento: il servizio aggiunge `#token=...`. |

I tre timeout sono distinti e non definiscono una durata massima complessiva di cinque secondi per l’intero invio. I segnaposto `smtp.example.invalid`, `not-configured` e `noreply@example.invalid` forniti dall’utente sono esempi non operativi, non credenziali o impostazioni utilizzabili per Gmail. Anche il valore reale di `MAIL_PASSWORD_RESET_URL` sarà specifico dell’ambiente. Formato concordato del link: URL configurato seguito da `#token=` e dal token di recupero; il nome del parametro è `token`. Il valore base non include un frammento preesistente. Nessuna pagina di recupero è creata da questa impostazione.

Gmail documenta `smtp.gmail.com` e la porta `587` per STARTTLS; l’uso delle App password richiede la verifica in due passaggi dell’account. Riferimenti tecnici consultati il **2026-12-06**: [configurazione SMTP Gmail](https://support.google.com/mail/answer/7104828?hl=en), [App password Google](https://support.google.com/accounts/answer/185833?hl=en), [invio email e timeout Spring Boot](https://docs.spring.io/spring-boot/reference/io/email.html). Questi riferimenti non attestano una prova con l’account dell’utente né richiedono aggiornamenti dello stack.

### Token nel link: formato concordato

Decisione dell’utente del **2026-12-06**: usare **`#token=...`**. Il servizio email compone il link a partire da `MAIL_PASSWORD_RESET_URL`; il futuro frontend leggerà il frammento e invierà il token nel corpo JSON del reset F01 soltanto alla conferma dell’utente. Il frontend resta escluso dall’implementazione del servizio email.

Su richiesta dell’utente, il confronto riguarda il trasporto del token, non una differenza di visibilità nella barra degli indirizzi: entrambi i formati sono leggibili nel link e dal JavaScript della pagina.

| Formato illustrativo | Richiesta iniziale della pagina | Successiva operazione di reset |
| --- | --- | --- |
| `/reset-password?token=TOKEN` | Il browser include il token nella query HTTP inviata al server che serve la pagina; può comparire nei relativi log di accesso, secondo la configurazione. | Il futuro client legge la query e invia il token nel corpo JSON del reset F01. |
| `/reset-password#token=TOKEN` | Il frammento resta nel browser e non è incluso nella richiesta HTTP della pagina. | Il futuro client legge il frammento e invia comunque il token nel corpo JSON del reset F01. |

Il frammento evita l’invio automatico del token al server della pagina durante il caricamento, ma non nasconde il link al suo possessore né al JavaScript della pagina. Il confronto con la query resta una spiegazione della decisione; il formato approvato è soltanto quello con frammento. Il percorso sopra è illustrativo; nessuna rotta frontend viene aggiunta. Riferimenti: [query URI](https://developer.mozilla.org/en-US/docs/Web/URI/Reference/Query) e [frammento URI](https://developer.mozilla.org/en-US/docs/Web/URI/Reference/Fragment), consultati il 2026-12-06.

## Piano di implementazione

Il piano approvato è stato avviato su richiesta esplicita dell’utente del **2026-12-06**. Le prime cinque fasi sono implementate; la sesta comprende verifica automatica e consegna, mentre la prova reale Gmail resta subordinata ai valori operativi esterni.

### 1. Configurazione isolata e abilitazione della consegna

[MailSettings](../../springboot_app/app/src/main/java/webapp/mail/MailSettings.java) legge le impostazioni come stringhe e isola errori di risoluzione, parsing e validazione. Richiede indirizzi singoli, host e porta validi, protocollo SMTP, autenticazione e STARTTLS abilitati e obbligatori, timeout interi positivi. L’URL base ammette HTTP/HTTPS, senza credenziali, frammento o parametro `token`; la sua indisponibilità disabilita soltanto il recupero.

[MailTransport](../../springboot_app/app/src/main/java/webapp/mail/MailTransport.java) mantiene privato `JavaMailSenderImpl`. Le autoconfigurazioni Boot di sender, validazione e salute mail sono escluse in `AppApplication`: nessun binding tipizzato o controllo Actuator può impedire il bootstrap. `MAIL_TEST_CONNECTION=true` esegue un unico controllo differito nel worker al primo messaggio; un fallimento disabilita il trasporto fino al riavvio, senza retry. Nessuna connessione viene aperta durante il bootstrap.

### 2. Template HTML e testo semplice

I sei template approvati sono presenti in `templates/mail/`. [MailTemplateService](../../springboot_app/app/src/main/java/webapp/mail/MailTemplateService.java) usa motori Thymeleaf Spring separati per HTML e TEXT e una lista chiusa di template. L’HTML usa testo con escaping; il testo semplice conserva nickname e link leggibili. La scadenza assoluta acquisita alla creazione del token viene formattata in UTC. Il link aggiunge soltanto `#token=...` alla base configurata.

### 3. Composizione MIME e trasporto

[EmailSenderService](../../springboot_app/app/src/main/java/webapp/mail/EmailSenderService.java) espone le tre operazioni dedicate al dispatcher e condivide la composizione MIME. Valida destinatario, oggetto e template prima del rendering; crea un messaggio UTF-8 `multipart/alternative` con mittente «Cinder Rift» da `app.mail.from` e al massimo una chiamata SMTP. Eccezioni di rendering o trasporto vengono assorbite senza log o retry. Debug SMTP disabilitato; logging Thymeleaf disabilitato poiché il progetto lo usa soltanto per questi messaggi.

### 4. Consegna asincrona dopo commit

[MailDispatcher](../../springboot_app/app/src/main/java/webapp/mail/MailDispatcher.java) registra una sincronizzazione nella transazione corrente e accoda il lavoro soltanto in `afterCommit`. Senza transazione o in rollback non accoda nulla. Le closure catturano solo stringhe e `Instant`, senza entità o sessioni JDBC. L’executor dedicato ha due worker daemon e capacità di 128 task in attesa; saturazione o shutdown abbandonano il task senza eseguirlo sul thread HTTP. L’arresto scarta i task pendenti. Nessuna persistenza, outbox o ripresa automatica.

### 5. Integrazione con F01

[AuthenticationService](../../springboot_app/app/src/main/java/webapp/auth/AuthenticationService.java) acquisisce destinatario e nickname dal profilo: benvenuto dopo account, dotazione e prima sessione; recupero dopo la creazione del token; conferma dopo password, consumo dei link e revoca delle sessioni. Solo l’hash del token viene salvato. Status, payload, durata di dieci minuti, CSRF, permessi e risposta generica restano quelli F01. Nessun endpoint, schema o frontend aggiunto.

### 6. Verifica complessiva e consegna

I test dedicati sono in [webapp.mail](../../springboot_app/app/src/test/java/webapp/mail/): configurazione, rendering, MIME, transazioni, concorrenza del worker e integrazione HTTP con PostgreSQL isolato. Nessun test automatico usa destinatari o credenziali reali. Risultati correnti e limiti sono registrati nella verifica sotto. La prova Gmail richiede mittente, App password, URL dell’ambiente e destinatario di prova forniti esternamente. Nessun commit, push o PR viene creato da questa attività locale.

## Prerequisiti operativi e autorizzazione

- Implementazione autorizzata dalla richiesta esplicita dell’utente del **2026-12-06**, successiva alla pianificazione.
- Valori operativi ancora esterni: indirizzo mittente, credenziali e URL base per ciascun ambiente. La loro assenza non impedisce l’avvio né i test automatici.
- Responsabile, ID attività e issue/PR DA DEFINIRE; non assegnati da questo documento.

## Esclusioni e verifiche future

L’attività documentale iniziale del **2026-12-06** autorizzava soltanto la specifica; la successiva richiesta esplicita ha autorizzato l’implementazione backend descritta sopra. Sono esclusi verifica email, implementazione frontend, retry e log persistenti del servizio email. Le precedenti esclusioni dei controlli di recupero del 2026-11-12 sono registrate nel [contratto F01](accesso-utenti.md#controlli-esclusi-su-richiesta-esplicita-dellutente); questa pagina non le considera implementate.

I seguenti criteri definiscono il comportamento richiesto; i risultati effettivi restano distinti nella verifica corrente:

| ID criterio | Scenario | Risultato atteso |
| --- | --- | --- |
| F01-MAIL-01 | Registrazione, richiesta idonea di recupero o cambio password completati | Un messaggio del tipo corrispondente, con un solo benvenuto per la registrazione. |
| F01-MAIL-02 | Rollback dell’operazione applicativa | Nessun tentativo di invio. |
| F01-MAIL-03 | Rendering dei tre messaggi | Italiano, UTF-8, HTML e testo alternativo coerenti; nessuna password inclusa. |
| F01-MAIL-04 | Destinatario/oggetto/template mancanti oppure errore di rendering nel lavoro email | Nessun tentativo SMTP; normale risposta positiva F01 dopo commit conservata. |
| F01-MAIL-05 | Fallimento di schedulazione, SMTP, timeout o riavvio | Nessun retry, job di recupero, registro persistente o messaggio salvato; nessun annullamento del commit precedente. I fallimenti email non modificano la normale risposta positiva; un arresto del processo non garantisce il completamento della risposta HTTP o dell’invio. |
| F01-MAIL-06 | Ambiente locale e distribuito configurati | Stesso contratto `MAIL_*`; credenziali esterne, mittente da `MAIL_FROM`, link basato su `MAIL_PASSWORD_RESET_URL`. |
| F01-MAIL-07 | Account sconosciuto o non idoneo al recupero | Nessuna email; comportamento generico F01 conservato. |
| F01-MAIL-08 | Trasporto SMTP deliberatamente bloccato o lento | L’API completa la risposta dopo il commit senza attendere il trasporto; rendering e invio restano asincroni. |
| F01-MAIL-09 | Composizione del link di recupero | Il link usa l’URL base configurato e il frammento `#token=...`; il token non viene aggiunto alla query. |
| F01-MAIL-10 | Configurazione mail mancante o non valida | L’applicazione si avvia e F01 conserva il normale esito applicativo; l’invio interessato viene saltato, senza SMTP, retry o log persistenti. Un errore del solo URL base non blocca benvenuto e conferma cambio password. |

Nessuna prova reale Gmail è stata eseguita. Il recupero completo dell’utente finale dipende ancora dall’interfaccia frontend, esclusa da questa attività. I test usano un doppio di trasporto; non attestano autenticazione o consegna Gmail, limiti del provider o resa nei singoli client email.

Controlli documentali storici della pianificazione del **2026-12-06**: verificati 304 collegamenti relativi a file nei sei documenti modificati, i due nuovi riferimenti di sezione e le quattordici mappature di configurazione; `git diff --check` superato. Questa verifica precede l’implementazione e non ne attesta gli esiti.

## Verifica corrente — 2026-12-06

Verifica finale: **194 test superati**, zero fallimenti, errori o casi saltati, inclusi 50 casi mail e 72 casi trade rieseguiti dopo il limite connessioni incontrato nella suite completa. JAR prodotto con tutti i sei template verificati. La suite completa ha contato 713 test, un fallimento di seed preesistente e 72 errori di connessione poi risolti nella selezione finale. Rendering HTML ispezionato a 360 e 1000 px; validazione Compose e quattordici mappature superate; [evidenze e limiti](../report/2026-12-06-implementazione-invio-mail.md). Nessuna prova reale Gmail.

## Collegamenti

- [F01 — Accesso e recupero password](accesso-utenti.md)
- [Interfaccia F01](../FrontEnd/accesso-utenti.md)
- [Dipendenze e configurazione backend](../../springboot_app/app/README.md)
- [Indice BackEnd](README.md)
- [Indice generale](../README.md)
