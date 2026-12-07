# Scambi e marketplace

ID: **F06**. Perimetro: confermato, scambi pubblici e privati di carte e token.
Specifica: **in approfondimento**. Implementazione: **schema V18, guard e lock comuni, validazioni delle prenotazioni, addebito ordinario, quindici rotte HTTP, regolamento dedicato e protezione catalogo disponibili; cleanup account F01/F13/F06 atomico disponibile**.
Responsabile: **DA DEFINIRE (Software Developer)**.
Ultimo aggiornamento significativo: **2026-12-07**, dipendenza F04 disponibile tramite PATCH della scambiabilità. Il **2026-11-30**, su decisione dell’utente cleanup account senza ripubblicazione, storico conservato, configurazione lock minima e schema V18 implementato su richiesta dell’utente; messaggi e FrontEnd rinviati. Le carte prenotate restano giocabili e l’aggiornamento della scambiabilità è disponibile tramite il PATCH della collezione; contratti HTTP, limiti e filtri definiti su delega, retry/deduplicazione/recovery esclusi. Guard catalogo e coordinamento dei lock dei servizi esistenti implementati in questa attività; tutte le sei mutazioni, controllo catalogo restrittivo e regolamento dedicato disponibili. Cleanup account atomico F06 implementato e verificato secondo la sezione dedicata; copertura completa delle mutazioni F06 ancora da estendere. Le copie ricevute aumentano solo il possesso e quelle cedute riducono possesso e scambiabilità del cedente; regola implementata nel regolamento dedicato e verificata nei casi di completamento e concorrenza coinvolti dal cleanup; matrice completa del regolamento ancora da eseguire. Il **2026-11-27**, su conferma dell’utente gli hold monetari riservano Scaglie; introdotti `ReservationReader` e `DebitService` condivisi senza migrazione F06. Le precedenti decisioni del 2026-11-18 riguardano la propagazione delle decisioni dell'utente su amicizie, cancellazione account, conservazione degli scambi completati e ripubblicazione dell'annuncio pubblico della controparte. L'allineamento ai saldi distinti dell'inventario risale al 2026-11-09; la corrispondenza degli importi monetari con le Scaglie è ora confermata. Verifiche correnti di cleanup e regressioni: [report](../report/2026-11-30-cleanup-account-scambi.md); servizi condivisi verificati con F03 secondo il contratto collegato sotto.
Fonte dati e invarianti: [specifica canonica v1.1](Database/database-schema-v1.1.md#sistema-di-scambi-e-negoziazioni).

## Obiettivo, perimetro e dipendenze

Questa pagina descrive il contratto tecnico F06 in conformità alla base di dati v1.1. La specifica del database è autonoma e prevale per struttura e invarianti; contratto HTTP, limiti e filtri sono definiti in questa pagina su delega esplicita dell’utente del 2026-11-30. Restano distinti codice disponibile, dipendenze assunte e integrazioni non implementate.

A è il pubblicatore e B il rispondente o destinatario privato. Gli identificativi sono `int`; le PK autonome sono auto-incrementali. Destinatari e partecipanti usano `USERS.id`, senza un secondo identificativo pubblico. Le FK e le chiavi composte ereditano gli interi e non generano valori.

`INVENTORY` conserva tre saldi `int` obbligatori con default `0`: `cobalt_shards` (Scaglie), `rift_cores` (Nuclei Rift), `scraps` (Rotami). Su conferma dell’utente del **2026-11-27**, `*_token_offer` e `TRADE_TOKEN_RESERVATIONS.token_amount` rappresentano Scaglie; i nomi SQL restano invariati. Nessuna equivalenza o trasferibilità implicita per Nuclei Rift e Rotami. Il [contratto F03](acquisto-pacchetti.md#acquisto-pacchetti-contratto-http) documenta lettore e addebito condivisi, comportamento senza storage e guard esclusivo utente obbligatorio per futuri scrittori di hold. Lo schema V18, tutte le sei mutazioni HTTP e il regolamento dedicato sono disponibili; cleanup account F06 integrato nella transazione F01/F13.

La pubblicazione pubblica non prenota risorse. Gli hold appartengono sempre a una `CURRENT_NEGOTIATIONS` esistente e a un'offerta accettata. Una modifica rilascia tutti gli hold, incrementa la versione e azzera entrambi i consensi: non mantiene prenotazioni di lati non accettanti. Non sono necessari hold di annuncio senza trattativa né uno stato persistito separato di “lato già prenotato”.

Dipendenze: F01 per identità e cancellazione account, F13 per richieste e amicizie reciproche, F03/F04 per disponibilità, F05/F07 per mazzi e gioco, F10 per catalogo e conversioni. Il consumo di disponibilità F03 usa già i servizi condivisi; protezione catalogo, scritture annunci, negoziazioni e regolamento sono disponibili; cleanup account integrato nella transazione F01/F13.

## Flussi

La durata confermata dall’utente il **2026-11-09** è **due giorni dalla creazione** dell’annuncio, sia pubblico sia privato. `expires_at` è immutabile: avvio, controproposte e ripubblicazione non rinnovano la scadenza.

## Annuncio pubblico

1. **Preparazione:** A definisce offerte uscenti e richieste, precise carte/arti/quantità, token e negoziabilità. Il backend valida forma e catalogo; una disponibilità letta qui non costituisce una riserva.
2. **Pubblicazione:** crea `ORIGINAL_ANNOUNCES` con `is_private = false`, `PUBLISHED`, proposta originale e scadenza. Nessuna trattativa e nessun hold. Visibilità solo dopo il commit, finché pubblicato e non scaduto.
3. **Consultazione:** B legge senza acquisire l'annuncio. Può avviare sull'originale, accettarlo direttamente o inviare una prima controproposta se negoziabile.
4. **Avvio:** acquisisce condizionalmente l'annuncio valido, crea una trattativa univoca e imposta `PENDING` nella stessa transazione; il ramo scelto determina versione, flag e hold.
5. **Trattativa:** ciascun partecipante può modificare soltanto se negoziabile. Una modifica valida sostituisce l'intera proposta, rilascia entrambi gli insiemi di hold, incrementa versione e azzera i flag atomicamente. Le nuove offerte verranno prenotate alle nuove accettazioni.
6. **Chiusura:** doppio consenso e hold esatti completano atomicamente. Il rifiuto pubblico ancora valido elimina trattativa e hold e ripubblica l'originale senza prenotazioni. La scadenza porta a `EXPIRED`; l'annullamento del pubblicatore porta a `CANCELLED` se ancora valido. Nessun rinnovo del termine.

### Prima risposta e prenotazioni

| Prima risposta di B | Versione e consensi | Effetti atomici |
| --- | --- | --- |
| Avvio sull'originale senza consenso di B | Versione `1`; A vero, B falso | Crea la trattativa, verifica e prenota A, poi ne imposta il consenso |
| Accettazione diretta dell'originale | Versione `1`; entrambi veri | Prenota entrambi, trasferisce, registra storico e chiude nello stesso commit |
| Prima controproposta negoziabile | Versione finale `2`; entrambi falsi | Compone avvio e modifica senza esporre una versione intermedia committata; nessun hold |

Il consenso alla proposta originale non passa alla controproposta. Se un avvio o un'accettazione diretta fallisce per risorse insufficienti, l'intera risposta viene annullata: l'annuncio resta pubblicato senza hold. La controproposta non garantisce disponibilità fino all'accettazione.

### Risposte simultanee

L'acquisizione cambia `PUBLISHED → PENDING` solo se pubblico e non scaduto al cutoff. Deve acquisire esattamente una riga e creare la trattativa nello stesso commit, insieme agli hold o trasferimenti richiesti dal ramo. L'unicità di `CURRENT_NEGOTIATIONS.announce_id` consente una sola trattativa. Il perdente riceve un conflitto senza effetti parziali e rilegge lo stato.

## Richiesta privata

1. A identifica B tramite il suo intero `USERS.id`; il backend verifica utenti distinti e amicizia `accepted`.
2. Crea annuncio `PENDING` e trattativa privata versione `1`, prenota A e soltanto dopo pone `p_acceptance = true`; B resta falso. Tutto nello stesso commit o rollback.
3. B può accettare o rifiutare. Se negoziabile, una modifica rilascia tutti gli hold, incrementa versione e azzera i flag; ciascun nuovo consenso prenota il lato corrispondente.
4. Il doppio consenso completa; un rifiuto valido chiude con `CANCELLED`, altrimenti con `EXPIRED`. La richiesta non diventa pubblica e il destinatario non cambia.

## Amicizie e cancellazione degli account

Decisioni dell’utente del **2026-11-18**, aggiornate il **2026-11-30** per semplificare il cleanup account; implementate e verificate per il cleanup il 2026-11-30. Il [contratto F13](amicizie.md) definisce richieste e amicizie; il [contratto F01](accesso-utenti.md#integrazione-prevista-con-f13-e-f06) distingue la cancellazione account già disponibile dalla pulizia coordinata ora implementata.

### Rimozione dell'amicizia

Un'amicizia `accepted` è necessaria per avviare un nuovo scambio privato. Rimuovere l'amicizia non invalida gli scambi pubblici o privati già esistenti: proseguono con offerte, consensi, hold e `expires_at` correnti, soggetti alle normali transizioni F06. La rimozione non rinnova il TTL e non impedisce da sola di accettare, modificare o completare una trattativa già avviata. Nuovi scambi privati richiedono nuovamente un'amicizia `accepted`. Il ruolo `ADMIN` non attribuisce privilegi aggiuntivi sulle relazioni F13.

### Cancellazione logica dell'account

Decisione dell’utente del **2026-11-30**: alla cancellazione account si eliminano gli annunci aperti `PUBLISHED` o `PENDING` che lo coinvolgono, pubblici e privati, dopo il rilascio degli hold di entrambi e la rimozione delle trattative. Il criterio comprende il pubblicatore e il rispondente/destinatario; si eliminano anche i pubblici altrui cui l’account partecipa come rispondente, indipendentemente dal TTL. Lo storico `TRADES_COMPLETED` e i trasferimenti conclusi si conservano senza scadenza o job di cancellazione. Questa decisione sostituisce la precedente ripubblicazione in caso di soft delete; il normale rifiuto fra account attivi conserva invece il proprio comportamento.

| Posizione dell'account eliminato | Comportamento richiesto |
| --- | --- |
| Pubblicatore di un annuncio pubblico aperto | Chiudere l'eventuale trattativa, rilasciare tutti gli hold di entrambi i lati ed eliminare l'annuncio aperto del destinatario della cancellazione. |
| Partecipante a uno scambio privato aperto | Chiudere la trattativa, rilasciare tutti gli hold di entrambi i lati ed eliminare l'annuncio privato coinvolto, senza trasformarlo in pubblico. |
| Rispondente a un annuncio pubblico altrui ancora valido | Rilasciare gli hold di entrambi, eliminare trattativa e annuncio aperto; nessuna ripubblicazione. |
| Rispondente a un annuncio pubblico altrui con TTL esaurito ma ancora memorizzato aperto | Rilasciare gli hold residui ed eliminare trattativa e annuncio aperto; nessuna ripubblicazione. |
| Partecipante a uno scambio completato | Conservare lo scambio e lo storico; non invertire i trasferimenti e non cancellarli per effetto del soft delete. |

La pulizia deve riconoscere il destinatario della cancellazione anche quando è soltanto rispondente o destinatario privato; non basta cercare gli annunci di cui è pubblicatore. `USERS` resta presente con `is_deleted = true`, mantenendo i riferimenti dello storico. La controparte ancora attiva conserva l’accesso allo storico secondo il contratto HTTP; la rappresentazione dell’account eliminato è rinviata insieme al FrontEnd, senza esporre dati riservati.

Decisione approvata dall’utente e implementata il **2026-11-30**: cleanup F06, cleanup amicizie F13, revoca delle sessioni, rimozione dei token di recupero e soft delete F01 condividono una sola transazione. Un errore annulla tutti gli effetti; una ripetizione non duplica trasferimenti o storico e non riapre annunci terminali.

Prima dei lock utente si individuano le controparti degli scambi aperti coinvolti. Dopo il guard catalogo condiviso, si bloccano in ordine crescente tutti gli utenti necessari, inclusi chiamante e destinatario della cancellazione. Si rileggono poi annunci e trattative e si verifica che l’insieme sia completo. Se l’insieme riletto cambia rispetto alla scoperta, anche per un completamento concorrente, si esegue rollback senza aggiungere lock fuori ordine e si restituisce `503 TEMPORARILY_UNAVAILABLE`. Si usano i lock non attendenti della configurazione minima sotto; nessun retry automatico o timeout applicativo aggiuntivo da configurare. La verifica dopo i lock e il lock esclusivo del destinatario coordinano il cleanup con nuovi scambi e completamenti concorrenti.

Il cleanup account è sincrono nella transazione F01/F13/F06: nessun worker dedicato, aggregazione o conversione precede la cancellazione degli aperti. Il cutoff non decide più alcuna ripubblicazione al soft delete. Si conserva lo storico completato e non si eseguono compensazioni, retry automatici o workflow di recovery. Le normali letture autorizzate restano disponibili. La cancellazione fisica degli annunci segue il rilascio hold e la rimozione delle trattative; non è prodotta da trigger o nuove cascate.

## Attori, autorizzazioni e offerte

L'identità deriva dalla sessione. Solo A e B leggono o modificano la trattativa; B non può acquisire il proprio annuncio. Il solo ID numerico non autorizza l'accesso e non è assunta una gerarchia di ruoli. Disponibilità dettagliata e hold sono visibili solo al proprietario. Il client non crea direttamente prenotazioni o flag autorevoli.

`P` indica A e `R` B: ogni offerta è ciò che il lato cederà. `original_r_*` è la richiesta iniziale di A. I JSON di carte sono obbligatori con default `[]`, anche vuoti.

```typescript
type CardOffer = {
    cardId: number;    // Integer CARDS.id.
    cardArtId: number; // Integer CARDS_ARTS.id_art.
    quantity: number;  // Positive integer.
};
```

Ogni coppia compare una sola volta. Il backend controlla ID interi validi, arte appartenente alla carta, quantità positive, importi generici non negativi e disponibilità al momento della prenotazione. Non sono FK annidate e non si sostituisce implicitamente un'arte. Gli importi `*_token_offer`, `token_amount` e `offer_version` restano `bigint`: il contratto HTTP sotto usa stringhe decimali canoniche per preservarne la precisione; le offerte monetarie sono limitate al dominio dei saldi `int`. I saldi di inventario sono invece `int`; gli aggiornamenti devono rispettarne il dominio e usare la corrispondenza confermata con le Scaglie.

## Modello dati: annunci, negoziazioni e prenotazioni

### Migrazione F06 V18

Su richiesta dell’utente del **2026-11-30**, implementata [V18__create_f06_trades_schema.sql](../../springboot_app/app/src/main/resources/db/migration/V18__create_f06_trades_schema.sql) dopo aver verificato che V18 fosse libera localmente. La catena locale contiene dodici script: V1–V8, V11, V13–V14 e V18. Le migrazioni preesistenti restano inalterate; V9/V10, V12 e V15–V17 restano non occupate da F06. V12 è già riservata all’altra PR. V18 crea soltanto le cinque tabelle documentate con PK/FK, unicità, default, CHECK dello stato e cinque indici non univoci, senza seed o trigger. I controlli applicativi di quantità, offerte, partecipanti, versione, disponibilità e coerenza delle scadenze restano responsabilità dei futuri servizi.

Integrare e verificare le migrazioni dei colleghi prima di applicare la catena combinata con V18. Una versione alta riduce le sovrapposizioni previste ma va comunque coordinata prima del merge. V12 resta assegnata all’altro lavoro già documentato. L’inserimento successivo di versioni inferiori su un database che ha già applicato V18 richiede una procedura esplicita; non si abilita `outOfOrder` né si usa `repair` per nascondere differenze nella cronologia. Questa attività usa soltanto un database PostgreSQL isolato; il database applicativo non viene modificato.

Le cinque tabelle seguenti derivano dalla v1.1. Gli ID autonomi si generano nel database; i riferimenti storici e le componenti delle PK degli hold non si auto-incrementano. Non è modellato un registro dei movimenti o delle revisioni intermedie.

### ORIGINAL_ANNOUNCES

Conserva annuncio e proposta iniziale. Pubblicare non riserva beni e non crea una trattativa. I campi `original_*` non cambiano; dopo un rifiuto pubblico valido si può ripubblicare l'originale senza hold e senza rinnovare la scadenza.

| Campo | Tipo | Significato |
| --- | --- | --- |
| `id` | `int` | Identificativo auto-incrementale dell’annuncio; PK. |
| `publisher_id` | `int` | ID intero di A; FK a USERS.id. |
| `created_at` | `timestamptz` | Creazione autorevole lato server. |
| `expires_at` | `timestamptz` | Scadenza immutabile a due giorni dalla creazione. |
| `status` | `varchar` | PUBLISHED, PENDING, EXPIRED, COMPLETED o CANCELLED; CHECK sul dominio. |
| `is_private` | `boolean` | Distingue richiesta privata da annuncio pubblico. |
| `is_negotiable` | `boolean` | Abilita la sostituzione della proposta corrente. |
| `original_p_cards_offer` | `jsonb` | Carte/arti e quantità inizialmente offerte da A. |
| `original_p_token_offer` | `bigint` | Token inizialmente offerti da A. |
| `original_r_cards_offer` | `jsonb` | Carte/arti e quantità inizialmente richieste a B. |
| `original_r_token_offer` | `bigint` | Token inizialmente richiesti a B. |

### CURRENT_NEGOTIATIONS

Conserva soltanto la proposta corrente e viene eliminata quando la trattativa termina. `publisher_id` e i due flag sono copie intenzionali: il backend ne mantiene la coerenza con l’annuncio. Le modifiche non cambiano partecipanti, scadenza o negoziabilità.

| Campo | Tipo | Significato |
| --- | --- | --- |
| `id` | `int` | Identificativo auto-incrementale della trattativa; PK. |
| `announce_id` | `int` | FK obbligatoria e univoca all’annuncio: al massimo una trattativa attiva. |
| `publisher_id` | `int` | ID intero di A; deve coincidere con il pubblicatore dell’annuncio. |
| `responder_id` | `int` | ID intero di B, fisso per la trattativa. |
| `is_private` | `boolean` | Copia coerente e immutabile del flag dell’annuncio. |
| `is_negotiable` | `boolean` | Copia coerente e immutabile del flag dell’annuncio. |
| `current_p_cards_offer` | `jsonb` | Carte/arti e quantità attualmente offerte da A. |
| `current_p_token_offer` | `bigint` | Token attualmente offerti da A. |
| `current_r_cards_offer` | `jsonb` | Carte/arti e quantità attualmente offerte da B. |
| `current_r_token_offer` | `bigint` | Token attualmente offerti da B. |
| `offer_version` | `bigint` | Parte da 1 e cresce a ogni modifica; la prima controproposta composta all’avvio produce 2. |
| `p_acceptance` | `boolean` | Consenso di A alla versione corrente, con hold corrispondenti; default false. |
| `r_acceptance` | `boolean` | Consenso di B alla versione corrente, con hold corrispondenti; default false. |

### TRADES_COMPLETED

Conserva la fotografia definitiva senza scadenza o job di cancellazione, su decisione dell’utente del 2026-11-30. L’unicità di `announce_id` impedisce un secondo completamento; l’assenza di FK all’annuncio permette di mantenerla dopo la pulizia. Le FK verso gli utenti restano nel DBML: cancellazione fisica e anonimizzazione sono ancora da definire.

| Campo | Tipo | Significato |
| --- | --- | --- |
| `id` | `int` | Identificativo auto-incrementale dello scambio; PK. |
| `announce_id` | `int` | ID intero storico univoco, senza FK all’annuncio. |
| `is_private` | `boolean` | Visibilità originaria, conservata anche dopo la pulizia dell’annuncio. |
| `publisher_id` | `int` | ID intero di A. |
| `responder_id` | `int` | ID intero di B. |
| `final_p_cards_offer` | `jsonb` | Carte/arti e quantità effettivamente cedute da A. |
| `final_p_token_offer` | `bigint` | Token effettivamente ceduti da A. |
| `final_r_cards_offer` | `jsonb` | Carte/arti e quantità effettivamente cedute da B. |
| `final_r_token_offer` | `bigint` | Token effettivamente ceduti da B. |
| `created_at` | `timestamptz` | Creazione del record definitivo. |
| `completed_at` | `timestamptz` | Completamento effettivo del trasferimento. |

### TRADE_TOKEN_RESERVATIONS

Conserva l’hold uscente corrente per un partecipante, con PK `(negotiation_id, id_user)`. Non modifica il saldo: limita la disponibilità spendibile fino al consumo o rilascio.

| Campo | Tipo | Significato |
| --- | --- | --- |
| `negotiation_id` | `int` | Parte della PK e FK alla trattativa con delete: cascade. |
| `id_user` | `int` | Parte della PK; FK a INVENTORY.id_user, proprietario dei token. |
| `offer_version` | `bigint` | Versione della proposta coperta dall’hold; solo per il lato accettato; una modifica elimina gli hold di entrambe le parti. |
| `token_amount` | `bigint` | Importo uscente positivo; nessuna riga per zero token. |
| `created_at` | `timestamptz` | Creazione della prenotazione. |
| `expires_at` | `timestamptz` | Stessa scadenza immutabile dell’annuncio. |

### TRADE_CARD_RESERVATIONS

Conserva gli hold uscenti per variante, con PK `(negotiation_id, id_user, id_card, id_card_art)`. Il riferimento composto a `CARDS_ARTS.(id_card, id_art)` garantisce che l’arte appartenga alla carta. Possesso e quantità sono verificati sotto i guard delle risorse.

| Campo | Tipo | Significato |
| --- | --- | --- |
| `negotiation_id` | `int` | Parte della PK e FK alla trattativa con delete: cascade. |
| `id_user` | `int` | Parte della PK e FK all’utente proprietario. |
| `id_card` | `int` | Parte della PK e della FK composta verso CARDS_ARTS. |
| `id_card_art` | `int` | Parte della PK; identifica l’arte tramite CARDS_ARTS.id_art. |
| `offer_version` | `bigint` | Versione della proposta coperta dall’hold; solo per il lato accettato; una modifica elimina gli hold di entrambe le parti. |
| `quantity` | `int` | Copie uscenti positive della precisa variante; verifica backend. |
| `created_at` | `timestamptz` | Creazione della prenotazione. |
| `expires_at` | `timestamptz` | Stessa scadenza immutabile dell’annuncio. |

## Dati e invarianti delle prenotazioni

`CARDS_ARTS` usa PK `(id_card, art_code)`, `id_art` intero auto-incrementale univoco e unicità `(id_card, id_art)`. Collezione, mazzi e hold verificano la coppia carta/arte. Il possesso è la tripla `COLLECTIONS(id_user, id_card, id_card_art)`. Gli hold non riferiscono la riga volatile di possesso: quantità e proprietà sono controlli backend.

### Dipendenza dalla collezione e uso in gioco

Decisione dell’utente del **2026-11-30**: l’aggiornamento di `tradable_replica` compete alla collezione. Su richiesta del **2026-12-07**, il [PATCH F04 della propria variante](collezione-carte.md#aggiornamento-della-scambiabilita) è implementato: solo il principal proprietario, quantità fra zero e possesso, prenotazioni vive preservate. F06 usa il valore persistito: le aperture e i trasferimenti in entrata non lo incrementano.

Il PATCH della collezione acquisisce il medesimo lock esclusivo utente e rispetta `0 <= tradable_replica <= owned_replica`; una riduzione non può scendere sotto gli hold vivi della variante. Le copie prenotate restano utilizzabili nei mazzi e nelle partite secondo la decisione sopra; disponibilità allo scambio e disponibilità al gioco sono distinte. Contratto ed evidenze del nuovo writer sono nella pagina F04 collegata.

Per ogni trattativa attiva:

1. Proprietario degli hold fra i due partecipanti, versione corrente e scadenza originale.
2. Un lato accettato ha esattamente gli hold dell'offerta uscente: riga token solo per importo positivo e righe per precise coppie carta/arte.
3. Un lato non accettato non conserva hold. Un'offerta vuota accettata è rappresentata dal flag senza righe vuote.
4. Gli hold non scaduti complessivi non superano saldo o copie scambiabili.
5. Una modifica elimina gli hold di entrambe le parti e richiede nuovi consensi.

## Prenotazioni e calcolo della disponibilita

Pubblicare non riserva. Avvio sull'originale e invio privato prenotano A; una prima controproposta finisce senza hold. Ogni accettazione riserva l'esatto lato uscente della versione corrente.

```text
// F06 monetary holds reserve Scaglie.
reservedAmount(user) = SUM(token_amount WHERE id_user = user AND expires_at > cutoff)
availableAmount(user) = cobaltShards(user) - reservedAmount(user)

reservedCopies(user, card, art) = SUM(quantity for that triple WHERE expires_at > cutoff)
availableTradableCopies(user, card, art) = tradable_replica - reservedCopies(user, card, art)
```

`cobaltShards(user)` indica il saldo `inventory.cobalt_shards`, non una funzione SQL. Gli hold attuali non hanno un discriminatore di risorsa; la somma generica non può essere sottratta da tutti e tre i saldi o usata per prenotazioni di risorse diverse senza adeguamento del modello. Somme vuote valgono zero. Una tripla assente vale zero dopo una lettura riuscita. Si contano tutti gli hold non scaduti: incoerenze impediscono l'operazione, senza ignorare record per liberare artificialmente risorse.

Prenotare non modifica `cobalt_shards`, `rift_cores`, `scraps`, `owned_replica` o `tradable_replica`. Il completamento usa l’operazione dedicata di regolamento, consuma i propri hold e preserva quelli altrui, senza sottrarre due volte la propria riserva o finanziare l'uscita con i beni attesi in entrata.

## Stati, transizioni e scadenza

| Evento | Stato e flag | Hold |
| --- | --- | --- |
| Pubblicazione | `PUBLISHED`, nessuna trattativa | Nessuno |
| Avvio originale | `PENDING`, versione 1, A vero | Solo A |
| Prima controproposta | `PENDING`, versione 2, entrambi falsi | Nessuno |
| Invio privato | `PENDING`, versione 1, A vero | Solo A |
| Modifica | Versione incrementata, entrambi falsi | Tutti rilasciati |
| Accettazione | Versione attesa, relativo flag vero | Esatto lato accettato |
| Rifiuto pubblico valido | `PUBLISHED`, trattativa eliminata | Tutti rilasciati |
| Rifiuto privato valido | `CANCELLED` | Tutti rilasciati |
| Annullamento del pubblicatore | `CANCELLED`, o `EXPIRED` se scaduto | Tutti rilasciati |
| Scadenza | `EXPIRED` | Non contano già al cutoff; poi eliminati |
| Completamento | `COMPLETED`, trattativa eliminata | Consumati con trasferimenti e storico |
| Invalidazione forzata del catalogo | Fuori dalla prima versione F06 | Estensione futura; nessuna conversione automatica nel perimetro corrente |

Il cutoff viene letto dopo i lock; serve `expires_at > cutoff`, mentre l'uguaglianza è già scadenza. Il worker non è l'autorità della scadenza e non riapre stati terminali. Il default a due giorni non impedisce da solo scritture applicative errate.

## Infrastruttura lock e validazioni del 2026-11-30

Implementazione su `feature/trades`, senza nuove migrazioni o rotte HTTP:

- [TransactionLocks](../../springboot_app/app/src/main/java/webapp/locking/TransactionLocks.java) richiede una transazione: guard condiviso/esclusivo con `pg_try_advisory_xact_lock[_shared](1806, 0)`, utenti ordinati, poi mazzi, annunci, trattative, inventari, collezioni e hold con `NOWAIT`. Gli insiemi vengono ordinati prima dei lock; le righe utente proteggono anche risorse assenti. `requireParticipants` rifiuta un insieme riletto incompleto con `503`, senza acquisire altri utenti; `cutoff` usa `clock_timestamp()` dopo i lock. I futuri servizi F06 devono chiamare questi passaggi nell’ordine canonico in `READ COMMITTED`; il componente non implementa discovery, autorizzazioni o transizioni.
- Il guard condiviso è adottato da letture F04, letture/validazione F05, acquisto e apertura F03, snapshot F07, addebito ordinario, scritture amicizie F13 e cancellazione account F01. Scritture carte F10 e CRUD pacchetti prendono il guard esclusivo. I rimborsi bloccano gli utenti dei possessori e poi gli inventari; la definizione è protetta dal guard esclusivo. In questa fase infrastrutturale il cleanup F06 e il rifiuto dei riferimenti aperti al cambio catalogo restavano da implementare.
- F03 apertura conserva il primo tentativo sul possesso dopo il guard catalogo non attendente: un possesso occupato restituisce ancora `409 OPENING_IN_PROGRESS`. Tutti i lock successivi sono non attendenti; il guard utente diventa esclusivo e protegge gli incrementi della collezione dagli altri scrittori. Aperture di tipi diversi sullo stesso utente possono ora ricevere `503`, senza perdere copie. Un’amministrazione concorrente al guard condiviso riceve `503`; non attende il commit.
- F07 conserva namespace/sessione del guard battaglia, deadline già esistente e snapshot `REPEATABLE READ`. Solo la preparazione breve prende il guard catalogo e i lock righe non attendenti. Non si sottraggono gli hold dal possesso usato per giocare; nessun lock catalogo/utente/mazzo copre la chiamata remota.
- [ReservationReader](../../springboot_app/app/src/main/java/webapp/economy/ReservationReader.java) legge un solo cutoff per entrambe le risorse e verifica per il proprietario partecipanti, stato, versione, flag, scadenza, forma delle offerte e corrispondenza esatta degli hold. Rifiuta righe mancanti/extra, owner estranei, offerte duplicate, quantità/importi fuori dominio, somme non rappresentabili e scadenze divergenti, anche quando il solo hold dichiara una scadenza anticipata. Un lato accettato vuoto richiede zero righe. Gli hold interamente scaduti non contano; uguaglianza al cutoff significa scadenza. L’assenza di tutte e quattro le tabelle di prenotazione/negoziazione/annuncio restituisce zero; storage parziale restituisce `503` e SQL malformato non diventa disponibilità libera. Nessuna cache della presenza dello storage.
- [ReservationValidationService](../../springboot_app/app/src/main/java/webapp/economy/ReservationValidationService.java) richiede catalogo e lock utenti/risorse già acquisiti. Verifica copertura del saldo e di ogni variante, compresa una riga collezione assente, e restituisce disponibilità netta immutabile. `requireAvailable` verifica una nuova uscita rispetto a tale disponibilità e ai limiti monetari/carte; il chiamante resta responsabile del catalogo attivo, dell’autorizzazione e della proposta senza duplicati. `requireCovered` permette ai futuri scrittori di rifiutare riduzioni sotto gli hold. Nessun metodo scrive hold, consensi o contatori.
- `DebitService` rimane spesa ordinaria: protegge saldo e hold, non consuma prenotazioni e non realizza il regolamento. Il completamento usa un’operazione dedicata, senza cancellare gli hold per poi chiamare l’addebito. Il PATCH F04 della scambiabilità, disponibile dal 2026-12-07, acquisisce lo stesso lock esclusivo utente e usa la validazione prima di cambiare il contatore.

Il gestore comune restituisce Problem Details `503 TEMPORARILY_UNAVAILABLE` per fallimento advisory e conflitti PostgreSQL `55P03`, `40P01`, `40001`, senza SQL nei payload; ogni errore esce dalla transazione e ne provoca rollback. Nessun retry automatico, lock di sessione catalogo, variabile d’ambiente o timeout applicativo configurabile è aggiunto. Le normali scritture SQL mantengono i limiti del database, senza promettere un tempo massimo dell’intera richiesta.

Verifica del **2026-11-30** su JDK 21.0.11 e PostgreSQL 18.7 isolato: **513 test backend** superati con `clean verify`; dopo l’allineamento del solo errore inventario assente a `INTERNAL_ERROR`, **46 test prenotazioni** rieseguiti con successo e JAR finale ricostruito. Zero fallimenti, errori o casi saltati in entrambe le verifiche. [Comandi, copertura e limiti](../../springboot_app/app/README.md#verifica-infrastruttura-f06-del-2026-11-30). Endpoint, lifecycle, settlement, cleanup F06, restrizioni catalogo, frontend, motore separato e deploy non sono certificati da queste prove infrastrutturali.

## Transazioni, concorrenza e richieste ripetute

### Guard comuni e ordine dei lock

Configurazione minima scelta e implementata su richiesta dell’utente del **2026-11-30**: un solo guard catalogo advisory di transazione, con coppia di chiavi fissa `(1806, 0)`, comune a tutti i processi coinvolti. Usare `pg_try_advisory_xact_lock_shared(1806, 0)` per utilizzare il catalogo e `pg_try_advisory_xact_lock(1806, 0)` per modificarlo. Se il tentativo restituisce false, rollback e `503 TEMPORARILY_UNAVAILABLE`. Le righe utenti e risorse F06 usano lock espliciti `FOR UPDATE NOWAIT` negli ordini descritti sotto; indisponibilità del lock produce lo stesso errore, senza retry. Nessuna nuova variabile d’ambiente, durata configurabile o lock di sessione. Questo guard si rilascia a fine transazione ed è distinto dal namespace F07 `0x463037` riscontrato nel codice corrente. Le scritture SQL mantengono le normali garanzie e i limiti tecnici del database: non si promette una durata massima dell’intera richiesta. [Funzioni advisory PostgreSQL 18](https://www.postgresql.org/docs/18/functions-admin.html#FUNCTIONS-ADVISORY-LOCKS).

Applicare il [protocollo transazionale comune v1.1](Database/database-schema-v1.1.md#protocollo-transazionale-comune): guard catalogo, utenti per ID numerico crescente, eventuali mazzi, annunci e trattative per ID crescente, poi dettagli di inventario, collezione e hold in ordine deterministico. L’adozione dei guard è coordinata con F03/F04/F05/F07/F10, cancellazione F01 e scritture F13; la pulizia delle trattative al soft delete resta una funzionalità successiva. I flussi pacchetti con `NOWAIT` richiedono una verifica esplicita dell’ordine e una variante non bloccante del guard dove necessaria per preservare il rifiuto immediato. Lo snapshot PvE mantiene `REPEATABLE READ` e il proprio guard di battaglia; il guard catalogo viene rilasciato prima della chiamata al motore.

Le righe stabili `USERS` serializzano anche risorse ancora assenti. Usare `READ COMMITTED`, letture aggiornate dopo i lock e `clock_timestamp()` per il cutoff dopo l'attesa. Se emerge un altro partecipante da bloccare si annulla e si restituisce `503`, senza acquisizioni fuori ordine o retry automatici. Nessuna transazione resta aperta in attesa della persona.

### Accettazione e modifica atomiche

Accettare autorizza il partecipante, verifica stato, versione e scadenza, riserva il suo lato e pone il flag nello stesso commit. Un consenso già presente sulla stessa versione verifica gli hold esatti e non crea nuove righe; una mancanza di risorse annulla soltanto la richiesta corrente e preserva lo stato precedentemente committato.

Modificare richiede negoziabilità e versione attesa; valida la proposta, rilascia entrambi gli insiemi di hold, incrementa versione e azzera i flag atomicamente. Nessuna prenotazione della nuova proposta viene conservata prima dei nuovi consensi. Se la modifica fallisce, proposta, versione, flag e hold precedenti restano intatti.

### Completamento atomico

1. Verificare identità, stato, cutoff, versione, doppio consenso e hold esatti non scaduti.
2. Verificare possesso, scambiabilità, saldo e copertura delle altre prenotazioni: un ID d'arte valido non dimostra possesso.
3. Trasferire carte/token con l’[operazione dedicata di regolamento](#regolamento-delle-risorse-prenotate), secondo le [regole delle copie trasferite](#copie-trasferite-al-completamento); consumare i propri hold prima di eliminare eventuali triple a possesso finale zero e preservare quelli altrui.
4. Inserire lo storico unico per `announce_id`, impostare `COMPLETED` ed eliminare la trattativa.
5. Committare tutti gli effetti oppure annullarli. Eventuali notifiche future appartengono all’attività rinviata e potranno seguire soltanto il commit.

La cascata dalla trattativa elimina gli hold residui, ma non sostituisce i controlli. Flag, versione e storico unico per annuncio proteggono le transizioni della trattativa. Non si aggiungono deduplicazione delle richieste, retry automatici o workflow di recupero; una nuova creazione identica è una nuova operazione.

### Regolamento delle risorse prenotate

Decisione approvata dall’utente e implementata il **2026-11-30**, verificata solo sintatticamente: F06 usa un’operazione interna dedicata al regolamento delle risorse prenotate. `DebitService` resta il servizio di spesa ordinaria F03; il completamento non elimina prima gli hold per poi chiamare `debitScaglie`. Tale sequenza farebbe rilevare a `ReservationReader` un’offerta monetaria accettata e ancora attiva senza il proprio hold.

L’operazione partecipa alla stessa transazione del secondo consenso e non esegue commit autonomi. Dopo i lock dei partecipanti e delle risorse, usa un solo cutoff del database e verifica identità, account attivi, stato, scadenza, versione, doppio consenso ed esattezza degli hold di entrambi i lati. Tutti gli hold vivi devono essere coerenti; non si ignorano record anomali per liberare risorse. Gli hold dello scambio restano presenti durante questi controlli.

Prima di qualunque accredito, per ogni partecipante:

```text
thisTradeReserved = validatedOutgoingAmount
otherReserved = totalLiveReserved - thisTradeReserved
balanceAfterOutgoing = balanceBefore - validatedOutgoingAmount

require otherReserved >= 0
require balanceAfterOutgoing >= otherReserved
balanceAfter = balanceAfterOutgoing + incomingAmount
require 0 <= balanceAfter <= 2147483647
```

Si verificano anche saldo iniziale non negativo e copertura di tutti gli hold vivi. Per un’offerta monetaria zero non esiste riga hold e `thisTradeReserved` vale zero. Somme e risultati intermedi sono controllati nel dominio `long`; i saldi persistiti restano `int`. Le risorse in entrata non finanziano preventivamente le uscite di nessuna delle parti. Per ogni variante carta/arte valgono controlli analoghi su copie possedute, scambiabili e prenotate da altri scambi, oltre alle regole della sezione successiva.

Solo dopo la validazione di entrambi i partecipanti si applicano trasferimenti, consumo dei propri hold, fotografia univoca in `TRADES_COMPLETED`, stato `COMPLETED` e rimozione della trattativa. Gli hold altrui restano invariati. Nessuna chiamata alla spesa ordinaria o rilettura del lettore ordinario interviene fra consumo degli hold e rimozione della trattativa. Ogni errore, compreso un overflow o un guasto dopo una prima scrittura, annulla anche il secondo consenso e preserva lo stato precedentemente committato. Nomi delle classi e firme interne restano scelte implementative, non nuove API HTTP.

### Copie trasferite al completamento

Decisione dell’utente del **2026-11-30**, implementata con sola verifica sintattica: per ogni precisa variante carta/arte, le copie ricevute incrementano soltanto `owned_replica`. Non incrementano `tradable_replica`: su una tripla già esistente la ricezione lascia invariato quel contatore; su una tripla nuova il contatore parte da `0`. Ogni copia ceduta decrementa di una unità sia `owned_replica` sia `tradable_replica` del cedente. La regola si applica a entrambi i partecipanti e non modifica i contatori alla sola prenotazione o al rilascio degli hold.

Per ciascun partecipante e variante, considerando soltanto le quantità trasferite nello scambio completato:

```text
ownedAfter = ownedBefore - outgoingQuantity + incomingQuantity
tradableAfter = tradableBefore - outgoingQuantity
```

Le formule valgono anche quando la stessa variante compare in entrambi i lati: le copie in entrata non ripristinano la scambiabilità consumata dall’uscita. Possesso e scambiabilità iniziali di una tripla assente valgono zero dopo una lettura riuscita. Restano obbligatori disponibilità uscente verificata prima degli accrediti, copertura degli altri hold vivi, `0 <= tradableAfter <= ownedAfter` e dominio `int`. Tutti gli aggiornamenti condividono il commit del completamento; una tripla a possesso finale zero viene eliminata.

Esempio illustrativo per la stessa variante scambiata in entrambe le direzioni, senza altri hold vivi:

| Partecipante | Possesso iniziale | Scambiabilità iniziale | Uscite | Entrate | Possesso finale | Scambiabilità finale |
| --- | --- | --- | --- | --- | --- | --- |
| A | 5 | 3 | 2 | 1 | 4 | 1 |
| B | 4 | 2 | 1 | 2 | 5 | 1 |

Il possesso complessivo resta 9; le entrate non ripristinano la scambiabilità di nessuna delle parti. Se invece una variante viene ricevuta per la prima volta, due copie in entrata e nessuna uscita producono possesso 2 e scambiabilità 0.

## Operazioni esterne e invalidazione forzata

Acquisti, regali, scambi, conversioni e riduzioni di scambiabilità rispettano gli stessi guard e le somme vive. Una riduzione ordinaria che intaccherebbe hold viene rifiutata.

Decisione approvata dall’utente e implementata il **2026-11-30**: si conserva il rifiuto F10 delle modifiche o cancellazioni di carte presenti in collezioni o mazzi e lo si estende alla cancellazione o sostituzione delle arti coinvolte in annunci o trattative aperti e non scaduti. Sotto il guard catalogo esclusivo si controllano entrambe le offerte originali e correnti, anche le carte solo richieste; un riferimento aperto produce conflitto `409`, senza annullare scambi o convertire copie. I pubblici `PUBLISHED` senza trattativa sono controllati anche se non hanno hold. Il codice applicativo è `CATALOG_IN_USE_BY_TRADE`.

Un controllo sotto il guard condiviso deve impedire nuove offerte con carte o arti non più valide. Chiudere gli annunci tramite le normali operazioni autorizzate o attenderne la scadenza rimuove il solo impedimento F06; restano i vincoli su collezioni e mazzi. Non si aggiungono privilegi amministrativi per annullare annunci altrui. Lo storico completato viene conservato. La stessa politica va applicata alle eventuali future operazioni sulle espansioni, senza presumere endpoint già disponibili.

Invalidazione forzata con annullamento automatico, conversione e pulizia di collezioni/mazzi è un’estensione futura, esclusa dalla prima versione. Compensazioni, tassi, frammenti, lotti e ripresa dopo guasto restano **DA DEFINIRE** soltanto per tale estensione.

Decisione dell’utente del **2026-11-30**: una copia prenotata per uno scambio resta giocabile. Prenotare non cambia possesso o righe dei mazzi; per questo vincolo F05/F07 usano `owned_replica` senza sottrarre gli hold F06, né la scambiabilità. Il trasferimento completato cambia invece il possesso: gli effetti sui mazzi restano da concordare. Lo snapshot PvE già creato resta quello della partita in corso; non si aggiungono blocchi di durata pari alla partita per il solo fatto della prenotazione.

## Messaggi, statistiche e pulizia

Messaggistica, notifiche e FrontEnd sono rinviati su richiesta dell’utente del **2026-11-30** e non bloccano il backend F06. Nessun endpoint messaggi, canale real-time, worker di consegna o schermata viene introdotto. Le cinque tabelle F06 non contengono testo dei messaggi; un’eventuale futura integrazione dovrà correlare annuncio/trattativa e rispettare il commit. I requisiti UI già raccolti restano note per un’attività successiva.

Alla cancellazione account gli aperti vengono rimossi nella stessa transazione; nessuna aggregazione preliminare è richiesta. `TRADES_COMPLETED` resta conservata senza job di cancellazione o statistiche obbligatorie. La pulizia periodica degli scaduti non è definita da questa scelta sul soft delete: il TTL continua a essere verificato sul database e gli hold scaduti non contano anche senza worker.

Prima di eliminare un annuncio si chiudono trattative e hold. La FK `CURRENT_NEGOTIATIONS.announce_id` impedisce orfani. Lo storico concluso non dipende dall'annuncio, ma mantiene le FK utenti. Eliminare una trattativa privata non conclusa rimuove B dall'annuncio: non è garantita una consultazione storica per il destinatario né l'autorizzazione ricavabile da messaggi separati.

## Endpoint necessari

Contratto definito il **2026-11-30** su delega esplicita dell’utente per HTTP, limiti e filtri. **Tutte le quindici rotte sono implementate; le sei mutazioni e il regolamento dedicato sono stati verificati soltanto sintatticamente, senza test applicativi o compilazione completa.** Tutti i percorsi usano `/api`; richieste con body e risposte usano JSON, gli errori `application/problem+json`.

### Accesso e tipi comuni

Ogni rotta richiede Bearer JWT F01 e un account attivo con ruolo `USER` o `ADMIN`. I due ruoli hanno gli stessi permessi sulle proprie risorse; `ADMIN` non legge trattative private né gestisce annunci altrui per il solo ruolo. Le mutazioni sono autorizzate dal principal, non da ID attore nel body. Nessun token CSRF è richiesto dalle rotte Bearer F06.

Pubblici `PUBLISHED` non scaduti e carte scambiabili sono consultabili da entrambi i ruoli autenticati. Annunci pubblici `PENDING`, annunci privati e trattative sono consultabili soltanto da A/B; negli altri stati l’annuncio è consultabile dal pubblicatore finché conservato. Lo storico completato è accessibile soltanto ai suoi partecipanti. Una risorsa fuori dal perimetro di lettura restituisce `404`, senza rivelarne l’esistenza; una mutazione non autorizzata su un pubblico altrimenti visibile restituisce `403`.

| Tipo | Contratto |
| --- | --- |
| ID, quantità e conteggi | Numeri JSON interi a 32 bit; ID positivi, conteggi non negativi. Nessun ID è dedotto dall’ordine del seed. |
| Importi in Scaglie | Stringhe decimali canoniche, senza segno, zeri iniziali, frazioni o spazi; `"0"` è valido. L’offerta è compresa fra `"0"` e `"2147483647"`, coerente con il saldo `int`; persistenza di offerte e hold resta `bigint`. |
| Versione | Stringa decimale canonica fra `"1"` e `"9223372036854775807"`. `expectedOfferVersion` usa lo stesso tipo. |
| Date | Stringhe ISO 8601 UTC con suffisso `Z`; create e validate dal server. |
| `CardOffer` | `{cardId, cardArtId, quantity}`: ID positivi, quantità da 1 a 99. |
| `Offer` | `{cards: CardOffer[], scaglie: string}`; entrambi obbligatori. Array da 0 a 30 varianti, senza duplicati carta/arte. |

Le offerte vuote restano ammesse secondo gli invarianti del consenso; un lato vuoto è `{"cards":[],"scaglie":"0"}`. Ogni ID annidato deve identificare una variante attiva coerente. La disponibilità si verifica quando si prenota, non alla sola pubblicazione o controproposta. Proprietà inattese nei body vengono rifiutate con `400 INVALID_REQUEST`; il client non può inviare consensi, hold, scadenza, stato, autore o versione corrente come campi autorevoli.

Sono consentiti al massimo **20 annunci aperti non scaduti pubblicati dallo stesso utente**, contando insieme `PUBLISHED` e `PENDING`, pubblici e privati. Il controllo è sotto il lock utente; la scadenza libera il posto anche se il worker non è passato. Nessun limite al numero di risposte è introdotto oltre alla disponibilità e all’unicità della trattativa per annuncio. I limiti sono scelte tecniche documentate su delega, non regole di bilanciamento delle carte.

### Oggetti restituiti

Tutti i campi elencati sono obbligatori; `null` è ammesso soltanto dove indicato. Non vengono esposti email, saldi o dettagli degli hold altrui.

| Oggetto | Campi |
| --- | --- |
| `AnnouncementView` | `id`, `publisherId`, `createdAt`, `expiresAt`, `status`, `isPrivate`, `isNegotiable`, `originalPublisherOffer: Offer`, `originalResponderOffer: Offer`, `negotiationId: int oppure null`. Le offerte originali non cambiano. |
| `NegotiationView` | `id`, `announcementId`, `publisherId`, `responderId`, `isPrivate`, `isNegotiable`, `expiresAt`, `announcementStatus`, `offerVersion`, `publisherOffer: Offer`, `responderOffer: Offer`, `publisherAccepted`, `responderAccepted`. Non esiste un `createdAt` proprio della trattativa nel modello. |
| `CompletedTradeView` | `id`, `announcementId`, `publisherId`, `responderId`, `isPrivate`, `completedAt`, `publisherOffer: Offer`, `responderOffer: Offer`. Le offerte sono quelle definitivamente trasferite. |
| `TradeActionResult` | `announcement: AnnouncementView`, `negotiation: NegotiationView oppure null`, `trade: CompletedTradeView oppure null`. |
| `TradeAvailabilityView` | `cobaltShards`, `reservedCobaltShards`, `availableCobaltShards` come stringhe decimali non negative e `asOf` UTC; esclusivamente per il principal. |
| `TradableCardView` | `cardId`, `cardArtId`, `artCode`, `imageUrl: string oppure null`, `name`, `availableQuantity`. Solo quando `userId` è il principal si aggiungono `ownedReplica`, `tradableReplica`, `reservedQuantity`; questi tre campi sono assenti per altri utenti. |

Le liste restituiscono `{items, page, size, totalElements, totalPages}`; `items` contiene l’oggetto indicato dalla rotta, gli altri campi sono interi non negativi, salvo `size >= 1`. Lista vuota: `items: []`, `totalElements: 0`, `totalPages: 0`; pagina oltre i risultati: `200` con `items: []` e conteggi totali reali. Come F04, pagina a base zero; non si duplica il payload del catalogo F04 nelle offerte.

`status` e `announcementStatus` usano `PUBLISHED`, `PENDING`, `EXPIRED`, `COMPLETED`, `CANCELLED`. Le letture rappresentano come `EXPIRED` un annuncio aperto il cui TTL è già esaurito, anche se il worker non ha aggiornato la riga; ciò non riapre stati terminali e non rende le GET mutazioni. Le liste attive escludono gli scaduti. I dati di disponibilità sono uno stato al cutoff e non promettono risorse al successivo consenso.

### Rotte e richieste

| Metodo e percorso | Body / autorizzazione | Successo |
| --- | --- | --- |
| `POST /api/announcements` | `{isPrivate, isNegotiable, recipientId, publisherOffer, responderOffer}`. `recipientId` obbligatorio: `null` per pubblico, ID positivo per privato; privato solo verso un altro account attivo con amicizia `accepted`. | `201 TradeActionResult`; `Location: /api/announcements/{id}`. Pubblico: trattativa e trade null; privato: trattativa presente, trade null. |
| `GET /api/announcements?scope=marketplace` | `scope` obbligatorio; consultazione senza acquisizione. | `200` pagina di `AnnouncementView`, solo pubblici pubblicati non scaduti. |
| `GET /api/announcements?scope=mine` | Annunci pubblicati dal principal, pubblici/privati e stati conservati. | `200` pagina di `AnnouncementView`. Non sostituisce l’elenco dei privati ricevuti, presente nelle trattative. |
| `GET /api/announcements/{announceId}` | Visibilità secondo la sezione accesso. | `200 AnnouncementView`. |
| `POST /api/announcements/{announceId}/negotiations` | `{mode, proposal}`: `mode` è `START`, `ACCEPT` o `COUNTEROFFER`; `proposal` obbligatorio e `null` nei primi due casi, `{publisherOffer, responderOffer}` nel terzo. Solo B distinto da A, pubblico pubblicato valido; controproposta solo negoziabile. | `201 TradeActionResult`. START: versione `"1"`, A accettante, `Location` della trattativa. COUNTEROFFER: `"2"`, entrambi falsi e nessun hold, stessa Location. ACCEPT: trade completo e trattativa null, `Location: /api/trades/{id}`. |
| `GET /api/negotiations?scope=mine` | `scope=mine` obbligatorio; sole trattative attive del principal come A o B. | `200` pagina di `NegotiationView`. |
| `GET /api/negotiations/{negotiationId}` | Solo A/B finché conservata. | `200 NegotiationView`; `404` se già rimossa. |
| `PUT /api/negotiations/{negotiationId}/offers/current` | `{expectedOfferVersion, publisherOffer, responderOffer}`. Solo A/B; sostituisce l’intera proposta se negoziabile, senza cambiare partecipanti o flag di configurazione. | `200 TradeActionResult`; versione incrementata, entrambi falsi, tutti gli hold rilasciati. |
| `POST /api/negotiations/{negotiationId}/acceptances` | `{expectedOfferVersion}`. Solo A/B per il proprio consenso. | `200 TradeActionResult`; trattativa presente se manca l’altro consenso, altrimenti trade completo e trattativa null. Un consenso già presente sulla stessa versione verifica gli hold senza crearne altri. |
| `POST /api/negotiations/{negotiationId}/rejections` | `{expectedOfferVersion}`. Solo A/B, versione corrente. | `200 TradeActionResult`, trattativa e trade null; pubblico valido ripubblicato, privato valido cancellato, scaduto `EXPIRED`, hold rilasciati. |
| `POST /api/announcements/{announceId}/cancellations` | Nessun body; solo pubblicatore di annuncio aperto. | `200 TradeActionResult`, trattativa e trade null; `CANCELLED` se ancora valido, altrimenti `EXPIRED`. |
| `GET /api/trades?scope=mine` | `scope=mine` obbligatorio; solo storico completato del principal. | `200` pagina di `CompletedTradeView`. |
| `GET /api/trades/{tradeId}` | Solo uno dei due partecipanti storici ancora autenticabile. | `200 CompletedTradeView`; il soft delete dell’altro partecipante non cancella il record. |
| `GET /api/users/{userId}/tradable-cards` | Account attivo, varianti attive con `availableQuantity > 0`; nessuna sostituzione arte. | `200` pagina di `TradableCardView`. Utente inesistente/eliminato: `404`. |
| `GET /api/users/me/trade-availability` | Solo saldo del principal; tutte le riserve vive vengono validate allo stesso cutoff. | `200 TradeAvailabilityView`. Storage incoerente non produce disponibilità libera. |

Nessun CRUD pubblico degli hold o endpoint di scrittura della scambiabilità fa parte di F06. La creazione pubblica/privata richiede tutti i campi indicati e non accetta offerte parziali. Non si aggiunge un endpoint di recupero operazioni.

### Filtri, ordinamento e paginazione

Su ogni lista: `page` intero da 0, default `0`; `size` intero da 1 a 100, default `20`; `direction=asc|desc`. Interi di query nel dominio `int`; offset calcolato senza overflow. Parametri sconosciuti, ripetuti, non ammessi per la rotta o valori fuori dominio restituiscono `400 INVALID_QUERY`. I filtri si combinano con AND; parametri omessi non filtrano. La paginazione riguarda i dati correnti e non garantisce una fotografia stabile fra richieste distinte.

| Lista | Filtri consentiti | Ordinamento |
| --- | --- | --- |
| Marketplace | `publisherId`, `isNegotiable`; `offeredCardId`, `offeredCardArtId`, `requestedCardId`, `requestedCardArtId` sulle offerte originali; `offeredScaglieMin/Max`, `requestedScaglieMin/Max` come stringhe decimali nel dominio delle offerte. | `sort=createdAt\|expiresAt`; default `createdAt`, `desc`. |
| Annunci propri | Stessi filtri sulle offerte e negoziabilità; `status` singolo, `isPrivate`, senza `publisherId` altrui. | Come marketplace. |
| Trattative proprie | `role=publisher\|responder`, `counterpartyId`, `isPrivate`, `awaitingMyAcceptance=true\|false`. Quest’ultimo confronta il flag del chiamante con la versione corrente. | `sort=expiresAt\|announcementId`; default `expiresAt`, `asc`. |
| Storico proprio | `counterpartyId`, `isPrivate`, `completedFrom`, `completedTo` UTC inclusivi. | Solo `sort=completedAt`, default `desc`. |
| Carte scambiabili | `cardId`, `cardArtId`, `name`, `faction`, `rarity`, `type`, `expansion`, `artCode`. `name`: ricerca parziale senza distinzione maiuscole/minuscole, 1–100 caratteri dopo trim. Codici catalogo: confronto esatto senza distinzione maiuscole/minuscole, 1–100 caratteri. `artCode`: uno dei quattro valori canonici. | `sort=name\|cardId\|availableQuantity`; default `name`, `asc`. |

Un filtro sull’arte richiede il corrispondente filtro carta; sulla lista carte `cardArtId` richiede `cardId`. Minimo maggiore del massimo, date invertite o identificativi non positivi sono query non valide. Ogni ordinamento usa come spareggio l’ID della risorsa crescente; sulle varianti carta/arte gli ID carta e arte crescenti. I filtri delle carte nelle offerte controllano la presenza della coppia richiesta; non implicano prenotazione o disponibilità. Nessun filtro ricerca email o saldi privati.

### Esempi HTTP

ID, date, quantità e importi seguenti sono illustrativi, non dati di seed o prezzi approvati.

Pubblicazione pubblica negoziabile:

```http
POST /api/announcements
Authorization: Bearer <accessToken>
Content-Type: application/json

{
  "isPrivate": false,
  "isNegotiable": true,
  "recipientId": null,
  "publisherOffer": {
    "cards": [{"cardId": 101, "cardArtId": 201, "quantity": 2}],
    "scaglie": "0"
  },
  "responderOffer": {"cards": [], "scaglie": "300"}
}
```

Risposta `201`, `Location: /api/announcements/501`:

```json
{
  "announcement": {
    "id": 501,
    "publisherId": 11,
    "createdAt": "2026-11-30T10:00:00Z",
    "expiresAt": "2026-12-02T10:00:00Z",
    "status": "PUBLISHED",
    "isPrivate": false,
    "isNegotiable": true,
    "originalPublisherOffer": {
      "cards": [{"cardId": 101, "cardArtId": 201, "quantity": 2}],
      "scaglie": "0"
    },
    "originalResponderOffer": {"cards": [], "scaglie": "300"},
    "negotiationId": null
  },
  "negotiation": null,
  "trade": null
}
```

La prima risposta di B a `POST /api/announcements/501/negotiations` con `{"mode":"START","proposal":null}` restituisce `201 TradeActionResult`, `Location: /api/negotiations/601`, e crea la trattativa versione `"1"`, A accettante e B non accettante; `negotiation` contiene `NegotiationView`. B accetta con `POST /api/negotiations/601/acceptances`, body `{"expectedOfferVersion":"1"}`: il secondo consenso restituisce `200 TradeActionResult` con annuncio `COMPLETED`, trattativa null e trade valorizzato. In alternativa a START, la prima risposta diretta `{"mode":"ACCEPT","proposal":null}` alla stessa rotta dell’annuncio produce il completamento con `201 TradeActionResult` e `Location: /api/trades/{id}`, senza trattativa intermedia committata.

Esempio lista vuota per `GET /api/announcements?scope=marketplace&page=0&size=20`:

```json
{"items": [], "page": 0, "size": 20, "totalElements": 0, "totalPages": 0}
```

## Errori e comportamento del client

Ogni errore F06 usa `{type, title, status, detail, instance, code}`, tutti obbligatori: `type="about:blank"`, `status` numero HTTP, altri campi stringhe. `detail` è un messaggio leggibile, non un contratto da confrontare; `instance` è il percorso richiesto, senza token o dati riservati. `401` include `WWW-Authenticate: Bearer`. Il formato si applica anche ai rifiuti dei filtri di sicurezza F06, senza modificare F01/F03/F04/F13.

| HTTP | Codici e condizioni |
| --- | --- |
| `400` | `INVALID_REQUEST`: JSON malformato, tipo incompatibile o proprietà sconosciuta; `INVALID_QUERY`: query non valida; `INVALID_PATH`: ID percorso non interpretabile come intero positivo. |
| `401` | `UNAUTHORIZED`: Bearer assente, scaduto, revocato o account non più autenticabile. |
| `403` | `FORBIDDEN`: ruolo non ammesso o azione non consentita su un pubblico visibile. |
| `404` | `ANNOUNCEMENT_NOT_FOUND`, `NEGOTIATION_NOT_FOUND`, `TRADE_NOT_FOUND`, `USER_NOT_FOUND`: risorsa assente o fuori visibilità. |
| `409` | `ANNOUNCEMENT_UNAVAILABLE`: pubblico occupato o annuncio terminale; `VERSION_CONFLICT`: versione attesa superata; `NOT_NEGOTIABLE`; `FRIENDSHIP_REQUIRED`; `INSUFFICIENT_SCAGLIE`; `INSUFFICIENT_TRADABLE_COPIES`; `ANNOUNCEMENT_LIMIT_REACHED`; `CATALOG_IN_USE_BY_TRADE` per il controllo F10. |
| `410` | `ANNOUNCEMENT_EXPIRED`: avvio, modifica o consenso dopo il TTL. Nessun nuovo hold o trasferimento; rifiuto/annullamento dello scaduto seguono invece il successo `200` descritto sopra. |
| `415` | `UNSUPPORTED_MEDIA_TYPE`: body fornito con Content-Type diverso da JSON. |
| `422` | `VALIDATION_FAILED`: campi obbligatori assenti o fuori limite, combinazioni mode/proposal/recipientId incoerenti, variante duplicata o carta/arte non valida; `SELF_TRADE_NOT_ALLOWED`: pubblico proprio o privato verso sé stessi. |
| `500` | `RESERVATION_STATE_INVALID`: hold o saldi incoerenti; `INTERNAL_ERROR`: guasto, overflow o inventario obbligatorio assente. |
| `503` | `TEMPORARILY_UNAVAILABLE`: conflitto lock, timeout o insieme dei partecipanti cleanup cambiato; operazione annullata, senza retry automatico. |

Per una mutazione su risorsa visibile si controllano identità/proprietà, stato e TTL, versione se richiesta, validità dell’offerta e disponibilità; nessun errore espone dati riservati della controparte. Il controllo catalogo F10 usa il gestore condiviso dei problemi economici, con `code` e `instance`.

Esempio di conflitto:

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "The offer has changed. Refresh the negotiation before accepting it.",
  "instance": "/api/negotiations/601/acceptances",
  "code": "VERSION_CONFLICT"
}
```

Il client mostra gli errori e i valori autorevoli del server; non ricostruisce saldi o hold e non compie addebiti locali. Può aggiornare normalmente le viste tramite GET, senza trasformare ciò in un workflow di recupero. Su scelta esplicita dell’utente del **2026-11-30** sono esclusi chiavi di idempotenza, deduplicazione delle creazioni, retry automatici di client/server, endpoint di stato delle richieste e workflow di recovery dopo esiti incerti. Due pubblicazioni riuscite identiche sono due annunci distinti, entro il limite degli aperti; nessun header identifica una ripetizione. Restano necessari transazioni atomiche, controlli di versione, flag e unicità dello storico per impedire trasferimenti duplicati sulla stessa trattativa.

## Criteri di accettazione

Gli scenari dei flussi restano previsti, **non eseguiti**; le letture di F06-43 e F06-46 sono coperte dalla verifica query sotto. Gli ID locali restano stabili; gli esiti sono allineati alla v1.1.

| ID | Dato / quando | Risultato previsto |
| --- | --- | --- |
| F06-01 | Pubblicazione pubblica, poi avvio sull'originale | Nessun hold alla pubblicazione; all'avvio versione 1 e A accettante solo dopo prenotazione |
| F06-02 | Due rispondenti sullo stesso annuncio | Una sola trattativa, nessun effetto parziale per il perdente |
| F06-03 | Due trattative prenotano gli stessi beni | Esito seriale, totale riservato entro disponibilità |
| F06-04 | Arte richiesta insufficiente ma un'altra posseduta | Nessuna sostituzione; accettazione rifiutata senza hold parziali |
| F06-05 | Consenso già presente sulla stessa versione di una trattativa ancora attiva | Verifica degli hold esatti senza crearne altri; controllo dello stato, senza retry automatici o deduplicazione delle richieste |
| F06-06 | Modifica e consenso concorrenti | Versione precedente rifiutata o invalidata; modifica rilascia tutto e azzera i flag |
| F06-07 | Risorse insufficienti all'avvio originale, invio privato o accettazione | Rollback dell'operazione; nessun nuovo hold parziale; stato prima della richiesta preservato |
| F06-08 | Scadenza durante attesa dei lock, worker in ritardo | Cutoff dopo i lock; nessun consenso/completamento; hold scaduti non conteggiati |
| F06-09 | Un acquisto tenta di spendere Scaglie prenotate | Rifiuto senza intaccare gli hold vivi |
| F06-10 | Secondo consenso valido | Trasferimenti, consumo hold, storico e chiusura atomici |
| F06-11 | Guasto durante il completamento | Rollback di trasferimenti, hold e stato |
| F06-12 | Rifiuto, annullamento o scadenza; successiva azione su uno scambio già completato | Rilascio degli hold nei primi casi; solo il rifiuto pubblico valido ripubblica senza hold. Dopo il completamento: nessun trasferimento o ripubblicazione aggiuntivi, `404` sulla trattativa rimossa e `409 ANNOUNCEMENT_UNAVAILABLE` sull’annuncio terminale visibile |
| F06-13 | Cancellazione o sostituzione arti con riferimenti aperti non scaduti, anche soltanto richiesti | Conflitto `409`; annunci, trattative, hold e collezioni invariati; invalidazione forzata rinviata |
| F06-14 | Privato ad amico, non amico o sé stesso | Solo amico accettato e distinto; casi rifiutati senza hold |
| F06-15 | Offerta vuota accettata | Consenso nel flag, nessuna riga token/carte vuota |
| F06-16 | Ultima copia trasferita, vecchi hold scaduti | Rimozione della tripla a zero senza FK al possesso |
| F06-17 | Prima controproposta pubblica negoziabile | Versione 2, entrambi falsi e nessun hold |
| F06-18 | Prima risposta accetta direttamente | Prenotazione di entrambi e completamento nello stesso commit; fallimento lascia pubblico senza hold |
| F06-19 | Rifiuto pubblico prima/dopo scadenza | Prima: originale ripubblicato senza hold; dopo: `EXPIRED`; TTL immutato |
| F06-20 | Messaggi e FrontEnd | Attività rinviate; nessuna implementazione o verifica richiesta in questa porzione backend |
| F06-21 | Pulizia account e storico concluso | Aperti eliminati senza aggregazioni; TRADES_COMPLETED conservata senza job di cancellazione |
| F06-22 | Modifica di carte/arti/quantità/token | Tutti gli hold rilasciati al commit, versione incrementata e flag falsi |
| F06-23 | Nuova offerta valida ma risorse non disponibili | Modifica senza prenotazione; la successiva accettazione insufficiente fallisce senza effetti parziali |
| F06-24 | Lato accettato con offerta vuota, poi modifica non vuota | Flag azzerato; nessun hold fino al nuovo consenso |
| F06-25 | Rimozione dell'amicizia durante uno scambio pubblico o privato | Trattativa conservata con TTL invariato e normali transizioni; nuovi scambi privati rifiutati finché manca un'amicizia `accepted` |
| F06-26 | Soft delete del pubblicatore o di un partecipante privato | Pulizia delle operazioni aperte coinvolte e rilascio degli hold di entrambi i lati; scambi completati preservati |
| F06-27 | Soft delete del rispondente pubblico prima della scadenza | Annuncio aperto e trattativa eliminati, hold di entrambi rilasciati; nessuna ripubblicazione |
| F06-28 | Soft delete del rispondente pubblico a TTL esaurito con annuncio ancora aperto in archivio | Annuncio aperto e trattativa eliminati, hold residui rilasciati; storico concluso intatto |
| F06-29 | Soft delete con scambi completati e operazioni concorrenti | Unica transazione F01/F13/F06; storico conservato, partecipanti riletti dopo i lock, rollback e 503 se ne manca uno; nessun retry automatico |
| F06-30 | Completamento con copie cedute | Per ogni variante il cedente perde la quantità ceduta sia da `owned_replica` sia da `tradable_replica`; altri hold vivi preservati |
| F06-31 | Ricezione di una variante già posseduta | `owned_replica` aumenta della quantità ricevuta; la ricezione non incrementa `tradable_replica` |
| F06-32 | Ricezione di una variante non posseduta | Nuova tripla con possesso pari alla quantità ricevuta e `tradable_replica = 0` |
| F06-33 | Stessa variante offerta da entrambi i partecipanti | Possesso finale calcolato con entrate e uscite; scambiabilità finale diminuita delle sole uscite, senza compensazione delle entrate |
| F06-34 | Completamento con risorse sufficienti ma non spendibili ordinariamente perché prenotate dallo scambio | Regolamento dedicato riuscito, senza doppio conteggio della propria riserva; copertura degli hold altrui preservata |
| F06-35 | Hold monetario mancante o incoerente al regolamento | Operazione rifiutata senza trasferimenti, consumo parziale o nuovo consenso committato |
| F06-36 | Entrate attese sufficienti ma risorse uscenti non coperte prima degli accrediti | Rollback; nessun finanziamento delle uscite con le entrate |
| F06-37 | Guasto nel cleanup account dopo il rilascio degli hold | Rollback comune di scambi, amicizie, token e soft delete |
| F06-38 | Pubblico senza trattativa richiede una carta oggetto di cancellazione o sostituzione arti | Conflitto catalogo anche senza possesso del pubblicatore o hold |
| F06-39 | Operazione catalogo e creazione di un’offerta concorrenti | Ordine seriale sotto guard condiviso/esclusivo; nessun nuovo riferimento aperto a una variante rimossa |
| F06-40 | Copia posseduta e prenotata in F06 usata in F05/F07 | Prenotazione non sottratta dal possesso per il gioco; nessun rifiuto dovuto al solo hold |
| F06-41 | Collezione aggiorna la scambiabilità con hold vivi | Lock utente comune e riduzione rifiutata sotto il totale prenotato; integrazione assunta, non implementata da F06 |
| F06-42 | Pubblicazione oltre i 20 annunci aperti oppure offerta oltre i limiti | 409 per limite annunci, 422 per limiti offerta; nessuna scrittura parziale |
| F06-43 | Liste vuote, filtri combinati, pagina oltre i risultati o query invalida | Pagina 200 e conteggi coerenti nei primi casi; 400 INVALID_QUERY per query non valida |
| F06-44 | Due creazioni identiche riuscite | Due annunci distinti entro i limiti; nessuna deduplicazione o chiave di idempotenza |
| F06-45 | Versione o importo JSON fuori dal formato decimale canonico | 400 per tipo incompatibile, 422 per stringa fuori dominio; nessuna perdita di precisione |
| F06-46 | Consultazione o azione fuori proprietà/visibilità, anche ADMIN | 404 per risorsa non visibile, 403 per azione vietata su pubblico visibile; nessun dato riservato esposto |
| F06-47 | Lock incompatibile sul catalogo o sulla riga utente F06 | Tentativo non attendente, rollback e 503 senza retry automatico |
| F06-48 | Installazione della migrazione F06 V18 | Installazione locale e aggiornamento da V14 coperti dai test PostgreSQL; combinazioni locali compatibili verificate, set completo bloccato da due V15; nessuna versione intermedia occupata da F06 |

## Verifiche, decisioni aperte e impatto

### Cleanup account del 2026-11-30

Su richiesta dell’utente integrato il cleanup F06 in `AuthenticationService.deleteAccount`, nella stessa transazione `READ COMMITTED` di revoca sessioni, eliminazione dei token di recupero, rimozione delle amicizie e soft delete. [TradeAccountCleanup](../../springboot_app/app/src/main/java/webapp/trade/TradeAccountCleanup.java) seleziona gli annunci persistiti `PUBLISHED`/`PENDING` per pubblicatore oppure partecipante della trattativa, senza filtro sulla scadenza. Include quindi destinatari privati e rispondenti a pubblici altrui. Non modifica annunci terminali, `TRADES_COMPLETED`, saldi o collezioni.

Prima di qualsiasi lock utente, il repository F01 acquisisce il guard condiviso e scopre chiamante, destinatario e controparti. `TransactionLocks.users` li blocca in ordine crescente con `NOWAIT`; ruoli e stato del chiamante sono ricontrollati sotto i lock. Dopo l’autorizzazione, il cleanup rilegge l’insieme, blocca annunci e trattative ordinati e rilegge ancora. Ogni differenza rispetto all’insieme scoperto causa `503 TEMPORARILY_UNAVAILABLE` e rollback, anche se una controparte è scomparsa per completamento; nessun lock utente viene aggiunto fuori ordine e non si eseguono retry. Seguono inventari, collezioni e hold secondo il protocollo comune.

Si eliminano esplicitamente prenotazioni monetarie e carte di entrambe le parti, poi trattative e infine annunci coinvolti. Nessuna cascata nuova, ripubblicazione, compensazione economica o scrittura di storico. Un errore in qualunque fase annulla anche token e amicizie già modificati. Ripetere la cancellazione amministrativa conserva gli stati terminali e lo storico; l’account rimane come riferimento tramite soft delete.

Le [prove PostgreSQL dedicate](../../springboot_app/app/src/test/java/webapp/auth/TradeAccountDeletionDatabaseTests.java) esercitano eliminazione per ciascun ruolo, TTL esaurito, hold di entrambi, ordine SQL esplicito, conservazione economica e dello storico, errori intermedi e competizione con regolamento e nuova partecipazione. La suite F01 preesistente usa ora l’intera catena Flyway locale. [Comandi, esiti reali delle regressioni, collisione delle migrazioni V15 e limiti](../report/2026-11-30-cleanup-account-scambi.md). Queste prove non completano l’intera matrice delle mutazioni F06; frontend, messaggi e pulizie periodiche restano esclusi.

### Negoziazioni e regolamento del 2026-11-30

Implementate su `feature/trades` le quattro rotte rimanenti: avvio pubblico con START, ACCEPT o COUNTEROFFER, sostituzione integrale della proposta, accettazione e rifiuto. [NegotiationRequest](../../springboot_app/app/src/main/java/webapp/trade/NegotiationRequest.java) applica lo stesso parsing rigoroso della creazione: campi obbligatori, nessuna proprietà sconosciuta o coercizione, versioni `long` positive in stringhe decimali canoniche, limiti delle offerte invariati. Le nuove rotte rifiutano query; `Location` punta alla trattativa creata oppure allo storico per ACCEPT diretto. Nessun privilegio aggiuntivo per ADMIN.

[NegotiationService](../../springboot_app/app/src/main/java/webapp/trade/NegotiationService.java) usa `READ COMMITTED`, guard catalogo condiviso e lock utenti/annuncio/trattativa/risorse non attendenti in ordine canonico; rilegge i partecipanti e usa un cutoff dopo i lock. L’acquisizione pubblica aggiorna condizionalmente una sola riga valida. START produce versione 1 con hold esatti del solo pubblicatore; ACCEPT prenota entrambi e completa senza stato intermedio committato; COUNTEROFFER negoziabile produce versione 2 con entrambi falsi e senza hold. L’originale e la scadenza restano immutati. Ogni errore annulla anche acquisizione e nuovi hold.

La sostituzione negoziabile richiede la versione corrente, valida entrambe le offerte, rilascia tutti gli hold, incrementa la versione e azzera i consensi; non richiede disponibilità della nuova proposta prima del consenso. Accettare prenota soltanto il proprio lato alla versione attesa. Un consenso già presente verifica gli hold senza duplicarli. Rimozione dell’amicizia non impedisce la prosecuzione. Rifiuto valido pubblico ripubblica l’originale senza hold e senza rinnovo, privato chiude `CANCELLED`; aperto scaduto chiude `EXPIRED`. Avvio, sostituzione e consenso oltre il cutoff non producono hold o trasferimenti.

[TradeSettlementService](../../springboot_app/app/src/main/java/webapp/trade/TradeSettlementService.java) richiede la transazione del chiamante (`MANDATORY`): ricontrolla partecipanti attivi, stato, versione, doppio consenso, catalogo ed esattezza degli hold al medesimo cutoff. Con le prenotazioni ancora presenti valida le risorse di entrambi e prepara entrambi i risultati prima di qualunque scrittura economica. Sottrae dalle riserve totali soltanto quelle di questo scambio e verifica le uscite contro saldo, possesso, scambiabilità e hold altrui; nessuna entrata finanzia le uscite. Le entrate incrementano solo il possesso, le uscite riducono possesso e scambiabilità anche se la stessa variante circola nei due sensi; varianti nuove hanno scambiabilità zero. Overflow rifiutato, triple finali a zero eliminate dopo il consumo dei propri hold.

Trasferimenti, consumo delle sole prenotazioni della trattativa, fotografia `TRADES_COMPLETED` univoca per annuncio, stato `COMPLETED` e rimozione della trattativa condividono il commit del secondo consenso. Qualsiasi errore annulla anche tale consenso e tutte le scritture precedenti della richiesta. Nessuna chiamata a `DebitService` o lettura ordinaria degli hold interviene dopo il consumo. Nessuna riparazione dei mazzi, nuova restrizione commerciale, migrazione, deduplicazione, retry automatico o workflow di recovery aggiunto. Cleanup account F06, worker scaduti, messaggi, notifiche e frontend restano esclusi.

Verifica di questa attività: **parsing sintattico Java 21 superato sui otto file Java creati o modificati**, tramite `JavacTask.parse()` con `--release 21` e `-proc:none`. Nessuna compilazione completa, test locale/globale, prova HTTP/SQL, migrazione, JAR o deploy eseguito, su richiesta esplicita dell’utente. Il parsing non verifica tipi, SQL, comportamento transazionale o concorrenza; gli scenari F06 sopra restano criteri previsti e non nuove prove superate. Aggiornata senza eseguirla l’asserzione preesistente che considerava assente la sostituzione offerte. Le evidenze storiche seguenti precedono queste mutazioni.

### Creazione e annullamento annunci del 2026-11-30

Implementate `POST /api/announcements` e `POST /api/announcements/{announceId}/cancellations` su `feature/trades`, con `TradeActionResult` canonico, `Location` alla creazione, Bearer USER/ADMIN e nessun privilegio amministrativo sulle risorse altrui. Parsing rigoroso dei body: campi obbligatori, proprietà sconosciute, tipi JSON senza coercizione, importi decimali canonici nel dominio `int`, massimo 30 varianti distinte e quantità 1–99. L’annullamento non accetta body; le due mutazioni non accettano query.

[AnnouncementService](../../springboot_app/app/src/main/java/webapp/trade/AnnouncementService.java) usa `READ COMMITTED`, guard catalogo condiviso, utenti ordinati e lock risorse `NOWAIT`; il cutoff autorevole viene letto dopo i lock. Il limite di 20 aperti non scaduti è verificato sotto il lock del pubblicatore; la scadenza è fissata a 48 ore dal cutoff. Entrambe le offerte verificano carta attiva e coppia carta/arte esatta. La pubblicazione pubblica crea soltanto l’annuncio `PUBLISHED`, anche se le risorse offerte non sono disponibili: non crea trattative o hold.

La creazione privata richiede account distinti attivi e amicizia `accepted` riletta sotto i lock utenti. Valida la disponibilità netta del solo pubblicatore con i servizi condivisi, crea annuncio `PENDING` e trattativa versione `1`, scrive hold esatti con la stessa scadenza e infine imposta A accettante; B resta falso e senza hold. Un lato vuoto non genera righe di prenotazione. Saldi, possesso e scambiabilità non cambiano. Qualsiasi errore annulla l’intera creazione.

L’annullamento scopre i partecipanti, li blocca prima di annuncio/trattativa e verifica l’insieme riletto senza aggiungere lock fuori ordine. Solo il pubblicatore chiude un annuncio aperto; risorse non visibili restituiscono `404`, azioni altrui su risorse visibili `403`, stati terminali `409`. Elimina gli hold di entrambi i lati e la trattativa nello stesso commit del passaggio a `CANCELLED`, oppure `EXPIRED` se il TTL è esaurito. Offerte originali e scadenza restano inalterate; nessuna ripubblicazione, trasferimento o storico viene prodotto.

[TradeCatalogProtection](../../springboot_app/app/src/main/java/webapp/trade/TradeCatalogProtection.java) estende PUT/DELETE carte F10 sotto il guard esclusivo: entrambe le offerte originali e correnti di aperti non scaduti impediscono cancellazione e sostituzione arti con `409 CATALOG_IN_USE_BY_TRADE`, comprese le carte soltanto richieste nei pubblici senza hold. Restano i vincoli su collezioni e mazzi. Prima di sostituire arti vengono eliminate soltanto le loro prenotazioni carta già scadute, associate ad annunci anch’essi scaduti, acquisendo utenti e risorse in ordine: la FK non prolunga il blocco F06 oltre il TTL. Nessun hold vivo, saldo o annuncio viene invalidato; ogni errore successivo annulla anche questa pulizia.

Verifica di questa attività: **parsing sintattico Java 21 superato sugli otto file Java creati o modificati**, tramite `JavacTask.parse()` e annotation processing disabilitato. Nessuna compilazione completa, test locale/globale, prova HTTP/SQL, migrazione, JAR o deploy eseguito, su richiesta esplicita dell’utente. Aggiornata senza eseguirla l’asserzione storica che considerava assente la creazione. I risultati precedenti sotto non certificano queste scritture. In questa fase precedente avvio pubblico, modifica offerte, accettazione/rifiuto, regolamento, cleanup account F06 e frontend restavano da implementare; nessun worker, seed, retry o deduplicazione aggiunto.

### Query F06 del 2026-11-30

Su richiesta dell’utente implementate le nove GET del contratto su `feature/trades`: annunci marketplace/propri e dettaglio, trattative proprie e dettaglio, storico proprio e dettaglio, carte scambiabili e disponibilità Scaglie del principal. DTO e importi/versioni in stringhe decimali, Bearer F01 e permessi identici `USER`/`ADMIN`; risorse fuori visibilità restituiscono `404`. Nessun saldo o dettaglio delle prenotazioni altrui è serializzato. Le tre quantità private delle carte sono assenti per altri utenti; `imageUrl` resta presente anche se null.

Le letture usano una transazione read-only `REPEATABLE READ`: conteggio, pagina e validazione di tutti gli hold condividono la fotografia database; un cutoff `clock_timestamp()` governa scadenze e disponibilità. Nessuna GET scrive stato o elimina prenotazioni. Gli aperti scaduti sono rappresentati come `EXPIRED`, esclusi dal marketplace e dalle trattative attive; gli stati terminali restano invariati. Il validatore condiviso impedisce disponibilità libera in presenza di hold incoerenti. Le riserve scadute coerenti non contano anche senza worker.

Filtri cumulativi, whitelist dei parametri, ordinamenti e spareggi, paginazione a base zero e offset in `long` seguono la sezione canonica. Query non valide, sconosciute o ripetute ricevono `400 INVALID_QUERY`; identificativi di percorso non validi ricevono `400 INVALID_PATH`. Dettagli e disponibilità non accettano parametri di query. Nessuna migrazione, seed di scambi, mutazione, frontend o worker aggiunto nella fase query. In quella fase lifecycle, regolamento, cleanup account F06 e controllo catalogo restrittivo restavano da implementare. [Comando e risultati della verifica mirata](../../springboot_app/app/README.md#verifica-query-f06-del-2026-11-30).

Verifica mirata: **72 test query F06 e 36 test sicurezza superati**, zero fallimenti/errori/casi saltati, con JDK 21.0.11 e PostgreSQL 18.6 isolato. I **46 test del lettore prenotazioni** sono passati nella selezione precedente. Verificati anche snapshot read-only durante modifica concorrente, scadenze senza worker, errori Problem Details e assenza di rotte di mutazione. Suite applicativa completa non eseguita su richiesta dell’utente; nessun JAR o test frontend/motore prodotto da questa attività.

Verifica SQL del **2026-11-30**, su richiesta dell’utente: **83 test mirati superati** con JDK 21.0.11 e PostgreSQL 18.7 isolato, nessun fallimento, errore o caso saltato. Inclusi **28 casi F06** per installazione vuota, aggiornamento da V14 e conservazione dei dati/checksum, default, ID generati, vincoli, indici, cascate degli hold e storico indipendente dalla cancellazione dell’annuncio e dal soft delete. Le fixture dei servizi condivisi usano ora V18 reale. La successiva verifica completa su un database nuovo isolato supera **440 test backend** senza fallimenti, errori o casi saltati e produce il JAR con dodici migrazioni identiche ai sorgenti. Database applicativo non modificato; catena dei colleghi, servizi/endpoint e transazioni F06 restano da verificare dopo la loro implementazione. [Comandi, copertura e limiti](../../springboot_app/app/README.md#verifica-dello-schema-f06-v18-del-2026-11-30).

Revisione documentale precedente del **2026-11-30**, su approvazione dell’utente: regolamento dedicato, guard catalogo di transazione, cleanup account atomico e politica catalogo restrittiva della prima versione. Lettore prenotazioni e addebito ordinario esistono già; nessuna API, migrazione, scrittura hold, operazione di regolamento o integrazione cleanup/catalogo F06 viene implementata da questa revisione. I criteri dei flussi restano previsti, **non eseguiti**; la verifica SQL V18 è distinta e descritta sotto.

Verifica documentale della baseline del **2026-11-30**, checkout `feature/trades`: controllati link relativi e frammenti nei Markdown di `docs/` e nei riferimenti generali README/linee guida/AGENTS, senza riferimenti locali irrisolti. Le 56 voci della guida API comprendono 15 F06 `Planned`, tutte corrispondenti alle rotte di questa pagina. I quattro esempi JSON/HTTP sono sintatticamente validi; verificati TTL dell’esempio e calcoli di possesso/scambiabilità. Colonne e tipi delle cinque tabelle F06 coincidono fra questa pagina, DBML e i due diagrammi Mermaid della specifica; il file di layout contiene le cinque tabelle. Nella baseline precedente all’implementazione, confermata l’assenza di V18 fra gli undici script allora presenti. Controlli statici documentali, senza eseguire test applicativi, flussi HTTP, SQL o migrazioni; le evidenze implementative F03 precedenti restano distinte.

Gli importi monetari rappresentano Scaglie. Contratto HTTP, ruoli, errori, serializzazione, limiti e filtri sono definiti su delega dell’utente; carte prenotate giocabili e gestione della scambiabilità tramite collezione sono decisioni confermate. La funzione collezione è assunta come dipendenza e non ancora implementata. Retry, deduplicazione e workflow di recovery sono fuori perimetro, non decisioni bloccanti.

Restano da concordare gli effetti dei trasferimenti completati sui mazzi, il riutilizzo delle copie fra mazzi e l’eventuale pulizia periodica degli scaduti. Lock minimi, cleanup account sincrono senza ripubblicazione, storico conservato e versione F06 V18 sono definiti. Messaggi, notifiche, presentazione dello storico e FrontEnd sono rinviati. Le combinazioni compatibili disponibili localmente sono state verificate con V18; il set completo è rifiutato per due V15 concorrenti. Coordinare la collisione e verificare le versioni ancora assenti prima del deploy, secondo il [report](../report/2026-11-30-cleanup-account-scambi.md).

Regolamento delle risorse prenotate, mancato incremento della scambiabilità in entrata e consumo della scambiabilità in uscita sono implementati e verificati nei casi coinvolti dal cleanup; resta da estendere la matrice completa F06. Il confine atomico F01/F13/F06 è implementato e coperto da prove di rollback e concorrenza. Restano confermati TTL, consenso, permanenza dopo rimozione amicizia e conservazione dello storico completato. L’assenza di paginazione F13 non definisce gli elenchi F06. Invalidazione forzata e conversione sono rinviate; non bloccano la prima versione restrittiva.

## Collegamenti

- [Interfaccia scambi](../FrontEnd/scambi-mercato.md)
- [Amicizie F13](amicizie.md)
- [Cancellazione account F01](accesso-utenti.md#integrazione-prevista-con-f13-e-f06)
- [Collezione](collezione-carte.md)
- [Pacchetti](acquisto-pacchetti.md)
- [Mazzi](gestione-mazzi.md)
- [Sfide e simulazione](sfide-simulazione.md)
- [Gestione amministrativa](gestione-amministrativa.md)
- [Indice BackEnd](README.md)
- [Indice e stato delle funzionalità](../README.md)
