# Negozio delle offerte di pacchetti

Aggiornamento accessi del **2026-12-09**: Negozio, pacchetti posseduti, acquisto, apertura e saldo sono disponibili anche agli amministratori secondo il [contratto F03](../BackEnd/acquisto-pacchetti.md#autorizzazioni-e-percorsi). Il caricamento iniziale dell'inventario non impedisce più ad `ADMIN` di raggiungere la sezione Scambi.

Aggiornamento interfaccia del **2026-12-07**: il Negozio React usa le API F03 per pacchetti, inventario, acquisto e apertura. Le carte estratte restano nascoste dietro il simbolo Cinder-Rift finché non vengono rivelate; il fronte mostra immagine, nome e rarità restituiti dall’API. Il [contratto canonico F03](../BackEnd/acquisto-pacchetti.md) resta l’autorità per contenuti e risultati.

Aggiornamento acquisto del **2026-11-27**: backend disponibile secondo il [contratto canonico di acquisto](../BackEnd/acquisto-pacchetti.md#acquisto-pacchetti-contratto-http). Dopo successo usare possesso e saldi restituiti; distinguere saldo totale, prenotato e disponibile. Non applicare il limite di dieci dell’apertura alla quantità acquistata. Disabilitare invii durante la richiesta; dopo timeout non reinviare automaticamente, poiché non esistono deduplicazione, cronologia o recupero della singola richiesta. Il server applica il prezzo corrente sotto lock. Nessun componente React modificato; le note sotto descrivono lo stato precedente del backend.

Aggiornamento del **2026-11-26**: seguire il [contratto F03 aggiornato](../BackEnd/acquisto-pacchetti.md#catalogo-implementato-migrazione-e-api). Il catalogo restituisce un array completo senza paginazione; USER vede solo pacchetti acquisibili e ADMIN tutti. Disabilitare l’acquisizione conserva il possesso. Dopo PUT amministrativo rileggere i dati del pacchetto; dopo DELETE riallineare inventario e saldo, secondo il rimborso e la pulizia mercy definiti dal backend. Slot e probabilità restano dati autorevoli; le probabilità non vanno stimate dalle anteprime. Interfaccia e flusso di acquisto frontend non implementati in questa attività.

ID: F03 · Perimetro: confermato; specifica sintetica.
Implementazione: negozio, acquisto, pacchetti posseduti e apertura integrati in React.
Fonte: traccia, risposte e chiarimenti del gruppo; le decisioni note sono riportate sotto.
Ultimo aggiornamento significativo: **2026-12-07**, fronte e retro delle carte ottenute aggiornati; test API/browser non eseguiti. Il [contratto canonico F03](../BackEnd/acquisto-pacchetti.md) definisce i payload e i vincoli server.

Stato backend del **2026-11-27**: disponibili [catalogo e CRUD amministrativo F03](../BackEnd/acquisto-pacchetti.md#catalogo-implementato-migrazione-e-api), inventario, apertura e [acquisto atomico](../BackEnd/acquisto-pacchetti.md#acquisto-pacchetti-contratto-http), senza seed dei pacchetti. Il client deve seguire il contratto canonico; negozio, acquisto e apertura React restano da realizzare.

## Obiettivo e decisioni note

- Mostrare offerte ciascuna relativa a un solo pacchetto, secondo il contratto canonico F03; il pagamento approvato è in Scaglie (`cobalt_shards`), secondo il contratto canonico.
- Distinguere Scaglie, Nuclei Rift e Rotami secondo la [terminologia economica confermata](../Digital/economia-crediti-pacchetti.md#risorse-economiche), usando i dati autorizzati dal backend senza accorpare le risorse in un unico saldo.
- Mostrare prezzo, risorsa richiesta e dati del singolo pacchetto usando le informazioni gestite dal backoffice. I tre saldi dell'inventario sono distinti; F03 usa Scaglie; payload di acquisto disponibile nel contratto backend.
- Collegare il risultato dell'apertura alla collezione.
- Il percorso server di acquisto, addebito, apertura e aggiornamento della collezione è descritto nel [contratto canonico F03](../BackEnd/acquisto-pacchetti.md#percorso-acquisto-addebito-estrazione-e-collezione).

## Descrizione e anteprima delle carte

- Usare `pack_price` come prezzo restituito dal backend; il pagamento approvato è in Scaglie (`cobalt_shards`).
- La descrizione è un oggetto: leggere il testo da `pack_description.pack_description` e presentare quantità e rarità secondo il [contratto dati F03](../BackEnd/acquisto-pacchetti.md#descrizione-strutturata-e-prezzo-del-pacchetto). Un client che si aspetti una stringa deve essere aggiornato.
- `example_pull` è una mappa di carte dimostrative. Iterare i valori, ad esempio con `Object.values(pack.pack_description.example_pull)`, e passarli al componente carta esistente. Ogni valore rispetta lo [schema JSON completo della carta](../BackEnd/acquisto-pacchetti.md#schema-json-completo-di-una-carta), che definisce tutti i campi, i riferimenti annidati, le varianti grafiche, le proprietà obbligatorie e i valori nullable. Il contratto completo e l’esempio sono mantenuti soltanto nella pagina BackEnd.
- Mostrare l’anteprima come esempio del contenuto, distinta dalle carte effettivamente ottenute. La consultazione non modifica possesso o collezione; le cinque carte dell’esempio non fissano la quantità di tutti i prodotti.
- Il Negozio usa la descrizione e le anteprime restituite dal catalogo; le carte ottenute all’apertura provengono invece dalla risposta diretta dell’API e non dall’anteprima.

## Presentazione degli artwork

Il client segue i [quattro tipi e la configurazione restituita da F03](../BackEnd/acquisto-pacchetti.md#tipi-e-probabilità-degli-artwork), senza stimare probabilità dagli esempi. Le varianti usano immagini e layout; non progettare né introdurre livelli di effetti speciali, foil o olografici. Showcase è escluso. `test-connessione` resta il riferimento per la futura integrazione frontend; questa modifica backend non importa né modifica quel branch.

## Inventario e apertura

Percorsi, payload, ruoli, limite e codici sono nel [contratto HTTP canonico](../BackEnd/acquisto-pacchetti.md#Inventario%20e%20apertura%20differita%3A%20contratto%20HTTP). L’integrazione React apre i pacchetti posseduti e presenta le carte ricevute direttamente dalla risposta:

- Il retro mostra il simbolo Cinder-Rift incluso in `public/img/cinder-rift-symbol.png`; ogni carta è rivelabile individualmente o con il comando “Rivela tutte”.
- Il fronte mostra l’immagine (`imageUrl`), il nome e la rarità (`rarity`) restituiti per quella carta dall’API. Le carte senza URL mantengono nome e rarità con un riquadro di fallback.
- Dopo l’apertura l’inventario viene riletto; il risultato visivo usa le carte estratte dalla risposta, senza derivarle da `example_pull`.
- Il progresso mercy, quando presente, è mostrato dal risultato restituito dal server. Nessun retry automatico, ID storici o API di recupero delle pescate.

Integrazione frontend dell’acquisto, disegno delle schermate e animazioni restano da realizzare; questa pianificazione non modifica componenti React.

## Progresso mercy per pacchetto

Il backend restituisce il progresso mercy insieme al risultato dell’apertura. Soglia e rarità sono configurazione nullable del pacchetto; `user_mercy` conserva solo il contatore.

- Per i pacchetti abilitati, l’interfaccia mostra soglia, aperture residue e rarità minima usando lo stato autorevole restituito dal backend per l'utente e quel pacchetto, secondo [F03](../BackEnd/acquisto-pacchetti.md#mercy-sulle-aperture).
- Dopo un'apertura riuscita viene mostrato il progresso finale restituito direttamente dal server. Un esito della rarità richiesta o superiore ripristina la soglia; il backend applica la garanzia quando il conto raggiunge zero e restituisce il nuovo stato dopo il commit.
- Quando mercy è disabilitato, il contatore non è attivo. L'interfaccia non ricava il progresso dal saldo o dalla quantità totale di pacchetti posseduti e non decide localmente la rarità estratta.

## Da definire

- Eventuali animazioni aggiuntive; il flusso attuale rivela le carte tramite selezione e comando “Rivela tutte”.
- Contenuti effettivi dei prodotti; nessun prezzo o nome commerciale è fissato dagli esempi.
- Verifica browser e integrazione contro un backend reale non eseguite.

## Collegamenti

- [Servizio pacchetti](../BackEnd/acquisto-pacchetti.md)
- [Economia](../Digital/economia-crediti-pacchetti.md)
- [Collezione](collezione-carte.md)
- [Backoffice](gestione-amministrativa.md)
- [Indice FrontEnd](README.md)
