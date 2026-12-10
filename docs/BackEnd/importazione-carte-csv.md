# Importazione CSV delle carte

ID: F10/F04. Ultimo aggiornamento: **2026-12-09**.
Fonte: richiesta dell'utente di importare nuove carte dal backoffice.
Questo è il contratto canonico dell'importazione; il CRUD resta descritto in
[gestione amministrativa](gestione-amministrativa.md#api-amministrative-dei-cataloghi-implementate).

## Formato adottato

Una riga rappresenta una **nuova carta**, con ID generato dal database.
CSV UTF-8 (BOM iniziale facoltativo), separatore virgola, terminatori LF o CRLF.
Le virgolette doppie racchiudono campi con virgole, virgolette o ritorni a capo;
una virgoletta interna si scrive `""`. Non sono ammessi separatori alternativi,
commenti o righe vuote intermedie. Il ritorno a capo finale è facoltativo.
Intestazione obbligatoria, esatta e nell'ordine seguente; la colonna finale
`effects` è facoltativa. Restano accettati i file precedenti con le prime 14 colonne.

```csv
name,description,typeId,energyCost,power,rarityId,attack,defense,factionId,expansionId,standardImageUrl,extendedArtImageUrl,fullArtImageUrl,alternateArtImageUrl,effects
```

| Colonne | Regola |
| --- | --- |
| `name` | Obbligatorio e non vuoto dopo trim |
| `description` | Testo facoltativo; vuoto significa `null` |
| `typeId`, `rarityId`, `factionId`, `expansionId` | ID interi positivi di riferimenti esistenti non cancellati; vuoto significa `null` |
| `energyCost`, `power`, `attack`, `defense` | Interi con segno a 32 bit, come il CRUD; vuoto significa `null` |
| `standardImageUrl` | URL facoltativo; viene sempre creata l'arte `STANDARD`, anche senza immagine |
| `extendedArtImageUrl`, `fullArtImageUrl`, `alternateArtImageUrl` | Se valorizzati creano rispettivamente `EXTENDED_ART`, `FULL_ART`, `ALTERNATE_ART`; vuoto significa variante assente |
| `effects` | Colonna finale facoltativa: array JSON di oggetti `effectCode` e `parameters`; cella vuota o `[]` significa nessun effetto |

Gli spazi esterni ai valori vengono rimossi. Gli URL sono stringhe come nel CRUD:
non vengono scaricati né caricati file immagine. Devono essere univoci nel file
e nell'intera tabella artwork, comprese le carte cancellate logicamente.
Gli ID dei riferimenti dipendono dall'ambiente: verificarli nel catalogo corrente
e nel modulo carta del backoffice. Il file non crea cataloghi di riferimento,
nuove definizioni o implementazioni di effetti, flavor text, copie in collezione
o mazzi. Può associare effetti esistenti supportati dal motore.

Il [modello scaricabile](../../cinder-rift/public/templates/cards-import.csv)
contiene due carte illustrative senza riferimenti numerici né immagini:
una senza effetti e una con due effetti esistenti e relativi parametri.
Non è una conversione automatica dei cataloghi editoriali presenti in `Carte/`.

## Effetti delle carte

Estensione del **2026-12-09**, su richiesta dell'utente. Esempio del contenuto
JSON della cella `effects`:

```json
[
  {"effectCode":"ATTACK_BONUS","parameters":{"amount":2}},
  {"effectCode":"STARTING_DEFENSE_MODIFIER","parameters":{"amount":3,"minimum":1}}
]
```

Ogni oggetto contiene soltanto `effectCode` e `parameters`, entrambi obbligatori.
Il codice deve corrispondere esattamente a un effetto esistente supportato;
`parameters` deve essere un oggetto JSON con i campi previsti per quell'effetto.
Codici e specifiche sono consultabili in `GET /api/admin/effects`, secondo il
[contratto amministrativo](gestione-amministrativa.md). I codici vengono risolti
negli ID del database corrente durante la transazione, così il CSV non dipende
dai valori degli ID effetto. L'ordine nell'array determina `executionOrder`,
partendo da 1; `effectId` ed `executionOrder` non sono colonne o proprietà
scrivibili nel CSV. Più occorrenze dello stesso effetto restano ordinate come
nel CRUD.

La validazione riusa `EffectParameterValidator`: interi JSON a 32 bit senza
conversione di stringhe, decimali o booleani, positività dove richiesta,
parametri obbligatori e nessuna chiave extra. I filtri di fazione usano i codici
del motore (`CYBORG`, `MOSTRI_RADIOATTIVI`, `SAPIENS`, `CULTISTI`, `ALIENI`), con
array non vuoto e senza duplicati. `null`, oggetti al posto dell'array, chiavi
JSON duplicate e contenuti dopo la fine del JSON sono rifiutati.

Le virgolette JSON vanno raddoppiate nel CSV, racchiudendo la cella tra virgolette.
Per esempio una singola cella con un effetto viene scritta così:

```csv
"[{""effectCode"":""ATTACK_BONUS"",""parameters"":{""amount"":2}}]"
```

Con l'intestazione a 15 colonne, tutte le righe devono contenere anche la cella
`effects`, eventualmente vuota. Con quella precedente a 14 colonne, tutte le
carte vengono importate senza effetti. La descrizione resta testo editoriale
e non viene interpretata come comportamento eseguibile.

## Endpoint e atomicità

`POST /api/admin/cards/import`, Bearer JWT con ruolo `ADMIN`, corpo
`multipart/form-data` con una parte file chiamata `file`, nome `.csv`
(estensione senza distinzione maiuscole/minuscole). Il MIME del file non è
vincolante; il server verifica i byte. Limiti: **1 MiB** (1.048.576 byte) e
**1.000 carte**, almeno una carta oltre all'intestazione.

Il servizio legge e valida l'intero file prima delle scritture; acquisisce il
guard catalogo F10 e verifica riferimenti, codici effetto e URL nella stessa
transazione delle creazioni. Qualsiasi errore annulla tutte le carte, le varianti
e le associazioni di effetti del lotto, anche dopo un inserimento già riuscito.
La risposta `201` contiene `{"importedCount":2,"cardIds":[101,102]}`:
gli ID reali sono generati e ordinati come le righe del file.

Errori in formato `ProblemDetail`: `400` per file mancante/vuoto, formato,
codifica, intestazione, numero di colonne, valori, JSON degli effetti, parametri
o riferimenti non validi;
`409` per URL duplicati; `413` per file troppo grande; `401` senza login,
`403` per `USER`, `415` per corpo non multipart; `503` per contesa del guard.
L'errore indica il primo problema, con `record` (intestazione = 1, prima carta = 2,
anche con testi multilinea) e `field` quando disponibili. Correggere e reinviare.
Per esempio `effects[1].parameters.amount` indica `amount` del secondo effetto:
gli indici negli array partono da 0, i numeri dei record da 1.

