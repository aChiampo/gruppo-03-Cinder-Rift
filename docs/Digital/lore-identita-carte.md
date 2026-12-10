# Lore, identità e carte

ID: D01 · Perimetro: confermato; specifica in approfondimento.
Implementazione: illustrazioni dimostrative CR01 disponibili; lore e contenuti definitivi in approfondimento. Responsabile: DA DEFINIRE (Digital Strategist).
Fonte: traccia, risposte e chiarimenti del gruppo; le decisioni note sono riportate sotto.
Fonte dell'approfondimento: regolamento Versione 2.1, proposta per il prototipo e le prove di bilanciamento; integrazione documentale approvata, regole definitive da confermare.
Ultimo aggiornamento significativo: **2026-12-10**, contenuti narrativi della campagna e sesta battaglia contro THE COBALT SOVEREIGN, su richiesta dell'utente. Validazione dei contenuti definitivi: non eseguita.


## Obiettivo e decisioni note

- Definire nome, ambientazione, identità visiva e contenuti delle carte.
- Le carte non saranno interamente generate con intelligenza artificiale: è previsto anche contributo umano.

## Riferimenti alla proposta di regolamento

- La Versione 2.1 propone le [caratteristiche delle creature](regolamento-base.md#5-caratteristiche-delle-creature), le [fazioni e i loro vantaggi](regolamento-base.md#6-fazioni) e il comportamento degli [equipaggiamenti](regolamento-base.md#7-equipaggiamenti).
- Nomi e relazioni di gioco restano nel regolamento senza copie concorrenti. La proposta non definisce automaticamente lore, identità visiva o asset finali.
- Statistiche, punti potenza ed effetti precisi delle carte devono ancora essere definiti e bilanciati secondo gli [elementi da completare e testare](regolamento-base.md#15-elementi-da-completare-e-testare).

## Tipi di artwork

Sono confermati quattro tipi: **Standard Art**, illustrazione nel riquadro ordinario; **Extended Art**, illustrazione estesa oltre il riquadro; **Full Art**, illustrazione su gran parte o tutta la carta; **Alternate Art**, illustrazione alternativa dedicata della stessa carta. Ogni variante appartiene a un solo tipo; per esempio una composizione alternativa a tutta carta viene classificata come Alternate Art. Showcase è escluso. Per il momento non si progettano effetti speciali, foil, olografie o livelli sovrapposti dedicati agli effetti. Asset e layout definitivi restano da realizzare.

Le [probabilità approvate in D03](economia-crediti-pacchetti.md#probabilità-degli-artwork) e il [contratto tecnico F03](../BackEnd/acquisto-pacchetti.md#tipi-e-probabilità-degli-artwork) mantengono distinti tipo di artwork e rarità di gioco.

## Illustrazioni dimostrative disponibili

Aggiornamento del **2026-11-22**, su richiesta dell'utente: le illustrazioni centrali delle 30 carte CR01 fornite nella cartella locale `Carte/` sono ritagliate e pubblicate nel frontend come WebP lossless. I nomi stampati corrispondono al seed V5; Dal 2026-11-27 V5 crea direttamente le arti `STANDARD` con gli URL degli asset, usando gli ID generati delle carte. Il retro comune è escluso. Si tratta di materiali del set dimostrativo: l'estrazione non certifica approvazione definitiva dei contenuti, bilanciamento o licenze. [Asset e associazioni F04](../BackEnd/collezione-carte.md#immagini-del-set-cr01) · [Verifiche dei ritagli](../FrontEnd/collezione-carte.md#immagini-del-set-cr01).

## Campagna THE COBALT SOVEREIGN

Aggiornamento F07 del **2026-12-10**, su richiesta dell'utente e con CAMPAGNA.pdf come riferimento narrativo: introduzione sull'Atomic Eclipse, sul Cobalt-137 e sulla rete dei cinque nuclei; missioni THE EXECUTOR (Il Basso), THE BEHEMOTH (Il Pozzo), THE PROPHET (Il Pozzo), THE WARDEN (Pier 9) e THE ARCHON (Pier 9). Per ciascuno stage il client presenta la lore del miniboss; il testo separato «Missione» è stato rimosso su successiva richiesta dell'utente.

La richiesta dell'utente prevale sul finale proposto nel PDF: THE COBALT SOVEREIGN è affrontabile direttamente in una sesta battaglia al centro di accumulo, con un mazzo più potente dei cinque miniboss. Il PDF prevedeva invece una conclusione senza sesta battaglia. Questa attività non introduce sblocco progressivo o assegnazione della carta leggendaria proposta dal documento. Le ricompense restano quelle PvE correnti. [Comportamento client](../FrontEnd/sfide-simulazione.md#integrazione-pve-implementata) · [Stage e configurazione del motore](../BackEnd/app-battaglie.md#api-interna-del-motore-implementata).

## Da definire

- Lore, logo, tono e asset definitivi; conferma delle fazioni proposte e relativo sviluppo narrativo e visivo.
- Ripartizione del lavoro umano/AI e fonti/licenze degli asset.

## Collegamenti

- [Regolamento](regolamento-base.md)
- [Analisi pubblico](analisi-pubblico-competitor.md)
- [Backoffice](../BackEnd/gestione-amministrativa.md)
- [Accessibilità](../FrontEnd/accessibilita-responsive.md)
- [Indice Digital](README.md)
