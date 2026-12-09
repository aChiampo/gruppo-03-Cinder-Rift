# Strategia di backup e ripristino PostgreSQL

Ultimo aggiornamento significativo: **2026-12-09**. Fonte: requisiti dell'utente
per `feature/recovery-strategy`, da `dev` locale, base `b835d1b`, e successiva
richiesta di avvio automatico con Docker Compose. Attività infrastrutturale,
senza nuovi ID Fxx/Dxx. La pianificazione è integrata nell'applicazione Spring Boot;
non occorre installare cron, systemd o script di deployment sul server.

## Avvio e uso

Dalla radice del normale clone Git, con la configurazione applicativa `.env`
già prevista dalla [guida di avvio](../../../guida-avvio.md):

```bash
docker compose up --build --wait
```

Compose abilita il backup nel backend. Spring lo esegue **ogni giorno alle 01:00 UTC**,
nel fuso dei cleanup esistenti delle 03:00. Un thread dedicato evita che un export
lungo ritardi tali cleanup. Se si cambiano i fusi dei cleanup, configurarli entrambi
allo stesso valore: il backup lo eredita e l'applicazione rifiuta una discordanza.
Le esecuzioni perse mentre l'applicazione è ferma non vengono recuperate.
**L'utente ha esplicitamente accettato che, con l'applicazione ferma, i backup si fermino.**

La directory host predefinita è **`../cinder-rift-backups`**, accanto al repository,
quindi esterna sia all'applicazione sia al volume PostgreSQL. Compose la crea e
la monta in `/backups`; l'entrypoint ne prepara proprietario e permessi, poi avvia
Java come UID/GID `10001:10001`. Export pianificati e manuali usano lo stesso utente.
Solo l'inizializzazione della directory avviene come root. Non è montato il socket Docker.

Per un export immediato, senza attendere le 01:00:

```bash
docker compose exec --user 10001:10001 spring_app bash /app/backup.sh
docker compose exec --user 10001:10001 spring_app cat /backups/last-success
docker compose logs spring_app
```

Il primo comando deve terminare con codice zero. I log riportano inizio, successo
o errore; `last-success` conserva ora UTC, ID backup e commit dell'ultima esecuzione
conclusa. Resta invariato dopo un errore. Non sono implementati avvisi esterni.

| Configurazione opzionale in `.env` | Default e significato |
| --- | --- |
| `POSTGRES_BACKUP_DIR` | `../cinder-rift-backups`; percorso host, per esempio `/srv/backups/cinder-rift` su Linux |
| `APP_DATABASE_BACKUP_ENABLED` | `true` in Compose; impostare `false` per disabilitare il job |
| `APP_SECURITY_SESSION_TOKEN_CLEANUP_ZONE` | `UTC`; determina anche il fuso del backup |
| `APP_SECURITY_PASSWORD_RESET_TOKEN_CLEANUP_ZONE` | `UTC`; deve coincidere con il precedente |
| `POSTGRES_VOLUME_NAME` | `cinder-rift-postgres-data`; selezionare un nome nuovo per il ripristino |

Non impostare `POSTGRES_BACKUP_DIR` dentro il repository o nel volume dati.
La directory è dedicata ai backup. Su Linux i permessi sono `0700` per directory
e `0600` per file; su Docker Desktop valgono anche le autorizzazioni del filesystem
host. Non occorre installare PostgreSQL o Bash sull'host: gli strumenti sono nell'immagine.
Le esecuzioni Java locali fuori Compose hanno il job disabilitato per default.

## Perimetro e decisioni

Si salva **soltanto il database PostgreSQL applicativo completo**: schema, dati,
sequenze, vincoli, indici e `public.flyway_schema_history`. Si aggiungono soltanto
commit, stato della build, indice dell'archivio e checksum. Non si salvano release,
immagini, configurazioni di deployment, directory applicative o il volume vivo.
Il motore mantiene la propria configurazione H2 dimostrativa, esclusa dal backup.

**Su richiesta di Chiampo del 2026-12-09, i backup restano per il momento non cifrati.**
Non esiste una chiave di recupero da archiviare o fornire. Una futura cifratura
richiederà una decisione sul metodo e sulla gestione della chiave.
La protezione è intenzionalmente solo locale: la perdita del server/disco può
perdere insieme database e backup. Non si usano Restic o servizi cloud specifici.

Ruoli globali e password PostgreSQL non appartengono al dump del singolo database:
il ripristino ricrea il ruolo proprietario con l'inizializzazione del container.
Eventuali ruoli aggiuntivi futuri richiederanno un aggiornamento della procedura.
Non sono previsti WAL/PITR o recupero al secondo.

## Export, associazione al commit e conservazione