Non è previsto aggiornamento, deduplicazione per nome o idempotenza: un nuovo
invio riuscito crea altre carte; URL già usati causano invece `409`.
Dopo timeout o errore di rete controllare il catalogo prima di ripetere l'invio.

## Piano in cinque commit

1. Definire questo formato e il modello CSV.
2. Implementare lettura e validazione Java, con prove dei casi limite.
3. Implementare creazione atomica e endpoint amministrativo, con prove mirate.
4. Collegare upload, modello, errori e aggiornamento catalogo nel backoffice.
5. Allineare indici, documentazione delle aree ed evidenze delle verifiche reali.

## Estensione effetti e verifica corrente del 2026-12-09

Implementata la colonna facoltativa `effects`, mantenendo compatibili i file
a 14 colonne. `CardCsvEffectsReader` legge JSON con chiavi univoche e ne valida
struttura, codici supportati e parametri tramite `EffectParameterValidator`.
`CardImportValidator` risolve i codici negli ID correnti sotto il guard catalogo
e prepara le richieste complete prima della prima scrittura. Il repository
esistente persiste le associazioni nella stessa transazione delle carte e degli
artwork; non sono necessarie migrazioni o nuove dipendenze.

Verifica con JDK **21.0.11** e PostgreSQL **18.6** in un container temporaneo
isolato, senza volumi applicativi; database applicativo e servizio live non
modificati. Da `springboot_app/app/`, con datasource e chiave JWT di prova e
`SPRING_DOCKER_COMPOSE_ENABLED=false`:

```powershell
./mvnw.cmd -o '-Daether.syncContext.named.factory=rwlock-local' '-Dtest=CardCsvReaderTests,CardCsvEffectsReaderTests,CardImportValidatorTests,CardImportDatabaseTests,CardCollectionControllerDatabaseTests,SecurityConfigurationTests,AdminCatalogControllerDatabaseTests' test
```

