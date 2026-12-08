# Completamento degli effetti degli equipaggiamenti

ID: F07/D03, snapshot F05/F07. Attività del **2026-12-06**, approvata dall'utente dopo la revisione del piano. Modifiche locali non committate sul branch `campaing_decks`; nessuna PR o distribuzione eseguita.

## Comportamento implementato

| Espansione | Carta | Regola |
| --- | --- | --- |
| CR02 | Induction Sight | +1 attacco soltanto contro `CYBORG` e `ALIENI`. |
| CR02 | Containment Shell | +3 difesa all'ingresso di ogni nuova creatura, -1 attacco, minimo finale 1. |
| CR03 | Arc Knuckles | +2 attacco soltanto contro `CULTISTI` e `MOSTRI_RADIOATTIVI`. |
| CR03 | Parity Coupler | +2 attacco quando gli `energyCost` delle creature attive sono uguali. |
| CR03 | Lastlight Bracers | +3 attacco quando la difesa residua della creatura ospite è al massimo 3. |

Quattro handler e codici nuovi si aggiungono ai tre esistenti: filtro di fazione condiviso da due carte, uguaglianza energia, soglia difesa residua e minimo attacco. Il registro seleziona il comportamento tramite codice, senza dipendere dagli ID del catalogo. Gli handler condizionali restituiscono contribuzioni locali allo scambio, senza modificare `attackModifier` o l'equipaggiamento condiviso.

Gli effetti all'ingresso conservano l'ordine equipaggiamenti dei due giocatori, poi creature. Prima dei danni vengono calcolati entrambi gli attacchi, con formula `max(minimum, baseAtk + attackModifier + factionBonus + conditionalBonus)`. Il minimo predefinito è 0; con più minimi prevale il maggiore. I bonus del primo scambio fanno parte di `attackModifier` finché non scadono. Raggiungere la soglia di Lastlight Bracers durante uno scambio modifica l'attacco dal successivo, se la creatura sopravvive. Una nuova creatura usa statistiche e condizioni proprie.

La validazione rifiuta codici ignoti, parametri mancanti o extra, importi condizionali non positivi, soglie/minimi non positivi, tipi errati, array vuoti e fazioni sconosciute o duplicate. Le fazioni sono enum canonici del motore. I parametri sono copiati ricorsivamente per impedire mutazioni attraverso array o oggetti annidati.

Il log `[EFFECT]` espone condizioni, avversario, energie, difesa residua, bonus e minimo, anche quando una condizione non concede bonus. Le righe `Scambio` restano compatibili con il parser React. Il payload generico e `BattleSnapshotService` non richiedono modifiche di produzione, nuove colonne o endpoint.

## Migrazioni e compatibilità

Su richiesta esplicita dell'utente è aggiornata direttamente **V8**, senza creare migrazioni: sette codici e venti associazioni coprono tutti i quindici equipaggiamenti CR01–CR03. Containment Shell ordina difesa, penalità e minimo. Le associazioni risolvono carte per espansione/nome ed effetti per codice; gli ID sono generati dal database. V7 resta sufficiente.

Installazioni nuove e cronologie anteriori a V8 applicano il seed completo. Un database che abbia già applicato una V8 diversa richiede una conversione concordata separatamente: Flyway non riesegue una migrazione applicata e rileva differenze di checksum. Nessun `repair`, reset o conversione automatica del database applicativo è incluso. Supporto del motore e associazioni nuove vanno distribuiti insieme, oppure con il motore per primo.

La V5 già modificata e il documento lore non tracciato erano presenti prima dell'attività e sono preservati. La correzione di tre potenze LEGENDARY già presente in V5 non appartiene a questo intervento.

## Verifiche

Ambiente: Windows, JDK **21.0.11**, Maven Wrapper offline con `-Daether.syncContext.named.factory=rwlock-local`. Le prove PostgreSQL usano un container temporaneo dedicato, senza volumi applicativi, con PostgreSQL **18.6** e database separati. La chiave JWT per i test è generata soltanto nel processo di verifica.

- Motore: **75 test JUnit superati**, zero fallimenti/errori/casi saltati; inclusi 16 nuovi casi per condizioni, trasferimenti, sostituzioni, soglie, simultaneità, ordine dei modificatori, immutabilità e isolamento. Dopo un aggiustamento della simulazione di morte nel test, i 16 casi nuovi sono nuovamente superati.
- Backend: **63 test mirati superati** con `clean test`, zero fallimenti/errori/casi saltati: `CardEffectsMigrationDatabaseTests`, `BattleFlowDatabaseTests`, `BattleEngineClientTests`, `BattleResponseAdapterTests`. Dopo aver ristretto l'audit alle identità previste, i **7 test di migrazione sono nuovamente superati**, inclusa la carta omonima senza effetti in un'altra espansione. Verificati sul database temporaneo 16 migrazioni applicate, sette codici e venti associazioni sui quindici equipaggiamenti.
- Integrazione tra moduli: **5/5 casi superati**. `BattleFlowDatabaseTests` esporta lo snapshot realmente caricato dal database e serializzato sulla chiamata HTTP al doppio del motore. Il programma di verifica legge quei JSON con il vero `ChallengerDeckMapperService`, esegue `CombatEngine` e controlla statistiche e log. Seleziona una creatura dello snapshot senza effetti propri per isolare l'equipaggiamento, senza riscrivere il payload degli effetti.
- Frontend: **8 test del parser/replay superati**, eseguiti direttamente con `node tests/battleReport.test.js`; il runner con isolamento di processo aveva ricevuto `spawn EPERM` nell'ambiente ristretto.
- Benchmark: **9 test Python superati**, inclusi compilazione/esecuzione del vero motore, riproducibilità e validazione dei mazzi.

