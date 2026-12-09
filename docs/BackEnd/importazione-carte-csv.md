# Importazione CSV delle carte

ID: F10/F04. Ultimo aggiornamento: **2026-12-09**.
Fonte: richiesta dell'utente di importare nuove carte dal backoffice.
Questo è il contratto canonico dell'importazione; il CRUD resta descritto in
[gestione amministrativa](gestione-amministrativa.md#api-del-catalogo-implementate).

## Formato concordato per l'implementazione

Una riga rappresenta una **nuova carta**, con ID generato dal database.
CSV UTF-8 (BOM iniziale facoltativo), separatore virgola, terminatori LF o CRLF.
Le virgolette doppie racchiudono campi con virgole, virgolette o ritorni a capo;
una virgoletta interna si scrive `""`. Non sono ammessi separatori alternativi,
commenti o righe vuote intermedie. Il ritorno a capo finale è facoltativo.
Intestazione obbligatoria, esatta e nell'ordine seguente:

```csv
name,description,typeId,energyCost,power,rarityId,attack,defense,factionId,expansionId,standardImageUrl,extendedArtImageUrl,fullArtImageUrl,alternateArtImageUrl
```

| Colonne | Regola |
| --- | --- |
| `name` | Obbligatorio e non vuoto dopo trim |
| `description` | Testo facoltativo; vuoto significa `null` |
| `typeId`, `rarityId`, `factionId`, `expansionId` | ID interi positivi di riferimenti esistenti non cancellati; vuoto significa `null` |
| `energyCost`, `power`, `attack`, `defense` | Interi con segno a 32 bit, come il CRUD; vuoto significa `null` |
| `standardImageUrl` | URL facoltativo; viene sempre creata l'arte `STANDARD`, anche senza immagine |
| `extendedArtImageUrl`, `fullArtImageUrl`, `alternateArtImageUrl` | Se valorizzati creano rispettivamente `EXTENDED_ART`, `FULL_ART`, `ALTERNATE_ART`; vuoto significa variante assente |

Gli spazi esterni ai valori vengono rimossi. Gli URL sono stringhe come nel CRUD:
non vengono scaricati né caricati file immagine. Devono essere univoci nel file
e nell'intera tabella artwork, comprese le carte cancellate logicamente.
Gli ID dei riferimenti dipendono dall'ambiente: verificarli nel catalogo corrente
e nel modulo carta del backoffice. Il file non crea cataloghi di riferimento,
effetti eseguibili, flavor text, copie in collezione o mazzi.

Il [modello scaricabile](../../cinder-rift/public/templates/cards-import.csv)
contiene due carte illustrative senza riferimenti né immagini.
Non è una conversione automatica dei cataloghi editoriali presenti in `Carte/`.

## Endpoint e atomicità

`POST /api/admin/cards/import`, Bearer JWT con ruolo `ADMIN`, corpo
`multipart/form-data` con una sola parte file chiamata `file`, nome `.csv`
(estensione senza distinzione maiuscole/minuscole). Il MIME del file non è
vincolante; il server verifica i byte. Limiti: **1 MiB** (1.048.576 byte) e
**1.000 carte**, almeno una carta oltre all'intestazione.

Il servizio legge e valida l'intero file prima delle scritture; acquisisce il
guard catalogo F10 e verifica riferimenti e URL nella stessa transazione delle
creazioni. Qualsiasi errore annulla tutte le carte e le varianti del lotto.
La risposta `201` contiene `{"importedCount":2,"cardIds":[101,102]}`:
gli ID reali sono generati e ordinati come le righe del file.

Errori in formato `ProblemDetail`: `400` per file mancante/vuoto, formato,
codifica, intestazione, numero di colonne, valori o riferimenti non validi;
`409` per URL duplicati; `413` per file troppo grande; `401` senza login,
`403` per `USER`, `415` per corpo non multipart; `503` per contesa del guard.
L'errore indica il primo problema, con `record` (intestazione = 1, prima carta = 2,
anche con testi multilinea) e `field` quando disponibili. Correggere e reinviare.

Non è previsto aggiornamento, deduplicazione per nome o idempotenza: un nuovo
invio riuscito crea altre carte; URL già usati causano invece `409`.
Dopo timeout o errore di rete controllare il catalogo prima di ripetere l'invio.

## Piano in cinque commit

1. Definire questo formato e il modello CSV.
2. Implementare lettura e validazione Java, con prove dei casi limite.
3. Implementare creazione atomica e endpoint amministrativo, con prove mirate.
4. Collegare upload, modello, errori e aggiornamento catalogo nel backoffice.
5. Allineare indici, documentazione delle aree ed evidenze delle verifiche reali.

Stato iniziale: formato pianificato; implementazione e verifiche da completare
nei commit successivi. Nessun push richiesto.
