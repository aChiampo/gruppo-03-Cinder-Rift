# Area BackEnd

Allineamento al **2026-11-30**: il backend in `springboot_app/app/` usa Java 21, Spring Boot 4.1.2, Spring Security, JWT locali e PostgreSQL 18. Sono implementati [F01](accesso-utenti.md), [F03](acquisto-pacchetti.md) (catalogo, CRUD, inventario, apertura e acquisto), [F04](collezione-carte.md), [F05](gestione-mazzi.md), PvE/PvP F07, storico F08, amicizie F13 e scritture carte F10. V15 registra e accredita i premi Ranked/PvE: 35 Scaglie per vittoria e 10 per sconfitta o pareggio; Friendly non assegna premi e `ADMIN` non è escluso. Lo storico include le partite PvE. Flyway applica **13 migrazioni**: V1–V8 e V11–V15. Il modello v1.1 resta parzialmente implementato; il client React PvP/storico e F03 non sono integrati.

Le note del **2026-11-27** descrivono le verifiche di ciascun branch prima dell’integrazione combinata. L’acquisto F03 riusa `DebitService` e `ReservationReader`; gli hold monetari F06 riservano Scaglie. Non sono aggiunti deduplicazione o cronologia acquisti. L’apertura è atomica, da 1 a 10 pacchetti, con filtri cumulativi, carte equiprobabili, fallback artwork Standard e mercy sull’ultimo slot. Seed commerciale rinviato.

Le pagine BackEnd ospitano i contratti tecnici canonici delle funzionalità
trasversali, concordati con le altre aree. Approfondire progressivamente permessi,
stati, payload, dati, errori, transazioni, concorrenza e verifiche secondo il
[modello](../modello-funzionalita.md). Le attività BackEnd hanno branch distinti
da quelle FrontEnd, collegati allo stesso ID funzionalità e contratto.
Stato corrente nell'[indice generale](../README.md#stato-delle-funzionalità).