Il manifest di test `equipment-effects.json` confronta identità, codici, JSON completo e ordine di tutte le associazioni attese. Il controllo si limita alle quindici identità previste e ammette altre carte senza effetti. Le prove coprono installazione nuova, progressione da prima di V8, ID generati e gap, nomi uguali in espansioni differenti, rollback per carta attesa mancante e rifiuto di una cronologia V8 con checksum differente.

Nel primo tentativo backend mancava la configurazione JWT richiesta. Nel successivo sono emerse due aspettative di saldo preesistenti che ignoravano le 500 Scaglie della registrazione: nel test toccato il saldo viene ora confrontato con quello iniziale più il premio. È stato inoltre rilevato un vecchio file V20 soltanto in `target/classes`, assente dai sorgenti; la verifica finale usa `clean test` e un nuovo database temporaneo per escluderlo. Nessuna V20 è stata aggiunta ai sorgenti.

Comandi principali, dalle rispettive directory:

```powershell
# springboot_app/game_engine
.\mvnw.cmd -o '-Daether.syncContext.named.factory=rwlock-local' test

# springboot_app/app, con datasource isolato e chiave JWT temporanea configurati
.\mvnw.cmd -o '-Daether.syncContext.named.factory=rwlock-local' '-Dtest=CardEffectsMigrationDatabaseTests,BattleFlowDatabaseTests,BattleEngineClientTests,BattleResponseAdapterTests' '-Dequipment.snapshot.directory=<workspace>\temp\equipment-snapshots' clean test

# cinder-rift
node tests/battleReport.test.js

# temp, cartella esterna al repository
python -m unittest -v test_benchmark
python verify_equipment_snapshots.py --java-home 'C:\Program Files\Java\jdk-21.0.11'
python test_campaign.py --java-home 'C:\Program Files\Java\jdk-21.0.11' --games 1000 --seed 20261206 --output equipment-results
```

Il sorgente del programma di verifica e gli artefatti rimangono nella cartella `temp` del workspace, esterna al repository; il riepilogo seguente è autosufficiente per la revisione nel repository. Non occorre aggiungere dipendenze Maven tra applicazione e motore.

## Confronto del benchmark

Fixture CR01 mirror contro i cinque mazzi proposti: **1.000 partite per stage**, 5.000 totali, seed **20261206**. Confrontati gli input: statistiche del catalogo, composizioni dei mazzi, seed e numerosità sono identici; cambiano gli effetti implementati. La baseline in `temp/results` è preservata e il nuovo risultato è in `temp/equipment-results`.

| Stage | Vittorie giocatore prima | Vittorie giocatore dopo | Pareggi dopo | Sconfitte dopo | IC 95% della vittoria dopo |
| --- | --- | --- | --- | --- | --- |
| 1 | 100,0% | 100,0% (1000) | 0 | 0 | 99,6–100,0% |
| 2 | 99,9% | 99,8% (998) | 2 | 0 | 99,3–99,9% |
| 3 | 97,8% | 96,8% (968) | 24 | 8 | 95,5–97,7% |
| 4 | 96,3% | 91,8% (918) | 47 | 35 | 89,9–93,3% |
| 5 | 94,3% | 90,5% (905) | 74 | 21 | 88,5–92,2% |

Nessun equipaggiamento dei cinque mazzi risulta privo di associazioni. La difficoltà osservata cresce tra gli stage; le vittorie del giocatore restano elevate. Gli intervalli Wilson sono marginali per stage e i pareggi contano come non vittorie: questo confronto descrittivo non è un test di significatività. Parity Coupler è verificato separatamente perché non compare nei cinque mazzi.

## Limiti

Non eseguiti: intera suite backend, browser, distribuzione Compose o deploy, bilanciamento automatico e aggiornamento di un database applicativo già migrato. La verifica tra moduli usa gli snapshot esportati e il vero mapper/motore in un processo di prova; non avvia il servizio HTTP reale del motore. Il benchmark non verifica campagna installata, progressione, autenticazione, premi, persistenza o collezione di un utente reale.

Il database applicativo e la sua cronologia Flyway non sono stati ispezionati o modificati. I risultati PostgreSQL riguardano soltanto database temporanei; il container di verifica è stato rimosso al termine. Controllati 322 collegamenti relativi nei documenti interessati, senza destinazioni mancanti, e `git diff --check` superato. Contratto corrente: [effetti e responsabilità](../BackEnd/app-battaglie.md#attivazione-e-responsabilità-degli-effetti); regole: [regolamento del prototipo](../Digital/regolamento-base.md).