[DatabaseBackup.java](../../../springboot_app/app/src/main/java/webapp/backup/DatabaseBackup.java)
avvia lo [script nativo](../../../scripts/database/backup.sh). Il backend include
`pg_dump` e `pg_restore` **18**, Bash, coreutils, `flock`, dati dei fusi e `su-exec`.
Lo script si collega a `postgres:5432` con le stesse impostazioni database di Compose.
`pg_dump --format=custom` esporta un'istantanea consistente, senza filtri per tabella
o schema e senza copiare i file del volume attivo. Riferimenti:
[pg_dump 18](https://www.postgresql.org/docs/18/app-pgdump.html) e
[pg_restore 18](https://www.postgresql.org/docs/18/app-pgrestore.html).

Il [Dockerfile backend](../../../springboot_app/app/Dockerfile) legge automaticamente
il commit dal repository **usato per la build**, grazie al contesto dalla radice.
L'[ignore dedicato](../../../springboot_app/app/Dockerfile.dockerignore) limita gli
input ai metadati Git e ai file necessari. L'immagine finale contiene soltanto
`/app/deployed-commit.txt` e `/app/build-state.txt`, senza Git o repository.
Il backup legge questi file immutabili dell'immagine in esecuzione: un successivo
checkout sul server non cambia il commit associato. Non servono `GIT_COMMIT` manuale,
label sulle altre immagini o accesso all'API Docker dall'applicazione.

La build richiede un normale clone con `.git` disponibile; archivi di sorgenti e
worktree con metadati esterni non sono coperti da questa procedura. Se gli input
backend hanno modifiche locali, `build_state=dirty` segnala che l'hash identifica
la base Git, senza includere le modifiche non committate. Per un recupero esatto
del codice usare build da commit puliti. Il database resta ripristinabile; l'hash
da solo non ricrea modifiche locali o release, che restano fuori perimetro.

Il backup scrive prima in `.pending.*` nella directory host. Verifica successo
di `pg_dump`, archivio non vuoto, TOC con `pg_restore --list`, presenza dei dati
Flyway e lettura/decompressione completa con `pg_restore --file=/dev/null`.
Quest'ultimo controllo non esegue SQL: un ripristino reale è una prova distinta.
Calcola e verifica SHA-256 per dump, commit, metadati e TOC. Una rinomina pubblica
il bundle; i checksum rilevano corruzioni accidentali, senza autenticazione crittografica.

```text
cinder-rift-backups/
  daily/20261209T010000Z/
    database.dump
    commit.txt
    metadata.txt
    archive.list
    SHA256SUMS
  weekly/2026-W50/       # Independent bundle, using hard links
  last-success
  .backup.lock
```

| Livello | Conservazione |
| --- | --- |
| Giornaliero | Sette giorni dal timestamp di inizio export |
| Settimanale | Primo giornaliero riuscito di ogni settimana ISO; settimana corrente e sette precedenti |

La selezione settimanale è una scelta implementativa, non un'approvazione della
precedente proposta della domenica. Le settimane iniziano lunedì nel fuso dei job.
L'intero bundle settimanale usa hard link: nessun secondo export e nessuna perdita
quando si elimina il nome giornaliero. Non modificare in posizione file pubblicati:
gli hard link condividono i contenuti. Una settimana senza successi non ha nuovi punti.

`flock` impedisce backup concorrenti, compresi quelli manuali. La pulizia è eseguita
solo dopo un nuovo punto valido e la selezione settimanale riuscita; prima delle
cancellazioni si controllano i metadati dell'intero piano. Errori di connessione,
export, validazione o commit non eliminano i punti precedenti. Un errore del filesystem
durante la pulizia può lasciare copie scadute e richiede controllo operativo.
Occorre spazio per un nuovo export: non si cancellano preventivamente backup per liberarlo.
Un arresto improvviso può lasciare `.pending.*`, che non sono punti di recupero;
verificarle e rimuoverle manualmente con il backend fermo.

Durante aggiornamenti o migrazioni fermare prima il backend, lasciando terminare
eventuali backup. Non avviare altre istanze applicative con migrazioni concorrenti
durante l'export. Le impostazioni correnti prevedono un solo backend Compose.

## Ripristino su un volume nuovo

Esempi per shell Bash sul server; non richiedono client PostgreSQL host. Scegliere
un bundle giornaliero o settimanale, mantenendo insieme tutti i file. Procurare
separatamente codice del commit registrato e configurazione runtime: non sono salvati.
Una build `dirty` richiede anche il reperimento separato delle sue modifiche locali.

1. Fermare applicazione e database, così si arresta anche la pianificazione.
   Non usare `docker compose down -v`: conservare il volume precedente.

   ```bash
   docker compose stop react game-engine spring_app postgres
   BUNDLE=$(realpath ../cinder-rift-backups/weekly/2026-W50)
   (cd "$BUNDLE" && sha256sum --check SHA256SUMS)
   cat "$BUNDLE/metadata.txt"
   git switch --detach "$(cat "$BUNDLE/commit.txt")"
   ```

2. Scegliere un nome volume nuovo e conservarlo anche nel `.env` come
   `POSTGRES_VOLUME_NAME`, con `POSTGRES_USER`, `POSTGRES_DB` e credenziali previsti.
   Il nome non deve identificare un volume già popolato. Avviare soltanto PostgreSQL
   **18**, lasciando il backend/Flyway spento. Compose conserva il layout PostgreSQL 18.

   ```bash
   export POSTGRES_VOLUME_NAME="cinder-rift-postgres-recovery-$(date -u +%Y%m%dT%H%M%SZ)-$$"
   docker volume create "$POSTGRES_VOLUME_NAME"
   # Persist the same volume name in the deployment .env before later restarts.
   docker compose up -d --wait postgres
   ```

3. Importare nel database vuoto con transazione unica e stop al primo errore.
   Il ruolo inizializzato diventa proprietario; grant/ruoli esterni non sono necessari.

   ```bash
   docker compose exec -T postgres sh -ec \
     'exec pg_restore --no-password --username="$POSTGRES_USER" --dbname="$POSTGRES_DB" --exit-on-error --single-transaction --no-owner --no-privileges' \
     < "$BUNDLE/database.dump"
   docker compose exec -T postgres sh -ec \
     'psql -X --no-password -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v ON_ERROR_STOP=1 -c "SELECT installed_rank, version, checksum, success FROM public.flyway_schema_history ORDER BY installed_rank"'
   ```

4. Verificare cronologia/checksum Flyway, conteggi, dati, vincoli e sequenze attesi.
   Solo dopo questi controlli avviare il codice corrispondente al backup:

   ```bash
   docker compose up --build --wait
   docker compose exec --user 10001:10001 spring_app bash /app/backup.sh
   ```

   Flyway deve validare la cronologia: non usare `clean`, `repair` o baseline per
   nascondere divergenze. Le precedenti riscritture richiedono il codice storico
   corretto. Controllare salute e flussi applicativi essenziali. Il job riparte
   automaticamente; il volume originale resta disponibile per una decisione manuale
   di rollback. In caso di errore fermarsi e non avviare scritture su due copie divergenti.

## Verifiche ed evidenze

Verifiche dell'attività: **2026-12-09**, branch `feature/recovery-strategy`, base
`b835d1b` e modifiche non committate. Dieci test mirati Java superati:
`DatabaseBackupTests`, `SessionTokenCleanupTests`, `PasswordResetTokenCleanupTests`.
Verificati orario UTC, override del fuso, rifiuto della discordanza, job disabilitato
fuori Compose e scheduler distinti. Comando dalla cartella backend con JDK 21:

```bash
./mvnw -o -Daether.syncContext.named.factory=rwlock-local \
  -Dtest=DatabaseBackupTests,SessionTokenCleanupTests,PasswordResetTokenCleanupTests test
```

Lo [script di test](../../../scripts/database/test-backup.sh) è **superato**:
export singolo, otto percorsi di errore, checksum, commit/stato build, conservazione
giornaliera/settimanale e cambio d'anno, con tool simulati.

**Integrazione Compose e ripristino PostgreSQL 18 superati**, su Docker Desktop Linux
29.10.1, con progetto `cinder-recovery-test`, immagini, porte, directory backup e
due volumi database dedicati. Nessun volume applicativo esistente utilizzato:

- Build reale delle tre immagini e avvio dei quattro servizi con healthcheck riusciti.
- PostgreSQL server **18.6**, client **18.7**; sedici migrazioni Flyway applicate su volume vuoto.
- Trigger Spring accelerato soltanto nell'override di test a ogni 15 secondi:
  export automatici riusciti e file effettivamente visibili nella directory host.
  L'orario di produzione resta 01:00, verificato separatamente nei test Java.
- Verificati commit immutabile nell'immagine, stato `dirty` della build locale,
  export come utente `spring` e rifiuto tramite vero lock Linux.
- Ripristino del bundle settimanale in un secondo volume vuoto: corrispondono i
  conteggi di **35 tabelle**, i valori di **25 sequenze**, le **16 righe Flyway**
  con checksum e successo, e il conteggio degli indici.
- Riavvio dell'intera applicazione ripristinata: quattro servizi sani, Flyway valida
  le sedici migrazioni e non ne applica altre; i backup automatici riprendono.
- Export nativo su database inesistente rifiutato, con archivio settimanale precedente
  invariato. Controlli di link locali e `git diff --check` eseguiti a chiusura.

La prova usa dati dimostrativi e override isolati, non un server di produzione.
La suite applicativa completa, i test browser e la resistenza a guasti fisici del
disco non fanno parte di questa verifica. Il materiale temporaneo di test non
serve all'avvio normale con Compose.

## Collegamenti

- [Indice BackEnd](../README.md) · [Indice generale](../../README.md)
- [Schema della base di dati](database-schema-v1.1.md)
- [Backend e Flyway](../../../springboot_app/app/README.md)
- [Avvio](../../../guida-avvio.md) · [Compose](../../../compose.yaml)
