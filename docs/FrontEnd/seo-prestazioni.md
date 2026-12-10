# SEO e prestazioni

ID: F12 · Perimetro: confermato; specifica sintetica.
Implementazione: base tecnica parziale; attività SEO e misurazione delle prestazioni da completare. Responsabile: DA DEFINIRE (Web Developer).
Fonte: traccia, risposte e chiarimenti del gruppo; le decisioni note sono riportate sotto.
Ultimo aggiornamento significativo: **2026-12-10**, allineamento documentale agli asset e ai metadati presenti nei sorgenti.

## Obiettivo e decisioni note

- Collaborazione con Digital per contenuti e SEO.
- La traccia richiede SEO on-page e tecnica, ottimizzazione del caricamento e verifiche Lighthouse/PageSpeed.
- Mantenere metadati, immagini, indicizzazione, robots.txt e sitemap.xml coerenti con le pagine pubbliche effettive.

## Base presente e verifiche

`index.html` dichiara lingua italiana, viewport, favicon, titolo, descrizione e metadati Open Graph; precarica l’immagine principale. `App.jsx` aggiorna il titolo per la pagina hash corrente. Le immagini delle carte usano caricamento differito e Vite produce gli asset di distribuzione. Sono presenti [robots.txt](../../cinder-rift/public/robots.txt) e [sitemap.xml](../../cinder-rift/public/sitemap.xml): la sitemap include la landing pubblica, mentre le sezioni informative sono ancore della stessa pagina e le aree autenticate sono escluse. `robots.txt` consente la landing, esclude `/api/` e indica la sitemap; non sostituisce l’autenticazione.

Il **2026-12-10** sono stati ispezionati gli asset e i metadati locali. Gli URL pubblici nei due file restano provvisori e vanno aggiornati insieme quando viene confermato il dominio. Nessuna verifica di indicizzazione, distribuzione live, Lighthouse/PageSpeed o prestazioni browser è stata eseguita in questa revisione. La [build del 2026-11-23](../report/2026-11-23-allineamento-documentazione.md) resta un’evidenza storica e non misura le prestazioni.

## Da definire

- Dominio pubblico definitivo, obiettivi misurabili, audit Lighthouse/PageSpeed e verifica dell’indicizzazione della landing.

## Collegamenti

- [Comunicazione](../Digital/comunicazione-lancio.md)
- [Pagine informative](pagine-informative.md)
- [Responsive](accessibilita-responsive.md)
- [Indice FrontEnd](README.md)