**136 test superati**, nessun fallimento, errore o caso saltato: 24 parser CSV,
36 parsing/validazione effetti, 4 risoluzione e validazione del lotto,
13 importazione DB/HTTP, 14 catalogo/collezione, 40 sicurezza e 5 cataloghi
amministrativi. Verificati ordine, ID effettivi, parametri interi e array di
fazioni, celle vuote/`[]`, formato precedente, JSON malformato o ambiguo,
codici mancanti, errori con record/campo e nessuna scrittura dopo un rifiuto.
Un trigger temporaneo forza un errore durante l'inserimento dell'effetto della
seconda carta: carte, artwork ed effetti della prima sono tutti annullati.

Da `cinder-rift/`, `node tests/cardImport.test.js`: **7 test superati**;
`npm.cmd run build`: build riuscita con **1.597 moduli** e modello aggiornato in
`dist/`. Verificati i collegamenti locali e `git diff --check`. Browser, suite
backend completa e motore separato non rieseguiti. Le verifiche iniziali sotto
restano storiche.

## Implementazione e verifiche del 2026-12-09

Verifica iniziale, conservata come evidenza storica.

Implementati formato e modello (`c6e4d91`), lettura/validazione Java (`5e6d40a`),
endpoint e persistenza (`327e263`), upload React (`ca60a52`). Il quinto commit
allinea la documentazione. Nessuna migrazione o dipendenza aggiunta.
Il comportamento client è descritto nell'[area FrontEnd](../FrontEnd/gestione-amministrativa.md#importazione-carte-da-csv-f10).

[CardCsvReader](../../springboot_app/app/src/main/java/webapp/card/CardCsvReader.java)
verifica byte, struttura, valori e URL duplicati nel file;
`CardImportValidator` riusa le verifiche di `CardManagementService` su riferimenti
e URL del catalogo. `CardImportService` valida tutte le righe sotto il guard
esclusivo `(1806, 0)`, quindi usa `CardManagementRepository` in una sola transazione.
`CardImportFailure` produce gli errori senza esporre SQL o contenuti del file.
OpenAPI descrive il multipart e i codici di esito sul controller.

Esempio da PowerShell, dopo aver sostituito il token e compilato il modello:

```powershell
curl.exe -H "Authorization: Bearer <token-admin>" -F "file=@cards-import.csv" http://localhost:8081/api/admin/cards/import
```

Verifiche eseguite con JDK **21.0.11**, PostgreSQL **18** in un container temporaneo
isolato, senza volumi applicativi; le migrazioni correnti si applicano da zero.
Il container di prova viene rimosso al termine. Database applicativo non modificato.
Il worktree comprende modifiche preesistenti ai permessi F03, escluse dai commit
dell'importazione; i conteggi della regressione descrivono questa copia locale.

Da `springboot_app/app/`, con datasource e chiave JWT di prova e
`SPRING_DOCKER_COMPOSE_ENABLED=false`:

```powershell
./mvnw.cmd -o '-Daether.syncContext.named.factory=rwlock-local' '-Dtest=CardCsvReaderTests,CardImportValidatorTests,CardImportDatabaseTests,CardCollectionControllerDatabaseTests,SecurityConfigurationTests' test
```

**89 test superati**, nessun fallimento, errore o caso saltato: 24 parser,
2 validatore, 9 importazione DB/HTTP, 14 catalogo/collezione e 40 sicurezza.
Le prove d'importazione verificano commit effettivo, tutti i campi e le quattro
varianti, ID ordinati, nessuna assegnazione a collezioni/mazzi, riferimenti
cancellati, URL occupati anche da carte cancellate, invii ripetuti, ruoli,
input multipart e contesa del guard. Un trigger temporaneo forza un errore SQL
sulla seconda carta e dimostra il rollback di carta e artwork della prima.
I ruoli delle nuove prove HTTP sono simulati attraverso la catena Spring Security;
la regressione catalogo esistente usa anche sessioni JWT reali.

Da `cinder-rift/`:

```powershell
node --test tests/cardImport.test.js
npm.cmd run build -- --outDir ../.csv-import-build
```

**7 test client superati**: multipart senza intestazione JSON, Bearer, rinnovo
della sessione con lo stesso file, controlli metadata, diagnostica server,
risposte incoerenti, compatibilità JSON e nessun retry su errore di rete.
Build Vite riuscita, **1.594 moduli**. Output temporaneo separato per preservare
le modifiche preesistenti in `dist/`; per distribuire eseguire il normale build.
Nessuna verifica browser o end-to-end React/Spring live; suite backend completa
e motore separato non rieseguiti. Collegamenti locali e `git diff --check`
controllati sui file dell'attività. Nessun push.
