# Specifica della base di dati — v1.1

**Versione:** v1.1. **Ultimo aggiornamento documentale:** 2026-12-02. Decisioni F06 approvate dall’utente il 2026-11-30: regolamento dedicato, guard catalogo minimo non attendente, cleanup account atomico con eliminazione degli aperti senza ripubblicazione, storico conservato e messaggi/FrontEnd rinviati. Schema V18, guard catalogo, lock comuni e validazioni monetarie/carte implementati su richiesta dell’utente; lifecycle HTTP e regolamento dedicato F06 sono implementati con sola verifica sintattica; cleanup account F06 integrato nella transazione F01/F13. V15 aggiunge il ledger applicativo dei premi battaglia, esterno al modello v1.1/DBML. Ricevere carte aumenta solo il possesso; cederle riduce possesso e scambiabilità del cedente. Le regole applicative approvate restano distinte dallo schema SQL disponibile. Catalogo per ruolo, possesso conservato su PUT e rimborso in Scaglie al prezzo corrente su DELETE; pulizia mercy amministrativa, senza nuove migrazioni. V14 normalizza gli slot per rarità, estende le percentuali a decimal(7,4) e aggiunge is_acquirable. Migrazioni V13/V14 F03, CRUD, inventario, apertura, acquisto e avanzamento mercy disponibili nel backend. V5 inserisce 90 carte CR01/CR02/CR03; V16 inizializza nove prodotti acquistabili e quattro profili, con FK nullable `packs.mercy_slot_pull_type` e mercy pesato 95/5 per Frattura Instabile. Tipi di artwork e probabilità confermati: `STANDARD` 81%, `EXTENDED_ART` 10%, `FULL_ART` 7,5%, `ALTERNATE_ART` 1,5%; FK diretta `PACKS.id_artwork_pull_rates` e nessun livello di effetti speciali. Revisione F03 richiesta dall’utente: `PACKS.pack_description` diventa JSONB strutturato con anteprime nel formato del catalogo carte; aggiunto `pack_price int`. Estensione degli effetti richiesta dall’utente: schema V7/V8, attivazione all’ingresso e ordine equipaggiamenti prima delle creature. **Motore del modello:** PostgreSQL 18. Revisione F05 approvata dall’utente con aggiornamento delle migrazioni V3/V4 per energia individuale e potenza aggregata. Le verifiche correnti sono riportate nel [contratto F05](../gestione-mazzi.md#implementazione-backend-disponibile). La revisione richiesta dall’utente distingue il modello completo dalle migrazioni F01/F05 correnti e dalle responsabilità applicative già implementate. Il resto del modello deriva dall’aggiornamento del 2026-11-09, con inventario di Scaglie, Nuclei Rift e Rotami, sistema mercy, rimozione dei campi anagrafici dell’utente e durata degli scambi di due giorni.

Questo documento è la fonte canonica del modello v1.1 e dei relativi vincoli; la rappresentazione completa equivalente è [db_schema-v1.1.dbml](db_schema-v1.1.dbml). La migrazione V12 implementa inoltre le tabelle PvP `battle_history`, `pvp_matchmaking_queue` e `pvp_challenges`, che estendono lo schema applicativo e non fanno parte del modello v1.1/DBML: per struttura effettiva e vincoli fa fede [V12](../../../springboot_app/app/src/main/resources/db/migration/V12__create_pvp_and_battle_history.sql) e il [contratto F08](../storico-partite.md#persistenza-v12). Le decisioni mancanti del modello v1.1 restano **DA DEFINIRE**.

**Identificativi.** Tutti gli identificativi di entità e tutti i relativi riferimenti sono `int`. Le colonne autonome `id` e l'identificativo univoco `CARDS_ARTS.id_art` sono generati dal database con auto-incremento, rappresentato da `increment` nel DBML. Le FK, gli identificativi ereditati e le componenti delle PK associative ricevono invece gli ID dei record già esistenti, senza una sequenza propria. Questo vale anche per `CARD_EFFECTS.card_id`/`effect_id` e per l’identificativo storico `TRADES_COMPLETED.announce_id`. Le PK associative restano semplici o composte secondo i diagrammi. Un ID generato non esprime un ordine temporale affidabile e la numerazione non è necessariamente consecutiva. L'applicazione usa interi positivi nel dominio di `int`; gli ID non sostituiscono i controlli di autorizzazione.

**Nomi e date.** Tabelle in `UPPER_SNAKE_CASE`, colonne in `lower_snake_case`. Gli istanti sono `timestamptz`; connessioni e serializzazione usano UTC e la visualizzazione applica il fuso desiderato. Le date senza orario, come `EXPANSIONS.released_at`, usano `date`.

**Legenda.** `PK` è una chiave primaria, anche composta; `FK` una relazione dichiarata; `UK` l'unicità della colonna. I commenti riportano nullabilità, default e auto-incremento. `||` indica esattamente uno, `o|`/`|o` zero o uno e `o{`/`}o` zero o molti. La linea è continua se la FK appartiene alla PK dipendente, tratteggiata negli altri casi. Ogni tabella compare nello schema integrale e in una sola sezione di dettaglio; le relazioni esterne ai dettagli compaiono nello schema integrale.

**Confine delle garanzie.** PK, FK, unicità e `CHECK` sono vincoli del modello; note e protocolli descrivono il comportamento richiesto. L’implementazione corrente è parziale e va distinta dal modello completo.

Allineamento documentale F13/F01/F06 del **2026-11-18**, aggiornato su scelta dell’utente del **2026-11-30**: amicizie personali anche per `ADMIN`, cleanup account degli annunci aperti pubblici/privati con rilascio hold e conservazione dello storico completato. La precedente ripubblicazione al soft delete è sostituita dall’eliminazione di tutti gli annunci aperti coinvolti, inclusi quelli altrui con l’account come rispondente. Il normale rifiuto tra account attivi resta distinto. Il cleanup F06 è implementato nella transazione F01/F13; non introduce nuove cascate del database.

### Perimetro SQL implementato

Aggiornamento F04/F05/F07 del **2026-11-27** e consolidamento dei seed del **2026-11-30**: V3 definisce lo schema completo di `cards` e `cards_arts`, compresi `flavor_text` e `source_image`. `cards` ha 13 colonne e non contiene `code`, `transfer_and_discard` o `duration`. [V5](../../../springboot_app/app/src/main/resources/db/migration/V5__seed_initial_card_set.sql) inserisce 90 carte, 30 per ciascuna espansione CR01/CR02/CR03. Le arti `STANDARD` sono collegate agli ID generati; `INSERT ... RETURNING` collega le arti alle carte appena inserite. I valori UI non persistibili sono esclusi; V8 associa solo i comportamenti supportati dal motore; le carte equipaggiamento usano la fazione `NEUTRAL`. V9 e V10 del vecchio catalogo sono rimosse; V5/V6/V8 sono riscritte per consolidare catalogo, collezione dimostrativa ed effetti supportati. La riscrittura è destinata a database nuovi e non è un aggiornamento automatico dei database con la vecchia cronologia. [Asset e limiti](../collezione-carte.md#immagini-del-set-cr01).

Integrazione F03/F06/F07/F08 del **2026-12-02**: la catena corrente comprende **16 migrazioni**, V1–V8, V11–V16, V18 e V19. V12 crea PvP/storico, V13/V14 pacchetti e slot, V15 il ledger premi, V16 nove prodotti acquistabili con quattro profili e mercy pesato, V18 le cinque tabelle scambi, V19 il vincolo `users_ranking_points_check` (`CHECK (ranking_points >= 0)`) su `users` e le colonne `player_a_ranking_delta` / `player_b_ranking_delta` (`integer NOT NULL DEFAULT 0`) su `battle_history`. [Contratto F03](../acquisto-pacchetti.md) · [F07](../sfide-simulazione.md).

**Estensione applicativa V15 — `battle_rewards`.** La tabella non appartiene al modello v1.1/DBML. Contiene `battle_history_id` e `user_id` con FK `ON DELETE CASCADE`, `policy_code` (`RANKED_PVP` o `PVE`), `resource_type` (`COBALT_SHARDS`), `amount` intero positivo e `created_at`. L’unicità `(battle_history_id, user_id, resource_type)` impedisce più accrediti della stessa risorsa per partecipante e partita. Ranked assegna 35 Scaglie al vincitore e 10 allo sconfitto, oppure 10 a ciascuno in caso di pareggio (oltre ai delta ranking V19 su `users` e `battle_history`); PvE assegna 35 per vittoria e 10 per sconfitta o pareggio al solo utente. Friendly non assegna premi e il ruolo `ADMIN` non esclude un partecipante. L’accredito incrementa `inventory.cobalt_shards` senza modificare gli hold F06; la cancellazione logica F01 pulisce esplicitamente le righe premio del destinatario e conserva lo storico. Il totale Flyway corrente è **16 migrazioni**.


Aggiornamento F13 del **2026-11-24**: [V11](../../../springboot_app/app/src/main/resources/db/migration/V11__create_friendships.sql) crea `friendships` con PK, quattro CHECK e tre cascate FK previsti dalla v1.1, senza cambiare il modello completo. Scritture e cleanup F01 usano lock utenti ordinati. F06 esclusa; [evidenze](../../report/2026-11-22-implementazione-amicizie.md).

Aggiornamento implementativo del **2026-12-05**: la migrazione esistente V1 crea `idx_users_nickname_lower_prefix`, indice B-tree parziale per prefissi case-insensitive degli utenti non eliminati; V3 definisce `decks.name varchar(60) NOT NULL DEFAULT 'Mazzo' CHECK (btrim(name) <> '')`. Queste sono modifiche in-place richieste, non nuove migrazioni: i database con V1/V3 già registrate non possono applicarle tramite il normale upgrade Flyway senza un piano separato di riallineamento dei checksum/schema. L’estensione descrive il backend corrente e non rinomina la specifica canonica v1.1.

L'orchestrazione **PvE** F07 usa advisory lock di sessione PostgreSQL per utente e una transazione breve `REPEATABLE READ` per validazione/snapshot, conclusa prima della chiamata remota; al completamento, una successiva transazione persiste report e premio. Ranked persiste report, premi e ticket `MATCHED` nella stessa transazione. Le tabelle V12 e il ledger V15 estendono lo schema applicativo fuori dal modello v1.1. La preparazione breve PvE usa il guard catalogo comune condiviso `(1806, 0)` introdotto da F06. Le riparazioni in precedenza affidate a V9 sono incorporate nel seed V5. [F07 e F08 implementati](../sfide-simulazione.md) · [Storico e premi](../storico-partite.md) · [Evidenza storica PvE del 2026-11-20](https://github.com/aChiampo/gruppo-03-Cinder-Rift/blob/73ad701a20b4fbd3e540689e92b5569a4c1e4da0/docs/report/2026-11-20-orchestrazione-pve.md).

V7 crea `effects` e `card_effects`; V8 inizializza tre comportamenti e tredici associazioni agli equipaggiamenti CR01/CR02/CR03 usando gli ID generati delle carte; i limiti degli altri effetti sono nel [contratto F04](../collezione-carte.md). I diagrammi descrivono lo schema corrente; le prove riportate nei report precedenti alla riscrittura del 2026-11-27 restano evidenze storiche.

Aggiornamento del **2026-11-18** con `max_card_energy` e `max_round_power` nelle configurazioni dei round. V4 configura energia uguale al numero del round, potenza 14 per i cinque gruppi creature e 10 per `EQUIPMENT`, con energia 6. La [procedura scelta dall’utente](../../../springboot_app/app/README.md#aggiornamento-dei-limiti-f05-del-2026-11-18) ricrea il database tramite il reset dei volumi Docker Compose e applica V1–V6 su uno schema vuoto. V5/V6 inizializzano il set CR01 e l’utente dimostrativo.

Allineamento del **2026-11-13** ai sorgenti della copia di lavoro, su richiesta dell’utente. Le [migrazioni versionate](../../../springboot_app/app/src/main/resources/db/migration) applicano V1/V2 per autenticazione, inventario e ruoli e V3/V4 per catalogo, arti, collezione, configurazioni dei round e mazzi. V4 inizializza tipi, rarità, fazioni e round; non inserisce carte o copie possedute. A quella data pacchetti, mercy, amicizie, scambi, missioni e partite non avevano ancora migrazioni in questa applicazione. Le evidenze di quella revisione sono nel [report di verifica](https://github.com/aChiampo/gruppo-03-Cinder-Rift/blob/6208de547e9c1d6d69a9021e0d0ef1a2add9beba/docs/report/2026-11-13-revisione-stato-sviluppo.md).

**Differenza da riconciliare.** V3 dichiara `decks_cards.id_deck → decks.id ON DELETE CASCADE`, usata dalla cancellazione dei mazzi F05; il DBML v1.1 e i diagrammi non dichiarano questa cascata. Il comportamento SQL corrente è descritto nel [contratto F05](../gestione-mazzi.md#implementazione-backend-disponibile); il modello completo richiede un successivo allineamento esplicito. Il guard condiviso del catalogo e i lock comuni sono implementati il 2026-11-30 secondo il protocollo sotto; F07 mantiene lo snapshot `REPEATABLE READ`.

### Migrazione F06 V18

Schema F06 implementato il **2026-11-30**, su richiesta dell’utente: [V18__create_f06_trades_schema.sql](../../../springboot_app/app/src/main/resources/db/migration/V18__create_f06_trades_schema.sql) crea `ORIGINAL_ANNOUNCES`, `CURRENT_NEGOTIATIONS`, `TRADES_COMPLETED`, `TRADE_TOKEN_RESERVATIONS` e `TRADE_CARD_RESERVATIONS`, senza cambiare il modello canonico. Dodici script locali: V1–V8, V11, V13–V14 e V18; file precedenti preservati e versioni intermedie non occupate da F06. V18 era libera localmente. PK/FK, unicità, default, CHECK dello stato e indici sono implementati; guard comuni e validazioni di coerenza/copertura degli hold sono implementati; lifecycle HTTP e regolamento dedicato F06 sono implementati con sola verifica sintattica; cleanup account F06 resta da implementare. Integrare e verificare le migrazioni dei colleghi prima del deploy; non usare `outOfOrder` o `repair` per nascondere differenze nella cronologia. Prove soltanto su PostgreSQL isolato, senza modificare il database applicativo. [Contratto e verifiche F06](../scambi-mercato.md#migrazione-f06-v18).

### Schema integrale

```mermaid
erDiagram
    ROLES {
        int id PK "NOT NULL; auto-incremento"
        varchar code UK "NOT NULL"
    }
    PASSWORD_RESET_TOKENS {
        int id PK "NOT NULL; auto-incremento"
        int id_user FK "NOT NULL"
        varchar token_hash UK "NOT NULL"
        timestamptz expires_at "NOT NULL"
        timestamptz created_at "NOT NULL; default now()"
        timestamptz used_at "NULL ammesso"
    }
    REFRESH_TOKENS {
        int id PK "NOT NULL; auto-incremento"
        int id_user FK "NOT NULL"
        varchar token_hash UK "NOT NULL"
        timestamptz expires_at "NOT NULL"
        timestamptz created_at "NOT NULL; default now()"
        timestamptz revoked_at "NULL ammesso"
    }
    USERS {
        int id PK "NOT NULL; auto-incremento"
        varchar nickname UK "NOT NULL; massimo 50 caratteri nell'applicazione"
        varchar hash_password "NOT NULL"
        varchar email UK "NOT NULL"
        int ranking_points "NOT NULL; default 1000"
        timestamptz registration_date "NOT NULL; default now()"
        varchar url_user_icon "NULL ammesso"
        int id_role FK "NOT NULL"
        boolean is_deleted "NOT NULL; default false"
    }
    DECKS {
        int id PK "NOT NULL; auto-incremento"
        int id_user FK "NOT NULL"
        varchar name "60; NOT NULL; default 'Mazzo'; CHECK btrim(name) <> ''"
        boolean is_challengeable "NOT NULL; default false"
    }
    FACTIONS {
        int id PK "NOT NULL; auto-incremento"
        varchar code UK "NULL ammesso"
        varchar name UK "NULL ammesso"
        varchar url_faction_icon "NULL ammesso"
        boolean is_deleted "NOT NULL; default false"
    }
    CARDS {
        int id PK "NOT NULL; auto-incremento"
        varchar name "NULL ammesso"
        varchar flavor_text "NULL ammesso; V3"
        varchar description "NULL ammesso"
        int id_type FK "NULL ammesso"
        int energy_cost "NULL ammesso"
        int power "NULL ammesso"
        int id_rarity FK "NULL ammesso"
        int value_atk "NULL ammesso"
        int value_def "NULL ammesso"
        int id_faction FK "NULL ammesso"
        int id_expansion FK "NULL ammesso"
        boolean is_deleted "NOT NULL; default false"
    }
    RARITIES {
        int id PK "NOT NULL; auto-incremento"
        varchar code UK "NULL ammesso"
        varchar name UK "NULL ammesso"
        int order_index "NULL ammesso"
        boolean is_deleted "NOT NULL; default false"
    }
    EXPANSIONS {
        int id PK "NOT NULL; auto-incremento"
        varchar code UK "NULL ammesso"
        varchar name UK "NULL ammesso"
        date released_at "NULL ammesso"
        boolean is_active "NULL ammesso"
        varchar url_expansion_icon "NULL ammesso"
        boolean is_deleted "NOT NULL; default false"
    }
    CARD_TYPES {
        int id PK "NOT NULL; auto-incremento"
        varchar name UK "NULL ammesso"
        boolean is_deleted "NOT NULL; default false"
        varchar code UK "NOT NULL"
    }
    EFFECTS {
        int id PK "NOT NULL; auto-incremento"
        varchar code UK "NOT NULL; formato A-Z e cifre/underscore"
        varchar description "NOT NULL; non vuota"
    }
    NOTIFICATIONS {
        int id PK "NOT NULL; auto-incremento"
        int id_sender FK "NOT NULL"
        int id_receiver FK "NOT NULL"
        varchar message "NOT NULL"
        varchar status "NOT NULL; default 'new'"
        timestamptz created_at "NOT NULL; default now()"
    }
    CARD_EFFECTS {
        int id PK "NOT NULL; auto-incremento"
        int card_id FK "NOT NULL; ON DELETE CASCADE"
        int effect_id FK "NOT NULL"
        jsonb parameters "NOT NULL; oggetto; default {}"
        int execution_order "NOT NULL; positivo; univoco con card_id"
    }
    DECKS_CARDS {
        int id PK "NOT NULL; auto-incremento"
        int id_deck FK "NOT NULL"
        int id_card FK "NOT NULL"
        int id_card_art FK "NOT NULL"
        varchar destination FK "NOT NULL"
    }
    ROUND_CONFIGURATIONS {
        int id PK "NOT NULL; auto-incremento"
        varchar round_name UK "NOT NULL"
        int round_number "NOT NULL"
        int max_card_energy "NOT NULL"
        int max_round_power "NOT NULL"
        int max_cards "NOT NULL"
    }
    COLLECTIONS {
        int id_user PK,FK "NOT NULL"
        int id_card PK,FK "NOT NULL"
        int id_card_art PK,FK "NOT NULL"
        int owned_replica "NOT NULL"
        int tradable_replica "NOT NULL"
    }
    INVENTORY {
        int id PK "NOT NULL; auto-incremento"
        int id_user FK,UK "NOT NULL"
        int cobalt_shards "NOT NULL; default 0"
        int rift_cores "NOT NULL; default 0"
        int scraps "NOT NULL; default 0"
    }
    ARTWORK_PULL_RATES {
        int id PK "NOT NULL; auto-incremento"
        decimal standard "precisione 7, scala 4; NOT NULL; default 81.00"
        decimal extended_art "precisione 7, scala 4; NOT NULL; default 10.00"
        decimal full_art "precisione 7, scala 4; NOT NULL; default 7.50"
        decimal alternate_art "precisione 7, scala 4; NOT NULL; default 1.50"
    }
    PACKS {
        int id PK "NOT NULL; auto-incremento"
        int id_artwork_pull_rates FK "NOT NULL"
        varchar pack_name "NOT NULL"
        jsonb pack_description "NOT NULL; oggetto descrittivo con example_pull"
        int pack_price "NOT NULL; senza default"
        varchar pack_image_url "NULL ammesso"
        jsonb allowed_factions "NOT NULL"
        jsonb allowed_types "NOT NULL"
        jsonb allowed_expansions "NOT NULL"
        jsonb allowed_rarities "NOT NULL"
        int mercy_threshold "NULL ammesso"
        int mercy_rarity FK "NULL ammesso"
        boolean is_acquirable "NOT NULL; default false"
    }
    SLOT_PULL_TYPE {
        int id PK "NOT NULL; auto-incremento"
        varchar description "NOT NULL"
    }
    TYPE_PULL_RATE {
        int id_slot_pull_type PK,FK "NOT NULL"
        int id_rarity PK,FK "NOT NULL"
        decimal probability "precisione 7, scala 4; NOT NULL; 0..100"
    }
    PACK_SLOTS {
        int id_pack PK,FK "NOT NULL"
        int slot_position PK "NOT NULL; maggiore di zero"
        int id_slot_pull_type FK "NOT NULL"
    }
    USER_MERCY {
        int id_user PK,FK "NOT NULL"
        int id_pack PK,FK "NOT NULL"
        int mercy_counter "NOT NULL"
    }
    INVENTORY_PACKS {
        int id_inventory PK,FK "NOT NULL"
        int id_pack PK,FK "NOT NULL"
        int item_quantity "NOT NULL"
    }
    BATTLE_HISTORY {
        int id PK "NOT NULL; auto-incremento"
        int player1_id FK "NOT NULL"
        int player2_id FK "NOT NULL"
        int winner_id FK "NULL ammesso"
        jsonb deck_player1 "NOT NULL"
        jsonb deck_player2 "NOT NULL"
        timestamptz battle_date "NOT NULL; default now()"
        int ranking_reward "NULL ammesso"
    }
    DAILY_QUESTS {
        int id PK "NOT NULL; auto-incremento"
        varchar name "NOT NULL"
        varchar description "NULL ammesso"
        int progression_required "NOT NULL; default 1"
        boolean is_deleted "NOT NULL; default false"
    }
    WEEKLY_QUESTS {
        int id PK "NOT NULL; auto-incremento"
        varchar name "NOT NULL"
        varchar description "NULL ammesso"
        int progression_required "NOT NULL; default 1"
        boolean is_deleted "NOT NULL; default false"
    }
    DAILY_REWARDS {
        int id_quest PK,FK "NOT NULL"
        int id_user PK,FK "NOT NULL"
        int progression_missing "NOT NULL"
        boolean quest_completed "NOT NULL; default false"
        boolean reward_claimed "NOT NULL; default false"
        int reward_token_quantity "NOT NULL; default 0"
    }
    WEEKLY_REWARDS {
        int id_quest PK,FK "NOT NULL"
        int id_user PK,FK "NOT NULL"
        int progression_missing "NOT NULL"
        boolean quest_completed "NOT NULL; default false"
        boolean reward_claimed "NOT NULL; default false"
        int reward_pack_quantity "NOT NULL; default 0"
        int reward_token_quantity "NOT NULL; default 0"
    }
    FACTION_ADVANTAGES {
        int id_advantaged_faction PK,FK "NOT NULL"
        int id_disadvantaged_faction PK,FK "NOT NULL"
        int bonus_value "NOT NULL"
    }
    FRIENDSHIPS {
        int user_a_id PK,FK "NOT NULL"
        int user_b_id PK,FK "NOT NULL"
        int requested_by FK "NOT NULL"
        text status "NOT NULL"
        timestamptz created_at "NOT NULL; default now()"
        timestamptz accepted_at "NULL ammesso"
    }
    ORIGINAL_ANNOUNCES {
        int id PK "NOT NULL; auto-incremento"
        int publisher_id FK "NOT NULL"
        timestamptz created_at "NOT NULL; default now()"
        timestamptz expires_at "NOT NULL; default now() + interval '2 days'"
        varchar status "NOT NULL"
        boolean is_private "NOT NULL"
        boolean is_negotiable "NOT NULL"
        jsonb original_p_cards_offer "NOT NULL; default '[]'::jsonb"
        bigint original_p_token_offer "NOT NULL; default 0"
        jsonb original_r_cards_offer "NOT NULL; default '[]'::jsonb"
        bigint original_r_token_offer "NOT NULL; default 0"
    }
    CURRENT_NEGOTIATIONS {
        int id PK "NOT NULL; auto-incremento"
        int announce_id FK,UK "NOT NULL"
        int publisher_id FK "NOT NULL"
        int responder_id FK "NOT NULL"
        boolean is_private "NOT NULL"
        boolean is_negotiable "NOT NULL"
        jsonb current_p_cards_offer "NOT NULL; default '[]'::jsonb"
        bigint current_p_token_offer "NOT NULL; default 0"
        jsonb current_r_cards_offer "NOT NULL; default '[]'::jsonb"
        bigint current_r_token_offer "NOT NULL; default 0"
        bigint offer_version "NOT NULL; default 1"
        boolean p_acceptance "NOT NULL; default false"
        boolean r_acceptance "NOT NULL; default false"
    }
    TRADES_COMPLETED {
        int id PK "NOT NULL; auto-incremento"
        int announce_id UK "NOT NULL"
        boolean is_private "NOT NULL"
        int publisher_id FK "NOT NULL"
        int responder_id FK "NOT NULL"
        jsonb final_p_cards_offer "NOT NULL; default '[]'::jsonb"
        bigint final_p_token_offer "NOT NULL; default 0"
        jsonb final_r_cards_offer "NOT NULL; default '[]'::jsonb"
        bigint final_r_token_offer "NOT NULL; default 0"
        timestamptz created_at "NOT NULL; default now()"
        timestamptz completed_at "NOT NULL; default now()"
    }
    CARDS_ARTS {
        int id_card PK,FK "NOT NULL"
        varchar art_code PK "NOT NULL"
        int id_art UK "NOT NULL; auto-incremento"
        varchar url_card_art UK "NULL ammesso"
        varchar source_image "NULL ammesso; V3"
    }
    TRADE_TOKEN_RESERVATIONS {
        int negotiation_id PK,FK "NOT NULL"
        int id_user PK,FK "NOT NULL"
        bigint offer_version "NOT NULL"
        bigint token_amount "NOT NULL"
        timestamptz created_at "NOT NULL; default now()"
        timestamptz expires_at "NOT NULL"
    }
    TRADE_CARD_RESERVATIONS {
        int negotiation_id PK,FK "NOT NULL"
        int id_user PK,FK "NOT NULL"
        int id_card PK,FK "NOT NULL"
        int id_card_art PK,FK "NOT NULL"
        bigint offer_version "NOT NULL"
        int quantity "NOT NULL"
        timestamptz created_at "NOT NULL; default now()"
        timestamptz expires_at "NOT NULL"
    }
    ROLES ||..o{ USERS : "id_role -> id"
    USERS ||..o{ DECKS : "id_user -> id"
    FACTIONS |o..o{ CARDS : "id_faction -> id"
    RARITIES |o..o{ CARDS : "id_rarity -> id"
    CARD_TYPES |o..o{ CARDS : "id_type -> id"
    EXPANSIONS |o..o{ CARDS : "id_expansion -> id"
    CARDS ||--o{ CARD_EFFECTS : "card_id -> id; ON DELETE CASCADE"
    EFFECTS ||--o{ CARD_EFFECTS : "effect_id -> id"
    DECKS ||..o{ DECKS_CARDS : "id_deck -> id"
    CARDS ||..o{ DECKS_CARDS : "id_card -> id"
    CARDS_ARTS ||..o{ DECKS_CARDS : "id_card, id_card_art -> id_card, id_art"
    ROUND_CONFIGURATIONS ||..o{ DECKS_CARDS : "destination -> round_name"
    USERS ||--o{ COLLECTIONS : "id_user -> id"
    CARDS ||--o{ COLLECTIONS : "id_card -> id"
    USERS ||--o{ FRIENDSHIPS : "user_a_id -> id"
    USERS ||--o{ FRIENDSHIPS : "user_b_id -> id"
    USERS ||..o{ FRIENDSHIPS : "requested_by -> id"
    USERS ||..o{ PASSWORD_RESET_TOKENS : "id_user -> id"
    USERS ||..o{ REFRESH_TOKENS : "id_user -> id"
    USERS ||..o| INVENTORY : "id_user -> id"
    INVENTORY ||--o{ INVENTORY_PACKS : "id_inventory -> id"
    ARTWORK_PULL_RATES ||..o{ PACKS : "id_artwork_pull_rates -> id"
    PACKS ||--o{ PACK_SLOTS : "id_pack -> id; cascade"
    SLOT_PULL_TYPE ||..o{ PACK_SLOTS : "id_slot_pull_type -> id"
    SLOT_PULL_TYPE ||--o{ TYPE_PULL_RATE : "id_slot_pull_type -> id; cascade"
    RARITIES ||--o{ TYPE_PULL_RATE : "id_rarity -> id"
    PACKS ||--o{ INVENTORY_PACKS : "id_pack -> id"
    USERS ||--o{ USER_MERCY : "id_user -> id"
    PACKS ||--o{ USER_MERCY : "id_pack -> id"
    RARITIES |o..o{ PACKS : "mercy_rarity -> id"
    USERS ||..o{ ORIGINAL_ANNOUNCES : "publisher_id -> id"
    ORIGINAL_ANNOUNCES ||..o| CURRENT_NEGOTIATIONS : "announce_id -> id"
    USERS ||..o{ CURRENT_NEGOTIATIONS : "publisher_id -> id"
    USERS ||..o{ CURRENT_NEGOTIATIONS : "responder_id -> id"
    USERS ||..o{ TRADES_COMPLETED : "publisher_id -> id"
    USERS ||..o{ TRADES_COMPLETED : "responder_id -> id"
    USERS ||..o{ BATTLE_HISTORY : "player1_id -> id"
    USERS ||..o{ BATTLE_HISTORY : "player2_id -> id"
    USERS |o..o{ BATTLE_HISTORY : "winner_id -> id"
    FACTIONS ||--o{ FACTION_ADVANTAGES : "id_advantaged_faction -> id"
    FACTIONS ||--o{ FACTION_ADVANTAGES : "id_disadvantaged_faction -> id"
    USERS ||..o{ NOTIFICATIONS : "id_receiver -> id"
    USERS ||..o{ NOTIFICATIONS : "id_sender -> id"
    USERS ||--o{ DAILY_REWARDS : "id_user -> id"
    DAILY_QUESTS ||--o{ DAILY_REWARDS : "id_quest -> id"
    USERS ||--o{ WEEKLY_REWARDS : "id_user -> id"
    WEEKLY_QUESTS ||--o{ WEEKLY_REWARDS : "id_quest -> id"
    CARDS ||--o{ CARDS_ARTS : "id_card -> id"
    CARDS_ARTS ||--o{ COLLECTIONS : "id_card, id_card_art -> id_card, id_art"
    CURRENT_NEGOTIATIONS ||--o{ TRADE_TOKEN_RESERVATIONS : "negotiation_id -> id"
    INVENTORY ||--o{ TRADE_TOKEN_RESERVATIONS : "id_user -> id_user"
    CURRENT_NEGOTIATIONS ||--o{ TRADE_CARD_RESERVATIONS : "negotiation_id -> id"
    USERS ||--o{ TRADE_CARD_RESERVATIONS : "id_user -> id"
    CARDS_ARTS ||--o{ TRADE_CARD_RESERVATIONS : "id_card, id_card_art -> id_card, id_art"
```

Per le ricerche F13, V1 aggiunge l’indice B-tree parziale `idx_users_nickname_lower_prefix` su `LOWER(nickname) varchar_pattern_ops`, con predicato `NOT is_deleted`; l’unicità di `nickname` resta quella originaria, case-sensitive. V3 aggiunge `decks.name`; non esiste un vincolo `UNIQUE` sul nome per proprietario.

### Dettaglio struttura delle carte

```mermaid
erDiagram
    CARDS {
        int id PK "NOT NULL; auto-incremento"
        varchar name "NULL ammesso"
        varchar flavor_text "NULL ammesso; V3"
        varchar description "NULL ammesso"
        int id_type FK "NULL ammesso"
        int energy_cost "NULL ammesso"
        int power "NULL ammesso"
        int id_rarity FK "NULL ammesso"
        int value_atk "NULL ammesso"
        int value_def "NULL ammesso"
        int id_faction FK "NULL ammesso"
        int id_expansion FK "NULL ammesso"
        boolean is_deleted "NOT NULL; default false"
    }
    CARDS_ARTS {
        int id_card PK,FK "NOT NULL"
        varchar art_code PK "NOT NULL"
        int id_art UK "NOT NULL; auto-incremento"
        varchar url_card_art UK "NULL ammesso"
        varchar source_image "NULL ammesso; V3"
    }
    FACTIONS {
        int id PK "NOT NULL; auto-incremento"
        varchar code UK "NULL ammesso"
        varchar name UK "NULL ammesso"
        varchar url_faction_icon "NULL ammesso"
        boolean is_deleted "NOT NULL; default false"
    }
    RARITIES {
        int id PK "NOT NULL; auto-incremento"
        varchar code UK "NULL ammesso"
        varchar name UK "NULL ammesso"
        int order_index "NULL ammesso"
        boolean is_deleted "NOT NULL; default false"
    }
    EXPANSIONS {
        int id PK "NOT NULL; auto-incremento"
        varchar code UK "NULL ammesso"
        varchar name UK "NULL ammesso"
        date released_at "NULL ammesso"
        boolean is_active "NULL ammesso"
        varchar url_expansion_icon "NULL ammesso"
        boolean is_deleted "NOT NULL; default false"
    }
    CARD_TYPES {
        int id PK "NOT NULL; auto-incremento"
        varchar name UK "NULL ammesso"
        boolean is_deleted "NOT NULL; default false"
        varchar code UK "NOT NULL"
    }
    EFFECTS {
        int id PK "NOT NULL; auto-incremento"
        varchar code UK "NOT NULL; formato A-Z e cifre/underscore"
        varchar description "NOT NULL; non vuota"
    }
    CARD_EFFECTS {
        int id PK "NOT NULL; auto-incremento"
        int card_id FK "NOT NULL; ON DELETE CASCADE"
        int effect_id FK "NOT NULL"
        jsonb parameters "NOT NULL; oggetto; default {}"
        int execution_order "NOT NULL; positivo; univoco con card_id"
    }
    FACTION_ADVANTAGES {
        int id_advantaged_faction PK,FK "NOT NULL"
        int id_disadvantaged_faction PK,FK "NOT NULL"
        int bonus_value "NOT NULL"
    }
    DECKS {
        int id PK "NOT NULL; auto-incremento"
        int id_user FK "NOT NULL"
        boolean is_challengeable "NOT NULL; default false"
    }
    DECKS_CARDS {
        int id PK "NOT NULL; auto-incremento"
        int id_deck FK "NOT NULL"
        int id_card FK "NOT NULL"
        int id_card_art FK "NOT NULL"
        varchar destination FK "NOT NULL"
    }
    ROUND_CONFIGURATIONS {
        int id PK "NOT NULL; auto-incremento"
        varchar round_name UK "NOT NULL"
        int round_number "NOT NULL"
        int max_card_energy "NOT NULL"
        int max_round_power "NOT NULL"
        int max_cards "NOT NULL"
    }
    COLLECTIONS {
        int id_user PK,FK "NOT NULL"
        int id_card PK,FK "NOT NULL"
        int id_card_art PK,FK "NOT NULL"
        int owned_replica "NOT NULL"
        int tradable_replica "NOT NULL"
    }
    FACTIONS |o..o{ CARDS : "id_faction -> id"
    RARITIES |o..o{ CARDS : "id_rarity -> id"
    CARD_TYPES |o..o{ CARDS : "id_type -> id"
    EXPANSIONS |o..o{ CARDS : "id_expansion -> id"
    CARDS ||--o{ CARD_EFFECTS : "card_id -> id; ON DELETE CASCADE"
    EFFECTS ||--o{ CARD_EFFECTS : "effect_id -> id"
    DECKS ||..o{ DECKS_CARDS : "id_deck -> id"
    CARDS ||..o{ DECKS_CARDS : "id_card -> id"
    CARDS_ARTS ||..o{ DECKS_CARDS : "id_card, id_card_art -> id_card, id_art"
    ROUND_CONFIGURATIONS ||..o{ DECKS_CARDS : "destination -> round_name"
    CARDS ||--o{ COLLECTIONS : "id_card -> id"
    FACTIONS ||--o{ FACTION_ADVANTAGES : "id_advantaged_faction -> id"
    FACTIONS ||--o{ FACTION_ADVANTAGES : "id_disadvantaged_faction -> id"
    CARDS ||--o{ CARDS_ARTS : "id_card -> id"
    CARDS_ARTS ||--o{ COLLECTIONS : "id_card, id_card_art -> id_card, id_art"
```

**Catalogo.** `CARDS` conserva nome, descrizione, energia, potenza, attacco, difesa e classificazioni tramite FK nullable a `CARD_TYPES`, `RARITIES`, `FACTIONS` ed `EXPANSIONS`. I metadati di gioco sono nullable nel modello: il backend deve rifiutare una validazione o un'apertura che richieda dati mancanti. I codici di filtro sono `CARD_TYPES.code`, `FACTIONS.code`, `RARITIES.code` ed `EXPANSIONS.code`; solo il primo è anche obbligatorio. La coerenza del catalogo è verificata prima dell'uso. `EXPANSIONS.is_active` è distinto da `is_deleted`.

**Varianti grafiche.** `CARDS_ARTS` ha PK `(id_card, art_code)`, con i soli codici esatti `STANDARD`, `EXTENDED_ART`, `FULL_ART` e `ALTERNATE_ART`, imposti da `cards_arts_art_code_check`. Una carta ha al massimo una variante per tipo; non sono previsti Showcase o effetti speciali sovrapposti. `id_art` è un intero auto-incrementale, obbligatorio e univoco; `url_card_art` è univoco ma nullable. L'unicità composta `(id_card, id_art)` sostiene le FK composte di collezione, mazzi e prenotazioni e impedisce di associare un'arte alla carta sbagliata.

**Effetti delle carte.** `EFFECTS` ha ID intero generato, `code` obbligatorio univoco nel formato `^[A-Z][A-Z0-9_]*$` e descrizione obbligatoria non vuota dopo `trim`. `CARD_EFFECTS` ha PK autonoma generata e FK obbligatorie `card_id → CARDS.id` con cancellazione a cascata ed `effect_id → EFFECTS.id` senza cascata. `parameters` è JSONB obbligatorio con default `{}` e `CHECK` che richiede un oggetto. `execution_order` è positivo e univoco insieme a `card_id`; l'indice su `effect_id` supporta la ricerca delle associazioni. Lo stesso effetto può comparire più volte sulla stessa carta in posizioni diverse. I parametri specifici sono verificati dall'applicazione e dalla classe Java eseguibile, non da vincoli SQL che interpretano la descrizione. Questa struttura sostituisce la precedente proposta di parole chiave, mai migrata nell'applicazione.

**Seed e comportamento.** V8 salva le associazioni tramite `cards.id` e risolve gli ID generati delle dieci carte per nome esatto ed espansione, senza presupporre valori numerici. Una carta assente o ambigua fa fallire il seed. Gli ID degli effetti sono risolti tramite `effects.code`. Sono inizializzati `ATTACK_BONUS` (`amount` intero), `STARTING_DEFENSE_MODIFIER` (`amount` intero, `minimum` intero positivo facoltativo con default 1) e `FIRST_EXCHANGE_ATTACK_BONUS` (`amount` intero). Le tredici associazioni appartengono a Pulse Blade, Recovery Armor, Breach Capacitor, Overdrive Harness, Bastion Rig, Salvage Blade, Slagproof Plate, Cobalt Accelerator, Layered Aegis e Breach Hammer; le creature mantengono zero associazioni, perché i bonus di fazione sono già nel motore. Gli array nello snapshot seguono `execution_order`. All'ingresso in battaglia si attivano prima gli equipaggiamenti di entrambi i giocatori e poi le creature, nell'ordine dei giocatori del motore; bersaglio e durata sono responsabilità delle classi dedicate. L'ID effetto è metadato e il codice seleziona il comportamento registrato. Il motore non carica cataloghi o pool e rifiuta configurazioni non eseguibili. I modificatori e le scadenze sono stato locale della singola istanza in battaglia, non aggiornamenti del catalogo.

**Vantaggi di fazione.** `FACTION_ADVANTAGES` usa la PK `(id_advantaged_faction, id_disadvantaged_faction)`, due FK verso `FACTIONS.id` e `bonus_value` obbligatorio. Il `CHECK` vieta la stessa fazione sui due lati. È ammesso un solo bonus per coppia ordinata, senza imporre simmetria.

**Mazzi e copie.** `DECKS.id_user` è obbligatorio; ogni utente può avere più mazzi. `is_challengeable` è obbligatorio con default `false`: se vero, il mazzo può essere selezionato dal matchmaking, ma deve comunque essere rivalidato. Ogni riga di `DECKS_CARDS` rappresenta una copia, con `id` intero auto-incrementale, carta, arte e destinazione obbligatorie. Non esiste un campo quantità né un vincolo univoco sulla combinazione mazzo/carta/arte/destinazione: due copie possono avere ID diversi. La FK composta `(id_card, id_card_art) → CARDS_ARTS.(id_card, id_art)` garantisce la coerenza della variante, non il suo possesso.

**Configurazioni dei round.** `ROUND_CONFIGURATIONS` conserva ID auto-incrementale, `round_name` obbligatorio univoco e interi obbligatori `round_number`, `max_card_energy`, `max_round_power`, `max_cards`, ciascuno maggiore di zero tramite `CHECK`. `DECKS_CARDS.destination` riferisce `round_name`. I nomi documentati sono `ROUND1` … `ROUND5` ed `EQUIPMENT`; non sono un enum o un dominio SQL chiuso. L'immutabilità delle configurazioni è una politica applicativa. Per ogni destinazione il backend verifica composizione, numero di carte entro `max_cards`, energia di ogni carta entro `max_card_energy` e somma di `CARDS.power` entro `max_round_power`. I confronti sono inclusivi e ogni copia contribuisce alla potenza totale, sommata con `long`. Costi energetici o di potenza mancanti o negativi bloccano la validazione. V4 inizializza cinque carte per destinazione, energia uguale a `round_number`, potenza 14 per `ROUND1`–`ROUND5` e 10 per `EQUIPMENT`, la cui energia è 6. I valori sono configurabili e letti dal database; l’uguaglianza fra energia e numero è una scelta del seed. Budget complessivo delle creature, fasce di potenza per rarità, copie e quote di rarità restano responsabilità applicative da completare.

**Collezione.** `COLLECTIONS` ha PK `(id_user, id_card, id_card_art)`, FK a utente, carta e coppia carta/arte, `owned_replica > 0` e `0 <= tradable_replica <= owned_replica`. Una tripla assente vale zero solo dopo una lettura riuscita. Il backend elimina la riga quando il possesso finale arriva a zero, dopo aver consumato o rilasciato le prenotazioni attive. Possesso e scambiabilità sono distinti per arte. Su decisione dell’utente del **2026-11-30**, al completamento F06 il cedente decrementa `owned_replica` e `tradable_replica` della quantità ceduta; il ricevente incrementa soltanto `owned_replica`, senza incremento di `tradable_replica` (zero su una nuova tripla). Per ciascun utente e variante: possesso finale = possesso iniziale − uscite + entrate; scambiabilità finale = scambiabilità iniziale − uscite, anche per trasferimenti della stessa variante in entrambe le direzioni. Le entrate non finanziano le uscite né ripristinano la scambiabilità. La regola e i criteri sono nel [contratto F06](../scambi-mercato.md#copie-trasferite-al-completamento); non è implementata. Il mazzo non riferisce la riga volatile della collezione: il backend verifica le occorrenze per carta/arte e coordina trasferimenti e validità del mazzo. Decisione dell’utente del **2026-11-30**: le copie prenotate restano giocabili; F05/F07 non sottraggono gli hold F06 dal possesso. Il riutilizzo delle copie in più mazzi e gli effetti dei trasferimenti sui mazzi restano aperti. L’aggiornamento del contatore scambiabile compete alla collezione: dal **2026-12-07**, su richiesta dell’utente, il [PATCH F04 della propria variante](../collezione-carte.md#aggiornamento-della-scambiabilita) è implementato con il medesimo lock utente e rifiuta riduzioni sotto gli hold vivi. Non modifica possesso, prenotazioni o schema.

**Cancellazione e conversione.** I flag `is_deleted` dei cataloghi hanno default `false`. Decisione dell’utente del **2026-11-30**, da implementare: la prima versione conserva il rifiuto F10 per carte in collezioni o mazzi e rifiuta con `409` cancellazioni/sostituzioni arti coinvolte in annunci o trattative aperti non scaduti, anche per carte soltanto richieste e pubblici senza hold. Il guard catalogo esclusivo coordina il controllo con nuove offerte sotto guard condiviso. Nessun annullamento o conversione automatici; invalidazione forzata, compensazioni e pulizia automatica dei mazzi sono rinviate a una futura estensione. [Contratto F06](../scambi-mercato.md#operazioni-esterne-e-invalidazione-forzata).

### Dettaglio Utenti

```mermaid
erDiagram
    USERS {
        int id PK "NOT NULL; auto-incremento"
        varchar nickname UK "NOT NULL"
        varchar hash_password "NOT NULL"
        varchar email UK "NOT NULL"
        int ranking_points "NOT NULL; default 1000"
        timestamptz registration_date "NOT NULL; default now()"
        varchar url_user_icon "NULL ammesso"
        int id_role FK "NOT NULL"
        boolean is_deleted "NOT NULL; default false"
    }
    NOTIFICATIONS {
        int id PK "NOT NULL; auto-incremento"
        int id_sender FK "NOT NULL"
        int id_receiver FK "NOT NULL"
        varchar message "NOT NULL"
        varchar status "NOT NULL; default 'new'"
        timestamptz created_at "NOT NULL; default now()"
    }
    FRIENDSHIPS {
        int user_a_id PK,FK "NOT NULL"
        int user_b_id PK,FK "NOT NULL"
        int requested_by FK "NOT NULL"
        text status "NOT NULL"
        timestamptz created_at "NOT NULL; default now()"
        timestamptz accepted_at "NULL ammesso"
    }
    USERS ||--o{ FRIENDSHIPS : "user_a_id -> id"
    USERS ||--o{ FRIENDSHIPS : "user_b_id -> id"
    USERS ||..o{ FRIENDSHIPS : "requested_by -> id"
    USERS ||..o{ NOTIFICATIONS : "id_receiver -> id"
    USERS ||..o{ NOTIFICATIONS : "id_sender -> id"
```

**Identità e dati.** `USERS.id` è l'unico identificativo dell'utente: `int` auto-incrementale, obbligatorio e PK, usato anche nei riferimenti pubblici. Nickname ed email sono obbligatori e univoci; hash della password e ruolo sono obbligatori. L’icona è facoltativa. `id_role` riferisce `ROLES.id`; `ranking_points` parte da `1000`, `registration_date` da `now()` e `is_deleted` da `false`. Il backend normalizza l'email prima di scrittura e ricerca: il solo `UNIQUE` non ne normalizza la forma.

**Inventario obbligatorio nel servizio.** La registrazione crea utente e inventario nella stessa transazione. La FK obbligatoria e univoca `INVENTORY.id_user` consente al massimo un inventario per utente; non ne impone da sola l'esistenza per ciascun utente.

La [cancellazione account F01](../accesso-utenti.md#cancellazione-account), approvata dall’utente il **2026-11-13**, coordina il flag `USERS.is_deleted`, la revoca delle sessioni e la rimozione dei token di recupero in una transazione applicativa con lock utente. Il contratto F01 definisce autorizzazioni, API e richieste concorrenti.

**Notifiche.** `NOTIFICATIONS.id_sender` e `id_receiver` sono interi obbligatori riferiti a `USERS.id`. Non esiste un mittente testuale “system”. Messaggio e data sono obbligatori; lo stato ha default `new` e il `CHECK` ammette soltanto `new`, `read`, `archived`. Il backend verifica autorizzazioni per invii di massa e regali; una notifica non costituisce da sola un trasferimento economico.

**Amicizie.** `FRIENDSHIPS` conserva una riga per coppia ordinata `user_a_id < user_b_id`, con ordinamento numerico. La PK e il `CHECK` impediscono coppie duplicate e autoamicizie. `requested_by` deve essere uno dei due utenti. Gli stati sono `pending` e `accepted`, con `accepted_at` rispettivamente nullo o valorizzato. Le tre FK hanno `delete: cascade` alla cancellazione fisica dell'utente; quella logica non attiva la cascata.

Responsabilità applicative confermate il **2026-11-18**: solo il destinatario accetta o rifiuta una richiesta `pending`, solo il mittente la annulla e ciascun partecipante può eliminare la propria amicizia `accepted`. `USER` e `ADMIN` hanno gli stessi permessi; non è autorizzata l'eliminazione diretta di coppie altrui. L'assenza di uno storico non permette di distinguere una relazione mai esistita da una già eliminata. Il [contratto API F13](../amicizie.md), definito il **2026-11-20** su decisioni e delega dell'utente, richiede Bearer JWT ed elenchi completi senza paginazione con nickname, icona e timestamp; richieste per `created_at` decrescente e amici per `accepted_at` decrescente, con ID dell'altro utente crescente a parità di data. Nickname e icona provengono dal profilo corrente, senza nuove colonne di relazione. Questi requisiti non cambiano lo schema e non sono implementati dalla revisione documentale.

**Cancellazione logica e scambi.** Alla cancellazione logica si eliminano le righe `FRIENDSHIPS` dell’account e tutti gli annunci aperti `PUBLISHED`/`PENDING` coinvolti: pubblicati dall’account, privati cui partecipa o pubblici altrui di cui è rispondente. Prima si rilasciano gli hold di entrambi e si eliminano le trattative; non si ripubblica l’originale, anche se ancora valido. Questa scelta dell’utente del **2026-11-30** sostituisce la ripubblicazione precedentemente prevista per il soft delete. `TRADES_COMPLETED` e i trasferimenti conclusi si conservano senza scadenza o job di cancellazione; `USERS` resta con `is_deleted = true`. La sola rimozione di un’amicizia non cambia gli scambi esistenti o il TTL; nuovi privati richiedono amicizia `accepted`.

Questa pulizia non è prodotta dalle FK al soft delete. Su approvazione dell’utente del **2026-11-30**, cleanup F06/F13, revoca sessioni, rimozione token di recupero e soft delete condividono una transazione. Si scoprono le controparti, si bloccano chiamante, destinatario e controparti in ordine crescente e si rilegge l’insieme dopo i lock; se manca un partecipante si esegue rollback e si restituisce `503 TEMPORARILY_UNAVAILABLE`, senza retry automatici. Guasti annullano tutti gli effetti e le normali transizioni preservano lo storico. Retry automatici, deduplicazione delle richieste e workflow di recovery sono esclusi su scelta dell’utente del 2026-11-30. I lock espliciti F06 sono non attendenti secondo il protocollo sotto; rappresentazione dello storico rinviata al FrontEnd. Integrazione non implementata; [requisiti F01](../accesso-utenti.md#integrazione-prevista-con-f13-e-f06) e [contratto F06](../scambi-mercato.md#amicizie-e-cancellazione-degli-account).

**Altri riferimenti.** Token, mazzi, collezione, ricompense, battaglie e scambi usano lo stesso intero `USERS.id`. Una richiesta privata identifica così il destinatario e verifica un'amicizia accettata. `TRADE_TOKEN_RESERVATIONS.id_user` riferisce `INVENTORY.id_user`, che riferisce `USERS.id`: il passaggio garantisce anche l'esistenza dell'inventario del proprietario.

### Sistema di autenticazione e autorizzazione

```mermaid
erDiagram
    ROLES {
        int id PK "NOT NULL; auto-incremento"
        varchar code UK "NOT NULL"
    }
    PASSWORD_RESET_TOKENS {
        int id PK "NOT NULL; auto-incremento"
        int id_user FK "NOT NULL"
        varchar token_hash UK "NOT NULL"
        timestamptz expires_at "NOT NULL"
        timestamptz created_at "NOT NULL; default now()"
        timestamptz used_at "NULL ammesso"
    }
    REFRESH_TOKENS {
        int id PK "NOT NULL; auto-incremento"
        int id_user FK "NOT NULL"
        varchar token_hash UK "NOT NULL"
        timestamptz expires_at "NOT NULL"
        timestamptz created_at "NOT NULL; default now()"
        timestamptz revoked_at "NULL ammesso"
    }
```

**Ruoli.** `ROLES` ha ID intero auto-incrementale e codice obbligatorio univoco. Ogni utente ha un ruolo tramite `USERS.id_role`; non sono modellati ruoli multipli, gerarchie o una tabella di permessi. Il backend F01 accetta solo account non eliminati con codice `ADMIN` o `USER` e assegna una sola autorità corrente `ROLE_ADMIN` o `ROLE_USER`, come descritto nel [contratto F01](../accesso-utenti.md#attori-autorizzazioni-e-precondizioni). Il namespace amministrativo richiede `ADMIN`; la matrice delle singole operazioni resta da definire in F10. Allineamento documentale applicativo del **2026-11-12**, su richiesta dell’utente; nessuna modifica allo schema.

**Token di autenticazione.** `PASSWORD_RESET_TOKENS` e `REFRESH_TOKENS` hanno ID intero auto-incrementale, `id_user` obbligatorio, hash obbligatorio univoco, scadenza obbligatoria e creazione con default `now()`. Il primo registra `used_at` nullable, il secondo `revoked_at` nullable. Ogni tabella può contenere più record per utente e le due tabelle non sono collegate fra loro.

**Responsabilità applicative.** Per `REFRESH_TOKENS`, hash, verifica, durata, rotazione, revoca, errori e pulizia sono definiti nel [contratto F01](../accesso-utenti.md#ciclo-di-vita-dati-e-concorrenza). Su richiesta dell’utente del **2026-11-12**, la base di `PASSWORD_RESET_TOKENS` usa segreti casuali di 32 byte persistiti come SHA-256, durata di 10 minuti e uso singolo. Richieste successive preservano i token precedenti; il reset riuscito aggiorna password e `used_at`, elimina gli altri token non usati dello stesso utente e revoca tutte le sue sessioni nella stessa transazione Spring/JDBC con lock utente. La pulizia separata elimina token scaduti o usati; invio email e interfaccia non sono implementati. Il [contratto del recupero](../accesso-utenti.md#recupero-password-base-backend) descrive API, concorrenza, controlli esclusi su richiesta e limiti di verifica. Non sono introdotti trigger, procedure memorizzate, migrazioni, catene di rotazione o tabelle di sessione separate. Un ID numerico non è il segreto del token: il materiale di autenticazione resta distinto dall'identificativo del record.

### Inventario e pacchetti

Aggiornamento del **2026-11-27**: V13 crea direttamente `mercy_rarity` come FK nullable in `PACKS`; il CRUD è allineato. I progressi utente conservano soltanto il contatore. La sostituzione dell’ultimo slot è implementata nel backend; nessuna nuova migrazione per le rotte di apertura.

```mermaid
erDiagram
    INVENTORY {
        int id PK "NOT NULL; auto-incremento"
        int id_user FK,UK "NOT NULL"
        int cobalt_shards "NOT NULL; default 0"
        int rift_cores "NOT NULL; default 0"
        int scraps "NOT NULL; default 0"
    }
    ARTWORK_PULL_RATES {
        int id PK "NOT NULL; auto-incremento"
        decimal standard "precisione 7, scala 4; NOT NULL; default 81.00"
        decimal extended_art "precisione 7, scala 4; NOT NULL; default 10.00"
        decimal full_art "precisione 7, scala 4; NOT NULL; default 7.50"
        decimal alternate_art "precisione 7, scala 4; NOT NULL; default 1.50"
    }
    PACKS {
        int id PK "NOT NULL; auto-incremento"
        int id_artwork_pull_rates FK "NOT NULL"
        varchar pack_name "NOT NULL"
        jsonb pack_description "NOT NULL; oggetto descrittivo con example_pull"
        int pack_price "NOT NULL; senza default"
        varchar pack_image_url "NULL ammesso"
        jsonb allowed_factions "NOT NULL"
        jsonb allowed_types "NOT NULL"
        jsonb allowed_expansions "NOT NULL"
        jsonb allowed_rarities "NOT NULL"
        int mercy_threshold "NULL ammesso"
        int mercy_rarity FK "NULL ammesso"
        boolean is_acquirable "NOT NULL; default false"
    }
    SLOT_PULL_TYPE {
        int id PK "NOT NULL; auto-incremento"
        varchar description "NOT NULL"
    }
    TYPE_PULL_RATE {
        int id_slot_pull_type PK,FK "NOT NULL"
        int id_rarity PK,FK "NOT NULL"
        decimal probability "precisione 7, scala 4; NOT NULL; 0..100"
    }
    PACK_SLOTS {
        int id_pack PK,FK "NOT NULL"
        int slot_position PK "NOT NULL; maggiore di zero"
        int id_slot_pull_type FK "NOT NULL"
    }
    USER_MERCY {
        int id_user PK,FK "NOT NULL"
        int id_pack PK,FK "NOT NULL"
        int mercy_counter "NOT NULL"
    }
    INVENTORY_PACKS {
        int id_inventory PK,FK "NOT NULL"
        int id_pack PK,FK "NOT NULL"
        int item_quantity "NOT NULL"
    }
    INVENTORY ||--o{ INVENTORY_PACKS : "id_inventory -> id"
    PACKS ||--o{ INVENTORY_PACKS : "id_pack -> id"
    PACKS ||--o{ USER_MERCY : "id_pack -> id"
    ARTWORK_PULL_RATES ||..o{ PACKS : "id_artwork_pull_rates -> id"
    PACKS ||--o{ PACK_SLOTS : "id_pack -> id; cascade"
    SLOT_PULL_TYPE ||..o{ PACK_SLOTS : "id_slot_pull_type -> id"
    SLOT_PULL_TYPE ||--o{ TYPE_PULL_RATE : "id_slot_pull_type -> id; cascade"
    RARITIES ||--o{ TYPE_PULL_RATE : "id_rarity -> id"
    RARITIES |o..o{ PACKS : "mercy_rarity -> id"
```

**Risorse economiche.** Le Scaglie sono la risorsa guadagnata nel mondo di gioco; i Nuclei Rift sono la riserva premium acquistabile; i Rotami sono residui recuperabili dai doppioni. Queste definizioni, confermate il 2026-11-09, distinguono tre concetti e non implicano equivalenza, conversione o trasferibilità fra le risorse. Il recupero dai doppioni non determina da solo la risorsa prodotta dalla cancellazione di una carta dal catalogo.

**Struttura dell'inventario.** `INVENTORY` conserva ID intero auto-incrementale, proprietario intero obbligatorio univoco e tre saldi distinti: `cobalt_shards` per le Scaglie, `rift_cores` per i Nuclei Rift e `scraps` per i Rotami. Ciascun saldo è `int`, obbligatorio e con default `0`. Il precedente saldo unico è sostituito da queste tre colonne; i diagrammi integrale e di dettaglio riportano la stessa struttura. Non sono dichiarati nuovi `CHECK` di non negatività: il backend verifica saldi non negativi, quantità e risultati nel dominio `int`, anche nelle operazioni concorrenti.

**Disponibilità.** Ogni addebito aggiorna il saldo sotto i guard comuni. Su conferma dell’utente del **2026-11-27**, `*_token_offer` e `TRADE_TOKEN_RESERVATIONS.token_amount` rappresentano Scaglie, mantenendo nomi e tipi attuali. Nessun discriminatore multirisorsa è introdotto. `reward_token_quantity`, importi commerciali e conversioni restano **DA DEFINIRE**. Il servizio condiviso sottrae gli hold vivi dalla disponibilità; non sono aggiunti un registro dei movimenti o contatori duplicati del riservato.

**Pacchetti.** `PACKS` ha ID auto-incrementale, nome obbligatorio, `pack_description jsonb` obbligatorio, `pack_price int` obbligatorio senza default e immagine facoltativa. Sono obbligatori `is_acquirable boolean DEFAULT false` e i JSONB `allowed_factions`, `allowed_types`, `allowed_expansions`, `allowed_rarities`. I filtri usano codici dei rispettivi cataloghi, senza FK interne al JSON. V14 sostituisce gli slot JSON con `PACK_SLOTS`: PK `(id_pack, slot_position)`, posizione positiva e FK a `SLOT_PULL_TYPE`. Il tipo ha ID e descrizione; `TYPE_PULL_RATE` associa il tipo a `RARITIES.id` con PK `(id_slot_pull_type, id_rarity)` e percentuale `decimal(7,4)` fra 0 e 100. I trigger differibili impongono somma 100 anche per tipi nuovi/vuoti; i tipi referenziati non possono cambiare probabilità. Le rarità omesse valgono zero. La cancellazione del pacchetto elimina gli slot; quella di un tipo non referenziato elimina le sue probabilità. API: array ordinato di ID `pack_slots`, duplicati ammessi, lungo `card_number`; `slot_pull_types` espande i tipi distinti in risposta. `is_acquirable` abilita nuove acquisizioni e filtra il catalogo USER; ADMIN vede tutti i pacchetti. Il possesso resta invariato quando il flag viene disabilitato. PUT elimina i progressi mercy; DELETE rimborsa il possesso in `cobalt_shards` al prezzo corrente ed elimina i riferimenti, secondo il [contratto F03](../acquisto-pacchetti.md#catalogo-implementato-migrazione-e-api). Acquisto, apertura e letture inventario disponibili nel backend; nessuna nuova migrazione per l’acquisto. I filtri sono cumulativi e un array vuoto non ammette carte; il servizio dedicato verifica carte eleggibili per ogni rarità positiva su POST, PUT e apertura. Le probabilità artwork sono nella configurazione separata descritta sotto. Il backend verifica configurazione, codici e risultati prima di aggiornare il possesso.

**Descrizione strutturata del pacchetto.** Decisione dell’utente del **2026-11-23**: il valore di `PACKS.pack_description` è un oggetto JSON, con le seguenti proprietà obbligatorie. `varchar` nello schema proposto corrisponde a una stringa JSON, `int` a un numero intero JSON. I nomi corretti sono `card_number` e `best_pull_rarity`.

| Proprietà JSON | Tipo | Significato |
| --- | --- | --- |
| `pack_description` | string | Testo descrittivo del pacchetto, interno alla colonna omonima. |
| `card_number` | integer | Numero di carte contenute nel pacchetto. |
| `granted_number` | integer | Quantità di carte garantite della rarità indicata. |
| `granted_rarity` | string | Codice del catalogo rarità per la garanzia del pacchetto. |
| `best_pull_rarity` | string | Codice della migliore rarità ottenibile secondo la configurazione del pacchetto. |
| `example_pull` | object | Mappa `card1`, `card2`, …, `cardN` di carte dimostrative; cinque nell’esempio richiesto, senza fissare a cinque tutti i pacchetti. |

Ogni valore di `example_pull` è un oggetto carta completo. Tutte le proprietà seguenti sono obbligatorie, anche quelle nullable:

| Campo carta | Tipo e nullabilità |
| --- | --- |
| `id` | integer a 32 bit, non nullable. |
| `name` | string oppure null. |
| `faction`, `rarity`, `type`, `expansion` | object oppure null; ogni oggetto richiede `id` (integer a 32 bit oppure null), `code` (string oppure null) e `name` (string oppure null). |
| `energyCost`, `attack`, `defense`, `power` | integer a 32 bit oppure null. |
| `artworks` | array non nullable, anche vuoto; ogni elemento richiede `cardArtId` (integer a 32 bit non nullable), `artCode` (string non nullable: `STANDARD`, `EXTENDED_ART`, `FULL_ART`, `ALTERNATE_ART`) e `imageUrl` (string oppure null). |

Si conservano nomi camelCase e tutte le varianti grafiche, senza ridurre la carta a un ID o a un oggetto della collezione. Non sono previste proprietà aggiuntive negli oggetti carta, riferimento e variante. La definizione formale autonoma, con tipi annidati, proprietà obbligatorie e nullabilità espliciti, è lo [schema JSON completo della carta in F03](../acquisto-pacchetti.md#schema-json-completo-di-una-carta); l’[esempio completo del pacchetto](../acquisto-pacchetti.md#esempio-di-descrizione-e-prezzo) ne mostra l’utilizzo.

Questi dati sono un’anteprima descrittiva: non assegnano carte alla collezione e non sostituiscono filtri, slot relazionali o progresso mercy. La validazione applicativa deve controllare forma, tipi, riferimenti e coerenza della descrizione con la configurazione di estrazione; JSONB da solo non impone questo contratto e non crea FK annidate. I valori numerici, i codici effettivi e le policy di aggiornamento delle anteprime dopo modifiche al catalogo restano da definire. Non sono aggiunti nuovi `CHECK` SQL per descrizione o prezzo.

La migrazione V10 del branch `feature/f03-packages`, basato su `dev` a V9, crea `ARTWORK_PULL_RATES`, `PACKS`, `INVENTORY_PACKS` e `USER_MERCY` con i vincoli descritti, senza inserire dati di pacchetti. Il CRUD è descritto nel [contratto F03](../acquisto-pacchetti.md#catalogo-implementato-migrazione-e-api); apertura e progressione mercy non sono implementate. Non è stata eseguita una conversione di dati esistenti; un’eventuale descrizione testuale preesistente richiede la costruzione dell’oggetto completo e la valorizzazione del prezzo, non un semplice cast a JSONB.

**Probabilità artwork.** Decisione dell’utente del **2026-11-24**: `ARTWORK_PULL_RATES` ha ID intero generato e quattro colonne `decimal(7,4)` obbligatorie dopo V14: `standard` 81,00, `extended_art` 10,00, `full_art` 7,50 e `alternate_art` 1,50. Sono percentuali, non frazioni; ogni valore è fra 0 e 100 e la somma deve essere 100 tramite i due `CHECK` SQL. V13 inizializza una sola configurazione con questi valori. `PACKS.id_artwork_pull_rates` è una FK obbligatoria senza default verso questa tabella; una configurazione può essere riutilizzata da più pacchetti, senza tabella di relazione. La FK impedisce di eliminare una configurazione referenziata. Il CRUD configura soltanto l’ID; non espone scritture delle probabilità. Le configurazioni sono gestite a livello database. Ogni slot estrae indipendentemente l’artwork dopo rarità e carta; i filtri sono cumulativi e una variante assente usa `STANDARD` della stessa carta. Le percentuali artwork non sono probabilità della rarità di gioco. Comportamento implementato secondo [F03](../acquisto-pacchetti.md#Inventario%20e%20apertura%20differita%3A%20contratto%20HTTP).

V5 inizializza direttamente `STANDARD`; V13 vincola i quattro codici canonici senza conversione degli alias legacy. Eventuali dati esterni con alias devono essere riconciliati esplicitamente prima della migrazione: non si eliminano varianti per far passare il vincolo.

**Configurazione mercy.** `PACKS.mercy_threshold` e `PACKS.mercy_rarity` sono nullable senza default: soglia positiva quando presente e rarità FK a `RARITIES.id`. Mercy richiede entrambi. V13 definisce direttamente la rarità nullable nel pacchetto e non crea la colonna nei progressi utente; nessun trasferimento di dati legacy o default. `10` è un esempio, non un default.

**Progressi per utente e pacchetto.** `USER_MERCY` contiene soltanto `id_user`, `id_pack` e `mercy_counter`, PK composta e FK obbligatorie a utente e pacchetto senza auto-incremento. La rarità condivisa proviene da `PACKS.mercy_rarity`. Ordine `COMMON < RARE < EPIC < LEGENDARY`, mai gli ID numerici. Una pesca della rarità richiesta o superiore resetta il conto.

Il progresso non riferisce la riga volatile di `INVENTORY_PACKS`: consumare l'ultimo pacchetto elimina la riga di possesso ma conserva `USER_MERCY`, così le aperture successive riprendono il conto salvato.

**Inizializzazione e decremento.** Alla prima apertura attiva il backend inizializza dalla soglia `T`, poi calcola `remaining = max(mercy_counter - 1, 0)` e genera tutti gli slot normalmente. Una pesca naturale della rarità `PACKS.mercy_rarity` o superiore conserva tutte le carte e ripristina `T`. Se nessuna qualifica e `remaining == 0`, sostituisce soltanto l’ultima carta con una carta equiprobabile di rarità esattamente `PACKS.mercy_rarity`, superando la distribuzione ordinaria dello slot ma rispettando tutti i filtri. Artwork indipendente con fallback `STANDARD`. La sostituzione ripristina `T`; altrimenti si salva `remaining`. Nessuna carta aggiuntiva. Apertura e avanzamento implementati dal servizio transazionale F03.

**Esempio.** Con soglia `10`, senza pesche qualificanti, le prime nove aperture lasciano il contatore a `9, 8, …, 1`; la decima lo porta a zero, assegna la carta richiesta e salva nuovamente `10`. Una pesca qualificante alla terza apertura salva subito `10`: il conteggio riparte da quella pesca. Contano solo le aperture riuscite del pacchetto corrispondente. Se la soglia è `NULL`, il backend non inizializza o avanza i progressi mercy.

**Garanzie del database e del backend.** `user_mercy_counter_check` impedisce contatori negativi. L'inizializzazione dalla soglia e il limite superiore `mercy_counter <= PACKS.mercy_threshold` dipendono da un'altra tabella e sono controlli backend, non un default dinamico o un `CHECK` di riga. La sostituzione deve avere una carta valida della rarità esatta configurata che rispetti tutti i filtri del pacchetto: una configurazione incompatibile causa errore e rollback, senza consumare il pacchetto o il progresso. Un contatore, da solo, non genera carte.

**Atomicità e configurazione.** Il contratto F03 implementato, aggiornato su richiesta di Chiampo del **2026-11-26** acquisisce `FOR UPDATE NOWAIT` sulla riga `INVENTORY_PACKS` del chiamante e del pacchetto. Una riga occupata rifiuta la richiesta con `409 OPENING_IN_PROGRESS`, senza accodarla; il lock non serializza tutte le aperture di altri tipi dello stesso utente. Sotto lock il backend rilegge configurazione e possesso, inizializza il progresso attivo se necessario e apre il lotto sequenzialmente. Consumo di `INVENTORY_PACKS`, decremento/reset di `USER_MERCY` e accredito del solo possesso in `COLLECTIONS` condividono un commit; un errore annulla tutto il lotto, anche una nuova riga mercy. Il risultato delle carte viene restituito direttamente dopo commit. Deduplicazione dei retry, chiavi di richiesta, registro e recupero delle pescate sono esclusi dal perimetro richiesto. Modifiche di soglia o rarità e riattivazione dopo `NULL` devono seguire la riconciliazione amministrativa F03; il progresso non viene azzerato silenziosamente a ogni apertura.

**Offerte acquistabili.** Ogni offerta del negozio contiene esattamente una unità di un pacchetto. Il prezzo del singolo pacchetto è conservato in `PACKS.pack_price`, intero obbligatorio senza default; gli importi commerciali restano in definizione e la risorsa è `cobalt_shards`. Il pacchetto rappresenta la propria offerta, senza tabella separata. Lo schema non supporta implicitamente offerte composte da più pacchetti.

**Pacchetti posseduti.** `INVENTORY_PACKS` ha PK `(id_inventory, id_pack)`, due FK obbligatorie e `item_quantity` intero obbligatorio senza default. Il `CHECK` impone quantità maggiore di zero. Una coppia assente significa zero dopo una lettura riuscita. Il consumo dell'ultimo pacchetto elimina la riga, senza memorizzare zero. Acquisto e apertura sono operazioni atomiche: l’acquisto F03 addebita le Scaglie disponibili al prezzo corrente e incrementa i pacchetti; l'apertura decrementa i pacchetti e incrementa `COLLECTIONS` per carta/arte estratta. Errori annullano tutti gli effetti dell'operazione.

**Disponibilità.** Gli acquisti, i regali, le aperture, gli scambi e le rimozioni seguono il protocollo transazionale comune descritto sotto. Prenotare non modifica saldo, possesso o scambiabilità; una riduzione ordinaria deve preservare tutte le prenotazioni vive.

### Sistema di missioni e ricompense

```mermaid
erDiagram
    DAILY_QUESTS {
        int id PK "NOT NULL; auto-incremento"
        varchar name "NOT NULL"
        varchar description "NULL ammesso"
        int progression_required "NOT NULL; default 1"
        boolean is_deleted "NOT NULL; default false"
    }
    WEEKLY_QUESTS {
        int id PK "NOT NULL; auto-incremento"
        varchar name "NOT NULL"
        varchar description "NULL ammesso"
        int progression_required "NOT NULL; default 1"
        boolean is_deleted "NOT NULL; default false"
    }
    DAILY_REWARDS {
        int id_quest PK,FK "NOT NULL"
        int id_user PK,FK "NOT NULL"
        int progression_missing "NOT NULL"
        boolean quest_completed "NOT NULL; default false"
        boolean reward_claimed "NOT NULL; default false"
        int reward_token_quantity "NOT NULL; default 0"
    }
    WEEKLY_REWARDS {
        int id_quest PK,FK "NOT NULL"
        int id_user PK,FK "NOT NULL"
        int progression_missing "NOT NULL"
        boolean quest_completed "NOT NULL; default false"
        boolean reward_claimed "NOT NULL; default false"
        int reward_pack_quantity "NOT NULL; default 0"
        int reward_token_quantity "NOT NULL; default 0"
    }
    DAILY_QUESTS ||--o{ DAILY_REWARDS : "id_quest -> id"
    WEEKLY_QUESTS ||--o{ WEEKLY_REWARDS : "id_quest -> id"
```

**Cataloghi.** `DAILY_QUESTS` e `WEEKLY_QUESTS` hanno ID intero auto-incrementale, nome obbligatorio, descrizione facoltativa, `progression_required` obbligatorio con default `1` e `is_deleted` obbligatorio con default `false`. I rispettivi `CHECK` impongono `progression_required > 0`. La cancellazione logica non elimina definizioni o progressi e non attiva azioni FK. Avanzamento, riscossione e gestione dei progressi dopo la cancellazione logica restano da definire.

**Progressi.** `DAILY_REWARDS` e `WEEKLY_REWARDS` hanno PK `(id_quest, id_user)`, con FK al catalogo pertinente e a `USERS.id`: una riga per utente/missione nel periodo corrente. `progression_missing` è obbligatorio senza default; il backend lo inizializza dal `progression_required` della missione e lo decrementa fino a zero. `quest_completed`, obbligatorio con default `false`, viene mantenuto coerente dal backend. Nessuna FK copia automaticamente il progresso e nessun `CHECK` garantisce questa coerenza.

**Riscossione.** Entrambe le tabelle hanno `reward_claimed` booleano obbligatorio con default `false`: una sola riscossione per periodo, senza contatore. Il backend verifica completamento e flag ancora falso e aggiorna inventario e flag nella stessa transazione, proteggendo dalle richieste concorrenti. `reward_token_quantity` è intero obbligatorio con default `0`; il settimanale aggiunge `reward_pack_quantity` con lo stesso tipo e default. Quantità, configurazione dei premi e pacchetto settimanale da attribuire restano da definire; non è presente una FK al pacchetto premio.

La risorsa accreditata da `reward_token_quantity` deve essere definita esplicitamente rispetto ai tre saldi dell'inventario. Il campo conserva una sola quantità generica, senza selettore della risorsa o quantità separate per Scaglie, Nuclei Rift e Rotami; il modello corrente non esprime implicitamente un premio in più risorse.

**Reset.** Il backend svuota i progressi giornalieri e settimanali al cambio di periodo, coordinandosi con avanzamenti e riscossioni; non svuota i cataloghi. Ora giornaliera e giorno/ora settimanali UTC sono da definire. Non sono conservati progressi o riscossioni dei periodi precedenti. Modifiche ai requisiti durante il periodo, eventi di avanzamento e recupero dopo guasto restano aperti.

### Storico battaglie

```mermaid
erDiagram
    BATTLE_HISTORY {
        int id PK "NOT NULL; auto-incremento"
        int player1_id FK "NOT NULL"
        int player2_id FK "NOT NULL"
        int winner_id FK "NULL ammesso"
        jsonb deck_player1 "NOT NULL"
        jsonb deck_player2 "NOT NULL"
        timestamptz battle_date "NOT NULL; default now()"
        int ranking_reward "NULL ammesso"
    }
```

**Partecipanti ed esito.** `BATTLE_HISTORY` ha ID intero auto-incrementale, `player1_id` e `player2_id` obbligatori, `winner_id` nullable e FK a `USERS.id`. Vincitore nullo significa pareggio; il `CHECK` ammette un vincitore non nullo solo fra i due partecipanti. La diversità e la validità dei partecipanti sono verificate dal backend. `battle_date` è obbligatoria con default `now()`.

**Punteggio del primo giocatore.** `ranking_reward` è un intero nullable. Un valore non nullo è la variazione con segno, anche zero, applicata soltanto a `player1_id`, indipendentemente dal vincitore. `player2_id` non riceve variazioni per questa battaglia. Nelle amichevoli il valore è `NULL` e non si modifica il punteggio. Esito e aggiornamento di `USERS.ranking_points` del primo giocatore appartengono alla stessa transazione; le formule restano da definire.

**Fotografie dei mazzi.** `deck_player1` e `deck_player2` sono JSONB obbligatori, senza FK ai mazzi correnti. Devono preservare la composizione usata, le arti selezionate e i dati necessari a interpretare la partita dopo cambiamenti del catalogo. Contratto definitivo e regole da storicizzare restano da definire. Non sono modellati una tabella delle sfide attive, log dei round, eventi di combattimento o una chiave di idempotenza della partita: la sola PK auto-incrementale non impedisce di registrare due volte la stessa partita.

### Sistema di scambi e negoziazioni

```mermaid
erDiagram
    ORIGINAL_ANNOUNCES {
        int id PK "NOT NULL; auto-incremento"
        int publisher_id FK "NOT NULL"
        timestamptz created_at "NOT NULL; default now()"
        timestamptz expires_at "NOT NULL; default now() + interval '2 days'"
        varchar status "NOT NULL"
        boolean is_private "NOT NULL"
        boolean is_negotiable "NOT NULL"
        jsonb original_p_cards_offer "NOT NULL; default '[]'::jsonb"
        bigint original_p_token_offer "NOT NULL; default 0"
        jsonb original_r_cards_offer "NOT NULL; default '[]'::jsonb"
        bigint original_r_token_offer "NOT NULL; default 0"
    }
    CURRENT_NEGOTIATIONS {
        int id PK "NOT NULL; auto-incremento"
        int announce_id FK,UK "NOT NULL"
        int publisher_id FK "NOT NULL"
        int responder_id FK "NOT NULL"
        boolean is_private "NOT NULL"
        boolean is_negotiable "NOT NULL"
        jsonb current_p_cards_offer "NOT NULL; default '[]'::jsonb"
        bigint current_p_token_offer "NOT NULL; default 0"
        jsonb current_r_cards_offer "NOT NULL; default '[]'::jsonb"
        bigint current_r_token_offer "NOT NULL; default 0"
        bigint offer_version "NOT NULL; default 1"
        boolean p_acceptance "NOT NULL; default false"
        boolean r_acceptance "NOT NULL; default false"
    }
    TRADES_COMPLETED {
        int id PK "NOT NULL; auto-incremento"
        int announce_id UK "NOT NULL"
        boolean is_private "NOT NULL"
        int publisher_id FK "NOT NULL"
        int responder_id FK "NOT NULL"
        jsonb final_p_cards_offer "NOT NULL; default '[]'::jsonb"
        bigint final_p_token_offer "NOT NULL; default 0"
        jsonb final_r_cards_offer "NOT NULL; default '[]'::jsonb"
        bigint final_r_token_offer "NOT NULL; default 0"
        timestamptz created_at "NOT NULL; default now()"
        timestamptz completed_at "NOT NULL; default now()"
    }
    TRADE_TOKEN_RESERVATIONS {
        int negotiation_id PK,FK "NOT NULL"
        int id_user PK,FK "NOT NULL"
        bigint offer_version "NOT NULL"
        bigint token_amount "NOT NULL"
        timestamptz created_at "NOT NULL; default now()"
        timestamptz expires_at "NOT NULL"
    }
    TRADE_CARD_RESERVATIONS {
        int negotiation_id PK,FK "NOT NULL"
        int id_user PK,FK "NOT NULL"
        int id_card PK,FK "NOT NULL"
        int id_card_art PK,FK "NOT NULL"
        bigint offer_version "NOT NULL"
        int quantity "NOT NULL"
        timestamptz created_at "NOT NULL; default now()"
        timestamptz expires_at "NOT NULL"
    }
    ORIGINAL_ANNOUNCES ||..o| CURRENT_NEGOTIATIONS : "announce_id -> id"
    CURRENT_NEGOTIATIONS ||--o{ TRADE_TOKEN_RESERVATIONS : "negotiation_id -> id"
    CURRENT_NEGOTIATIONS ||--o{ TRADE_CARD_RESERVATIONS : "negotiation_id -> id"
```

**Offerte.** `P` è il pubblicatore e `R` il rispondente. Ogni lato descrive ciò che darà all'altro; `original_r_*` è la richiesta iniziale del pubblicatore. Tutti i campi carte sono JSONB obbligatori con default `[]`, costituiti da oggetti `{cardId, cardArtId, quantity}`: ID interi di carta e arte, quantità positiva e una sola voce per coppia. Gli importi sono `bigint` obbligatori con default `0`. Il backend controlla struttura, quantità, importi non negativi, appartenenza dell'arte e disponibilità. Le FK non validano gli identificativi annidati. Non è prevista una sostituzione implicita dell'arte richiesta.

Su conferma dell’utente del **2026-11-27**, `*_token_offer` e `token_amount` rappresentano Scaglie (`cobalt_shards`); i nomi SQL restano invariati. Nuclei Rift e Rotami sono risorse distinte. `ReservationReader` e `DebitService` sono condivisi con F03, senza nuova migrazione F06. Gli importi di offerta e hold restano `bigint`, mentre i saldi sono `int`: gli aggiornamenti devono rispettare il dominio dei saldi.

**Annuncio pubblico.** `ORIGINAL_ANNOUNCES` conserva proposta iniziale immutabile, pubblicatore, flag e scadenza a due giorni. Pubblicare crea `PUBLISHED` e non crea hold o una trattativa. La disponibilità può cambiare prima della risposta: sarà verificata sotto lock quando occorre prenotare. La scadenza non viene rinnovata.

**Avvio e richiesta privata.** L'avvio pubblico acquisisce un annuncio ancora pubblicato e valido, crea una sola `CURRENT_NEGOTIATIONS` e imposta `PENDING` nella stessa transazione. Sull'originale, versione `1`: prenota il lato uscente del pubblicatore prima di porre `p_acceptance = true`; `r_acceptance` resta falso. Un'accettazione diretta del rispondente può prenotare entrambi e completare nello stesso commit. La prima controproposta, se negoziabile, compone avvio e modifica: stato finale versione `2`, entrambi i flag falsi e nessun hold. Il consenso all'originale non passa alla controproposta. Una richiesta privata verso un amico accettato crea annuncio `PENDING`, trattativa versione `1` e hold del pubblicatore atomicamente; non compare nel marketplace.

**Versione, modifiche e consenso.** `CURRENT_NEGOTIATIONS.announce_id` è obbligatorio e univoco. Partecipanti e flag sono copie mantenute coerenti dal backend; i partecipanti devono essere distinti. Le accettazioni hanno default `false`. Accettare richiede la versione attesa e riserva esattamente l'offerta uscente di quel partecipante prima di impostarne il flag. Una modifica autorizzata rilascia tutti gli hold di entrambe le parti, incrementa `offer_version` e azzera entrambi i flag nella stessa transazione. La proposta modificata non conserva prenotazioni e richiede nuovi consensi; se la transazione fallisce, resta intatto tutto lo stato precedente. Un'offerta vuota può essere accettata senza record di prenotazione: il flag rappresenta il consenso.

**Hold di token e copie.** `TRADE_TOKEN_RESERVATIONS` ha PK `(negotiation_id, id_user)`, FK alla trattativa con cascata e al proprietario tramite `INVENTORY.id_user`. Contiene una riga soltanto per un importo positivo. `TRADE_CARD_RESERVATIONS` ha PK `(negotiation_id, id_user, id_card, id_card_art)`, FK a trattativa con cascata, utente e coppia `CARDS_ARTS.(id_card, id_art)`. Non riferisce la riga volatile di `COLLECTIONS`. Versione corrente, partecipante, proprietà, quantità, disponibilità aggregata e scadenza uguale a quella dell'annuncio sono invarianti applicative. Un lato non accettato non conserva hold. Tutti gli hold appartengono a una trattativa esistente; non ci sono prenotazioni di sola pubblicazione.

**Chiusura.** Decisione dell’utente del **2026-11-30**, implementata con sola verifica sintattica Java, senza test applicativi: un’[operazione dedicata](../scambi-mercato.md#regolamento-delle-risorse-prenotate) valida entrambe le uscite e tutti gli hold vivi allo stesso cutoff prima degli accrediti. Per ogni partecipante `otherReserved = totalLiveReserved - thisTradeReserved` e `balanceBefore - outgoingAmount >= otherReserved`; le entrate non finanziano le uscite. `DebitService` resta per spese ordinarie: non si eliminano gli hold per poi chiamarlo con la trattativa accettata ancora attiva. Il secondo consenso valido verifica offerte e hold esatti, consuma le proprie prenotazioni, trasferisce carte e token applicando la regola di possesso e scambiabilità delle copie descritta sopra, registra `TRADES_COMPLETED`, imposta `COMPLETED` ed elimina la trattativa con un solo commit. Le risorse ricevute non finanziano preventivamente quelle uscenti. Rifiuto, annullamento e scadenza rilasciano tutti gli hold senza trasferimenti; il cleanup account li rilascia prima di eliminare gli aperti coinvolti. L’invalidazione forzata del catalogo resta esclusa dalla prima versione. Un rifiuto pubblico prima della scadenza può ripubblicare l'originale senza hold e senza proroga, eliminando la trattativa; quello privato chiude con `CANCELLED`. Se il cutoff ha raggiunto la scadenza si usa `EXPIRED`. Solo il pubblicatore annulla l'annuncio; entrambi i partecipanti possono rifiutare la trattativa. Il backend deve rilasciare o consumare gli hold attivi prima di eliminare possesso; la cascata dalla trattativa è una garanzia aggiuntiva, non la transizione applicativa.

**Scadenza e pulizia.** Sono ammessi `PUBLISHED`, `PENDING`, `EXPIRED`, `COMPLETED`, `CANCELLED`. Nuovi avvii, modifiche, consensi e completamenti richiedono `expires_at > cutoff`; all'uguaglianza l'annuncio è scaduto. Rifiuto o annullamento di un aperto scaduto rilasciano gli hold e lo portano a `EXPIRED`; il cleanup account elimina invece gli aperti coinvolti indipendentemente dal TTL. Gli hold scaduti non riducono la disponibilità anche se la pulizia è in ritardo. La pulizia chiude le trattative prima di eliminare gli annunci e non riapre stati terminali. Frequenza e lotti dell’eventuale pulizia periodica restano da definire; aggregazioni statistiche non sono obbligatorie e lo storico completato non ha job di cancellazione. Non esistono un registro di aggregazione o una data di annullamento.

**Storico e servizi separati.** `TRADES_COMPLETED.id` è auto-incrementale; `announce_id` è l'intero storico originale, obbligatorio univoco senza FK all'annuncio, non un nuovo ID generato. Lo storico sopravvive alla pulizia dell'annuncio. Offre la fotografia finale con carta/arte/quantità, ma non revisioni intermedie o un registro dei movimenti. Le FK agli utenti restano: il soft delete non elimina lo storico, che non ha scadenza o job di cancellazione. Anonimizzazione fisica resta fuori dal perimetro corrente. Eliminare una trattativa privata non conclusa rimuove il riferimento al destinatario. Messaggi, notifiche e FrontEnd sono rinviati; non si introducono tabelle, endpoint o meccanismi di consegna per essi.

### Protocollo transazionale comune

F03 acquisto è implementato dal **2026-11-27** con guard della definizione del pacchetto, utente esclusivo, inventario e possesso; i tentativi sono `NOWAIT` per evitare attese inverse rispetto all’apertura. Il [contratto canonico](../acquisto-pacchetti.md#acquisto-pacchetti-contratto-http) precisa ordine, errori e servizi condivisi. Dal **2026-11-30**, il guard globale e i lock non attendenti comuni sono implementati nei servizi esistenti; V18 resta invariata. Le sei mutazioni HTTP F06 e il regolamento dedicato sono disponibili; cleanup account resta da implementare. Protezione catalogo restrittiva implementata; queste scritture hanno soltanto verifica sintattica Java, senza test. [Componenti, adozione e verifiche](../scambi-mercato.md#infrastruttura-lock-e-validazioni-del-2026-11-30).

Ogni scrittore di saldo, collezione, hold e composizione deve applicare lo stesso ordine dei lock. Le prenotazioni persistenti sono record fra richieste; i lock durano soltanto una transazione breve.

1. Acquisire il guard catalogo: advisory lock PostgreSQL di transazione, condiviso per usare le definizioni o esclusivo per modificarle, sulla stessa chiave dedicata in tutti i processi e distinta dai guard F07. Primitiva approvata e implementata su richiesta dell’utente il **2026-11-30**; coppia fissa `(1806, 0)`, con `pg_try_advisory_xact_lock_shared` per uso e `pg_try_advisory_xact_lock` per modifiche. Lock righe F06 `FOR UPDATE NOWAIT` in ordine; indisponibilità produce rollback e `503 TEMPORARILY_UNAVAILABLE`, senza retry o nuovi timeout applicativi configurabili. L’adozione deve coinvolgere tutti i servizi; i flussi `NOWAIT` F03 richiedono verifica esplicita dell’ordine e variante non bloccante dove necessaria. Nessun lock resta aperto per chiamate remote o attese umane; lo snapshot PvE corrente resta `REPEATABLE READ`.
2. Bloccare le righe stabili `USERS` dei partecipanti in ordine numerico crescente di `id`, per esempio con `SELECT ... FOR UPDATE NOWAIT`. Questo protegge anche righe di inventario, collezione o prenotazione ancora assenti.
3. Se coinvolti, acquisire nell'ordine mazzi, annunci e trattative per ID crescente, poi dettagli di inventario, collezione e hold in ordine deterministico.
4. Usare letture aggiornate dopo i lock, con transazioni `READ COMMITTED`; rileggere stato, partecipanti, versione, disponibilità e scadenza. Se emerge un partecipante non bloccato, annullare con `503` senza acquisizioni fuori ordine o retry automatici.
5. Ricavare il cutoff dall'orologio del database dopo l'attesa dei lock, usando `clock_timestamp()`. Nessun istante del client autorizza l'operazione.
6. Applicare tutti gli effetti atomici e committare, oppure eseguire rollback completo. Timeout e deadlock richiedono rollback; su scelta dell’utente del 2026-11-30 F06 non aggiunge retry automatici o workflow di recovery. Non mantenere lock in attesa di decisioni umane.

Per ciascun utente, con somme vuote pari a zero:

```text
// Monetary F06 holds reserve Scaglie, as confirmed on 2026-11-27.
reservedAmount = SUM(token_amount WHERE id_user = userId AND expires_at > cutoff)
spendableAmount = cobaltShards(userId) - reservedAmount

reservedCopies = SUM(quantity WHERE id_user = userId
                     AND id_card = cardId AND id_card_art = artId
                     AND expires_at > cutoff)
tradableCopies = tradable_replica - reservedCopies
```

`cobaltShards(userId)` indica il saldo `inventory.cobalt_shards`, non una funzione SQL. La somma degli hold riduce soltanto la disponibilità delle Scaglie; Nuclei Rift e Rotami non sono coinvolti. Si contano tutti gli hold non scaduti. Incoerenze di versione, partecipante o offerta bloccano l'operazione; non si ignorano righe anomale per liberare risorse. Prenotare non addebita i contatori. Al completamento si consumano i propri hold e si preserva la copertura di quelli altrui, evitando un doppio addebito della propria prenotazione.

Un consenso già presente sulla stessa versione verifica flag e hold senza produrre nuove righe; una versione superata è rifiutata. Questi sono controlli dello stato della trattativa, non un sottosistema di deduplicazione delle richieste. Su scelta dell’utente del **2026-11-30** sono esclusi per F06 chiavi di idempotenza, deduplicazione delle creazioni, retry automatici e workflow di recovery; due creazioni identiche riuscite sono annunci distinti. F03 mantiene le esclusioni già confermate per gli acquisti; eventuale idempotenza delle partite resta distinta. Contratto HTTP, stringhe decimali per `bigint`, limiti e filtri F06 sono definiti su delega nel [contratto canonico](../scambi-mercato.md#endpoint-necessari); tutte le sei mutazioni HTTP e il regolamento dedicato sono implementati; cleanup account resta da completare. Infrastruttura e validazioni comuni sono disponibili.

La prima versione F06 usa la politica catalogo restrittiva descritta sopra: si rifiutano sotto guard esclusivo i riferimenti aperti non scaduti, comprese le carte soltanto richieste nei pubblici senza trattativa. Nuove offerte controllano il catalogo sotto guard condiviso. Invalidazione forzata, conversione per lotti e riparazione automatica dei mazzi sono rinviate. Le riduzioni ordinarie devono preservare copie e Scaglie prenotate da altri scambi.

### Vincoli SQL e indici

I diagrammi riportano PK, FK, unicità delle colonne, default e auto-incremento. I controlli SQL di riga sono i seguenti; non sostituiscono i controlli aggregati del backend.

| Tabella | CHECK | Nome |
| --- | --- | --- |
| ROUND_CONFIGURATIONS | `round_number > 0` | `round_configurations_round_number_check` |
| ROUND_CONFIGURATIONS | `max_card_energy > 0` | `round_configurations_max_card_energy_check` |
| ROUND_CONFIGURATIONS | `max_round_power > 0` | `round_configurations_max_round_power_check` |
| ROUND_CONFIGURATIONS | `max_cards > 0` | `round_configurations_max_cards_check` |
| NOTIFICATIONS | `status IN ('new', 'read', 'archived')` | `notifications_status_check` |
| COLLECTIONS | `owned_replica > 0` | `collections_owned_replica_check` |
| COLLECTIONS | `tradable_replica >= 0 AND tradable_replica <= owned_replica` | `collections_tradable_replica_check` |
| PACKS | `mercy_threshold IS NULL OR mercy_threshold > 0` | `packs_mercy_threshold_check` |
| USER_MERCY | `mercy_counter >= 0` | `user_mercy_counter_check` |
| INVENTORY_PACKS | `item_quantity > 0` | `inventory_packs_item_quantity_check` |
| BATTLE_HISTORY | `winner_id IN (player1_id, player2_id)` | `battle_history_winner_check` |
| DAILY_QUESTS | `progression_required > 0` | `daily_quests_progression_required_check` |
| WEEKLY_QUESTS | `progression_required > 0` | `weekly_quests_progression_required_check` |
| FACTION_ADVANTAGES | `id_advantaged_faction <> id_disadvantaged_faction` | `faction_advantages_distinct_factions_check` |
| FRIENDSHIPS | `user_a_id < user_b_id` | `friendships_ordered_pair_check` |
| FRIENDSHIPS | `requested_by IN (user_a_id, user_b_id)` | `friendships_requester_check` |
| FRIENDSHIPS | `status IN ('pending', 'accepted')` | `friendships_status_check` |
| FRIENDSHIPS | `(status = 'pending' AND accepted_at IS NULL) OR (status = 'accepted' AND accepted_at IS NOT NULL)` | `friendships_acceptance_check` |
| ORIGINAL_ANNOUNCES | `status IN ('PUBLISHED', 'PENDING', 'EXPIRED', 'COMPLETED', 'CANCELLED')` | `original_announces_status_check` |

L'unicità composta aggiuntiva di `CARDS_ARTS.(id_card, id_art)` sostiene le FK carta/arte. Gli indici non univoci dichiarati sono: `ORIGINAL_ANNOUNCES(expires_at)`; `TRADE_TOKEN_RESERVATIONS(id_user, expires_at)` e `(expires_at)`; `TRADE_CARD_RESERVATIONS(id_user, id_card, id_card_art, expires_at)` e `(expires_at)`. Le tre FK di amicizia hanno cascata dalla cancellazione fisica dell'utente; entrambe le FK `negotiation_id` degli hold hanno cascata dalla trattativa. Le altre relazioni non dichiarano una cascata.

### Limiti e decisioni aperte

- **Distribuzione e dati esistenti.** Questa versione aggiorna il modello e la specifica, senza eseguire SQL o migrazioni. Una base già popolata richiede una mappatura coerente dei vecchi ID verso gli interi, comprese tutte le FK, gli identificativi storici e quelli dentro i JSON, il riordinamento delle coppie di amicizia secondo i nuovi ID e l'allineamento delle sequenze. Non è una conversione ottenibile sostituendo soltanto il tipo della colonna.
- **Controlli applicativi.** Esistenza dell'inventario per ogni utente, email normalizzate, proprietà, composizioni aggregate, disponibilità e transizioni non sono garantite dalle sole PK/FK. Non sono introdotti trigger o servizi già implementati.
- **Contratti JSON.** JSONB valida la sintassi JSON; non impone forma, chiavi, quantità, unicità interna o riferimenti ai cataloghi. Filtri, slot, fotografie e dati storici definitivi restano da completare.
- **Mazzi e gioco.** Definire valori iniziali delle configurazioni, minimi e limiti di gioco aggiuntivi, regole di `EQUIPMENT`, riutilizzo delle copie in più mazzi e riparazione dopo trasferimenti. Le copie prenotate restano giocabili su decisione dell’utente del 2026-11-30. Un flag di matchmaking non certifica la validità.
- **Risorse economiche.** `cobalt_shards`, `rift_cores` e `scraps` sono saldi distinti `int` con default `0`. Prezzi F03 e importi monetari F06 usano Scaglie; definire altre trasferibilità, conversioni e corrispondenza delle ricompense; gli hold attuali non distinguono la risorsa. Condizioni e quantità di recupero dei Rotami dai doppioni restano aperte.
- **Negozio.** Il prezzo è conservato in `PACKS.pack_price`, in Scaglie; ogni pacchetto rappresenta la propria offerta. Contratto d’acquisto F03 implementato senza nuova migrazione, con addebito e lettore hold condivisi. Importi e seed da definire; l’apertura usa già filtri cumulativi, rifiuta filtri vuoti ed estrae artwork indipendenti per slot. Nessun aggiornamento automatico delle anteprime dopo modifiche al catalogo.
- **Mercy e apertura.** La progressione avviene sulle aperture del pacchetto corrispondente e si resetta a ogni pesca della rarità richiesta o superiore. Rarità nullable configurata in `PACKS`; ordine delle quattro rarità e sostituzione dell’ultimo slot implementati. Valori del seed in definizione. Il [contratto F03 implementato](../acquisto-pacchetti.md#Inventario%20e%20apertura%20differita%3A%20contratto%20HTTP) usa un lock non attendente su `inventory_packs`, lotto atomico e risposta diretta dopo commit. Su richiesta di Chiampo non sono previsti registro delle pescate, persistenza dei risultati, chiavi di richiesta o recupero. L’apertura riusa V13/V14 senza nuove tabelle.
- **Missioni.** Definire eventi di avanzamento, configurazione e pacchetto premio, modifiche dei requisiti nel periodo, effetti della cancellazione logica e orari di reset UTC con coordinamento delle riscossioni.
- **Autenticazione e conservazione.** Il contratto F01 definisce algoritmi e cicli dei token di sessione e recupero, account ammessi e pulizie senza conservazione; invio email e frontend del recupero restano da implementare. F13 conferma i permessi identici di `USER` e `ADMIN` sulle proprie relazioni, la pulizia applicativa delle amicizie al soft delete e il coordinamento con F06 per scambi aperti e storico completato conservato. Confine atomico e scoperta/lock/rilettura del cleanup F01/F06/F13 approvati il 2026-11-30, non implementati; lock minimi non attendenti definiti e storico conservato senza job di cancellazione; presentazione dell’account eliminato rinviata al FrontEnd, retry e workflow di recovery F06 esclusi; matrice dei permessi delle altre funzionalità e conservazione/anonimizzazione degli altri dati. Le FK possono impedire cancellazioni fisiche; solo amicizie e hold hanno le cascate dichiarate nel modello completo.
- **Scambi e operatività.** Configurazione lock minima definita il 2026-11-30, senza retry o timeout applicativi aggiuntivi. Cleanup account sincrono elimina gli aperti e mantiene lo storico senza aggregazioni obbligatorie; l’eventuale pulizia periodica degli scaduti resta distinta. HTTP, limiti e filtri sono definiti; copie prenotate giocabili e scrittura scambiabilità disponibile nel PATCH F04 della propria variante dal 2026-12-07. V18 è implementata e verificata sulla catena locale; coordinare e verificare le versioni intermedie dei colleghi prima del deploy. Messaggi/notifiche e FrontEnd rinviati.
- **Battaglie.** Definire formule di punteggio del primo giocatore, formato degli snapshot e politica di conservazione. Sfide attive, resoconti per round, log e idempotenza della partita richiedono un contratto ulteriore e non sono strutture già presenti.
- **Conversione in frammenti.** Definire tassi, rappresentazione della risorsa, lotti e ripresa dopo guasto; l'inattività di un'espansione non equivale alla cancellazione logica.
- **Prestazioni.** Gli indici dichiarati supportano chiavi e ricerche di disponibilità/scadenza. Altri indici e dimensionamento richiedono carichi e misure effettivi; non sono state eseguite prove applicative o di prestazioni.