Dal **2026-11-16** il [motore dimostrativo](../../springboot_app/game_engine/README.md#avvio-con-docker-compose) dispone di build Docker e salute Actuator, con H2 in memoria e menu CLI disabilitato nel container. L'[API pubblica PvE](app-battaglie-api.md) e l'orchestrazione sono presenti nei sorgenti correnti, con L2 + T2, snapshot coerenti e validatore F05 condiviso. Le API Ranked e Amichevoli PvP sono orchestrate dall'applicazione e registrano i report in V12; React avvia PvE ma non ha ancora client PvP o storico. Il token interno app→motore non è implementato; i dettagli di sicurezza e il limite sono espliciti in [F07](sfide-simulazione.md). Comportamento server ed evidenze PvE sono in [App battaglie](app-battaglie.md). [Avvio comune](../../guida-avvio.md) · [Verifica storica dello stack isolato](https://github.com/aChiampo/gruppo-03-Cinder-Rift/blob/400ceeb0a81aca58d7abd6baff355f60baf2c12c/docs/report/2026-11-16-verifica-docker-compose.md).

## Base di dati v1.1

Ultimo aggiornamento significativo: **2026-11-30**, per V15 e il ledger premi. La [specifica autonoma della base di dati v1.1](Database/database-schema-v1.1.md) è la fonte canonica di tabelle, tipi, vincoli e invarianti; [db_schema-v1.1.dbml](Database/db_schema-v1.1.dbml) ne è la rappresentazione completa in DBML. `INVENTORY` distingue Scaglie (`cobalt_shards`), Nuclei Rift (`rift_cores`) e Rotami (`scraps`), tutti interi obbligatori con default `0`. `USER_MERCY` ha PK composta e FK a utenti e pacchetti; la rarità è configurata in `packs.mercy_rarity`. Avanzamento, apertura e reset sono implementati secondo [F03](acquisto-pacchetti.md#mercy-sulle-aperture). Gli importi monetari degli scambi e delle prenotazioni rappresentano Scaglie; i premi battaglia sono definiti in V15 e gli altri premi generici restano da definire.

Gli ID generati sono `int` auto-incrementali; FK e chiavi associative ereditano gli interi. Carte e arti sono distinte anche nei mazzi, le prenotazioni appartengono alle trattative e ai consensi correnti, le missioni usano flag di riscossione booleani. Le regole/API ancora proposte restano da concordare. Le altre parti del modello completo restano distinte dalle tabelle e API effettivamente implementate; verifiche e limiti F03 sono nel contratto collegato sopra.

Aggiornamento del **2026-11-30**: V3 contiene lo schema completo delle carte e V5 inserisce direttamente fazioni, energia e arti definitive. V9/V10 sono rimosse. V7/V8 gestiscono gli effetti condivisi tra creature ed equipaggiamenti; gli ID sono generati dal database e V8 associa gli effetti tramite `cards.id`. V15 crea `battle_rewards`, collegata a `battle_history` e `users` con FK cascade e vincolo univoco su partita, utente e risorsa. Il soft delete account rimuove i premi del destinatario nella transazione F01. [Schema e regole premi](Database/database-schema-v1.1.md#perimetro-sql-implementato) · [Effetti nel motore](app-battaglie.md#attivazione-e-responsabilità-degli-effetti) · [Verifica storica pre-V12](../../springboot_app/app/README.md#verifica-storica-pre-v12-della-riscrittura-del-2026-11-27).

## Funzionalità

- [Riepilogo degli endpoint](GUIDA-API-FRONTEND.md) — elenco di autenticazione, profili, mazzi, PvE/PvP, storico, rotte proposte per scambi e amicizie, con percorso e metodo HTTP, funzione, stato (`Planned`, `BE Implemented`, `FE Implemented`), autenticazione, codici HTTP, ruoli e riferimenti canonici.
- [F01 — Accesso utenti](accesso-utenti.md)
- [F01 — Invio mail con template Thymeleaf](invio-mail.md) — dipendenza documentata; implementazione rinviata.
- [F03 — Offerte e acquisto di pacchetti](acquisto-pacchetti.md) — catalogo, CRUD, [inventario e apertura differita](acquisto-pacchetti.md#Inventario%20e%20apertura%20differita%3A%20contratto%20HTTP) implementati: massimo dieci, lock non attendente, lotto atomico, validazione condivisa, estrazione e risposta diretta dopo commit. Acquisto atomico disponibile con servizi condivisi, nessun seed dei pacchetti; configurazione artwork inizializzata.
- [F04 — Catalogo e collezione delle carte](collezione-carte.md) — letture separate nei package `card` e `collection`.
- [F05 — Gestione e validazione dei mazzi](gestione-mazzi.md)
- [F06 — Scambi e marketplace](scambi-mercato.md)
- [F07 — Sfide e simulazione PvE/PvP](sfide-simulazione.md) — backend Ranked/PvE/Friendly disponibile; premi e crediti integrati solo per Ranked/PvE.
- [F07 — Battaglie PvE nel backend applicativo](app-battaglie.md) — orchestrazione implementata con L2 + T2, budget 8/9/10 secondi e rilascio del guard al termine HTTP.
- [F07 — Endpoint e payload PvE per il FrontEnd](app-battaglie-api.md) — riferimento canonico del contratto pubblico implementato e usato da React.
- [F08 — Storico delle partite](storico-partite.md) — V12/API storico Ranked/Friendly/PvE, premi opzionali nell'elemento e ledger V15.
- [F10 — Gestione amministrativa](gestione-amministrativa.md)
- [F13 — Amicizie; dipendenza di F06](amicizie.md) — backend, migrazione V11 e cleanup amicizie F01 implementati il **2026-11-22** nella copia di lavoro. Frontend e F06 esclusi; [report e verifiche](../report/2026-11-22-implementazione-amicizie.md).

Aggiornamento F13/F01 del **2026-11-22**: il cleanup delle amicizie usa la stessa transazione della [cancellazione account](accesso-utenti.md#integrazione-prevista-con-f13-e-f06). Il [cleanup scambi F06](scambi-mercato.md#amicizie-e-cancellazione-degli-account) resta da implementare.

## Collegamenti

- [Applicazione backend e dipendenze](../../springboot_app/app/README.md)
- [Indice generale e stato delle funzionalità](../README.md)
- [Area Digital](../Digital/README.md)
- [Area FrontEnd](../FrontEnd/README.md)
- [Modello di documentazione](../modello-funzionalita.md)
- [Linee guida](../../Linee-Guida-e-Regole.md)
- [README del progetto](../../README.md)
