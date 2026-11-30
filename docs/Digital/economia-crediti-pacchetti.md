# Economia delle risorse e dei pacchetti

Decisioni dell’utente del **2026-11-30**: le battaglie Ranked PvP e PvE assegnano Scaglie secondo gli esiti definiti sotto; Friendly, battaglie fallite e annullate non danno premi. Gli hold monetari F06 continuano a riservare Scaglie e non sono spendibili nell’acquisto, decisione del **2026-11-27**. [Acquisto F03 implementato](../BackEnd/acquisto-pacchetti.md#acquisto-pacchetti-contratto-http) con addebito e pacchetti chiusi atomici, senza cronologia acquisti o deduplicazione. Prezzi e seed commerciale restano da definire.

Aggiornamento F03 del **2026-11-26**, su decisione dell’utente: la cancellazione amministrativa di un pacchetto rimborsa le quantità ancora possedute in Scaglie (`cobalt_shards`) al `pack_price` corrente. Il prezzo originario non è registrato. Disabilitare l’acquisizione conserva il possesso; PUT e DELETE eliminano i progressi mercy relativi. [Contratto e limiti](../BackEnd/acquisto-pacchetti.md#catalogo-implementato-migrazione-e-api). Restano configurabili distribuzioni per rarità e disponibilità, senza nuovi prezzi commerciali o regole di apertura; gli acquisti usano Scaglie e i prezzi del seed restano in definizione.

ID: D03 · Perimetro: confermato; specifica sintetica.
Implementazione: premi Ranked/PvE collegati al ledger e all’inventario; Friendly escluso. Proiezioni e resto dell’economia non iniziati. Responsabile: DA DEFINIRE (Digital Strategist).
Fonte: traccia, risposte e chiarimenti del gruppo; le decisioni note sono riportate sotto.
Ultimo aggiornamento significativo: **2026-11-30**, confermati dall’utente la scambiabilità delle copie trasferite F06 e gli importi dei premi per vittoria, sconfitta e pareggio. Il **2026-11-27**, confermata dall’utente la corrispondenza degli hold monetari F06 con le Scaglie e l’acquisto senza cronologia o deduplicazione. Rimborso amministrativo al prezzo corrente e accredito delle carte al solo possesso confermati il 2026-11-26; percentuali artwork del 2026-11-24 e terminologia economica del 2026-11-09 invariate. Verifiche dei materiali Digital: non eseguite.

## Obiettivo e decisioni note

- Distinguere offerte composte da pacchetti e contenuto dei singoli pacchetti.
- La conversione monetaria futura va pianificata ai fini delle proiezioni economiche richieste dalla traccia.
- Definire prezzi, rarità, composizioni e proiezioni a 12/24/48 mesi.
- Gli esempi commerciali nel README non sono valori approvati.

## Risorse economiche

Terminologia confermata dall'utente il **2026-11-09**:

| Risorsa | Significato confermato |
| --- | --- |
| Scaglie | Risorsa guadagnata nel mondo di gioco |
| Nuclei Rift | Riserva premium acquistabile |
| Rotami | Residui recuperabili dai doppioni |

Le tre risorse sono concetti distinti: non vanno considerate sinonimi di un unico saldo. La definizione non stabilisce importi, tassi di conversione, risorse ammesse nei prezzi o trasferibilità fra utenti. Il recupero dai doppioni non definisce automaticamente il trattamento delle carte cancellate dal catalogo.

La [specifica dell'inventario](../BackEnd/Database/database-schema-v1.1.md#inventario-e-pacchetti) associa Scaglie a `cobalt_shards`, Nuclei Rift a `rift_cores` e Rotami a `scraps`: tre saldi interi obbligatori, inizializzati a zero. La regola di assegnazione Scaglie per le battaglie è definita qui; acquisto della riserva premium e condizioni/quantità di recupero dei Rotami restano **DA DEFINIRE**. Prezzi del negozio e importi monetari degli scambi usano Scaglie.

### Premi delle battaglie

| Modalità ed esito | Premio |
| --- | ---: |
| `RANKED_PVP` — vittoria | 35 Scaglie a ciascun vincitore |
| `RANKED_PVP` — sconfitta | 10 Scaglie a ciascun perdente |
| `RANKED_PVP` — pareggio | 10 Scaglie a ciascun partecipante |
| `PVE` — vittoria | 35 Scaglie all’utente |
| `PVE` — sconfitta o pareggio | 10 Scaglie all’utente |
| `FRIENDLY`, battaglia fallita o annullata | Nessun premio |

Non si escludono gli account `ADMIN`. Il credito incrementa `cobalt_shards` senza ridurre gli hold F06. `battle_rewards` registra i premi Ranked e PvE nella stessa transazione dell'esito persistito e dell'accredito; Friendly, errori e timeout non premiano. [Contratto tecnico e stato dell’integrazione](../BackEnd/sfide-simulazione.md#nucleo-premi-f07).

## Probabilità degli artwork

Distribuzione iniziale approvata dall’utente il **2026-11-24**: Standard Art **81%**, Extended Art **10%**, Full Art **7,5%**, Alternate Art **1,5%**; totale **100%**. Showcase è escluso e il suo precedente 1% passa a Standard. Si tratta di una scelta di bilanciamento del progetto, ispirata ai riferimenti pubblicati sui giochi di carte, non della distribuzione ufficiale di un prodotto esistente. I [tipi editoriali D01](lore-identita-carte.md#tipi-di-artwork) non includono livelli di effetti speciali.

Le percentuali valgono per una singola estrazione del tipo di artwork; non fissano numero o posizione degli slot in un pacchetto e non sono le probabilità delle rarità delle carte. La configurazione è associata direttamente al pacchetto secondo [F03](../BackEnd/acquisto-pacchetti.md#tipi-e-probabilità-degli-artwork). Estrazione indipendente per slot e fallback Standard se la variante manca sono approvati; apertura backend implementata il 2026-11-27.

## Copie ottenute dalle aperture

Decisione dell’utente del **2026-11-26**: le carte estratte incrementano solo il possesso, senza aumentare le copie scambiabili. Per una variante già posseduta il contatore scambiabile resta invariato; per una variante nuova parte da zero. La regola vale anche per doppioni e non introduce conversioni in Rotami o nuove regole per rendere scambiabili le copie. [Contratto tecnico F03](../BackEnd/acquisto-pacchetti.md#Inventario%20e%20apertura%20differita%3A%20contratto%20HTTP), implementato nel backend il 2026-11-27.

## Copie trasferite negli scambi

Decisione dell’utente del **2026-11-30**: le copie ricevute aumentano solo il possesso, senza aumentare la scambiabilità; per una nuova variante ricevuta il contatore scambiabile parte da zero. Le copie cedute riducono sia il possesso sia la scambiabilità del cedente della quantità trasferita. La regola vale per entrambe le parti e per la precisa variante carta/arte; ricevere la stessa variante non ripristina la scambiabilità consumata dalle uscite. [Contratto e criteri F06](../BackEnd/scambi-mercato.md#copie-trasferite-al-completamento). Regola implementata nel regolamento dedicato F06 del 2026-11-30, con sola verifica sintattica Java e senza test applicativi. Su ulteriore decisione dell’utente del **2026-11-30**, la collezione modifica il numero di copie scambiabili ed è assunta come dipendenza disponibile per F06; la funzione manca nel codice corrente e non viene implementata da questa attività. Le copie prenotate restano giocabili.

## Garanzia mercy all'apertura

Il sistema mercy segue le aperture riuscite del pacchetto corrispondente. Per ogni utente e pacchetto abilitato il contatore parte dalla soglia configurata e scende verso zero; l'apertura che raggiunge zero garantisce una carta della rarità minima richiesta o superiore. Ogni pesca qualificante, anche naturale prima dello zero, ripristina la soglia. I progressi di pacchetti diversi restano separati.

Con soglia dieci e rarità minima epica, la decima apertura senza una precedente epica o superiore è garantita; una pesca qualificante precedente fa ripartire il conto da dieci. È un esempio di configurazione, non una soglia o un ID di rarità fissati per tutti i pacchetti. Soglia e rarità nullable sono configurate nel pacchetto; mercy richiede entrambe. Alla scadenza senza pesca naturale qualificante, l’ultimo slot è sostituito con la rarità esatta configurata. Il [contratto tecnico F03](../BackEnd/acquisto-pacchetti.md#mercy-sulle-aperture) descrive progressi e apertura atomica.

## Da definire

- Acquisto dei Nuclei Rift e recupero dei Rotami dai doppioni.
- Acquisti F03 in Scaglie confermati; conversioni e trasferibilità restano da definire. Nessuna equivalenza fra risorse.
- Offerte di pacchetti, prezzi, quantità per rarità e ipotesi economiche. Nessun limite commerciale di possesso; i limiti tecnici seguono F03.
- Costi e sostenibilità coerenti con gli obiettivi della traccia.
- Valori iniziali di soglia e rarità per ciascun pacchetto. Sostituzione dell’ultimo slot e cancellazione dei progressi dopo PUT sono confermate.

## Collegamenti

- [Terminologia commerciale](../../README.md#terminologia-commerciale)
- [Offerte pacchetti](../BackEnd/acquisto-pacchetti.md)
- [Schema dati preliminare](../BackEnd/Database/database-schema-v1.1.md) — proposta tecnica da coordinare con le decisioni economiche e sulla composizione.
- [Piano di lancio](comunicazione-lancio.md)
- [Indice Digital](README.md)
