package webapp.trade;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MultiValueMap;
import tools.jackson.databind.json.JsonMapper;
import webapp.card.CardSearchSql;
import webapp.economy.ReservationValidationService;
import static webapp.trade.TradeViews.*;

/** A database cutoff and one MVCC snapshot cover visibility, count, page and all reservation checks. */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class TradeReadService {
    private static final String EFFECTIVE_STATUS = "CASE WHEN a.status IN ('PUBLISHED','PENDING') AND a.expires_at <= :cutoff THEN 'EXPIRED' ELSE a.status END";
    private static final String ANNOUNCEMENTS = " FROM original_announces a LEFT JOIN current_negotiations n ON n.announce_id = a.id ";
    private static final String NEGOTIATIONS = " FROM current_negotiations n JOIN original_announces a ON a.id = n.announce_id ";
    private final JdbcClient jdbc;
    private final ReservationValidationService reservations;
    private final JsonMapper json;
    public TradeReadService(JdbcClient jdbc, ReservationValidationService reservations, JsonMapper json) {
        this.jdbc = jdbc;
        this.reservations = reservations;
        this.json = json;
    }
    private OffsetDateTime cutoff() { return jdbc.sql("SELECT clock_timestamp()").query(OffsetDateTime.class).single(); }

    public Page<AnnouncementView> announcements(int user, MultiValueMap<String, String> values) {
        String scope = values.getFirst("scope");
        boolean mine = "mine".equals(scope);
        var allowed = new ArrayList<>(List.of("scope", "page", "size", "direction", "sort", "isNegotiable",
                "offeredCardId", "offeredCardArtId", "requestedCardId", "requestedCardArtId",
                "offeredScaglieMin", "offeredScaglieMax", "requestedScaglieMin", "requestedScaglieMax"));
        allowed.addAll(mine ? List.of("status", "isPrivate") : List.of("publisherId"));
        var q = new TradeQuery(values, allowed.toArray(String[]::new));
        if (q.choice("scope", null, "mine", "marketplace") == null) throw TradeFailure.query();
        var sql = new Search(q);
        sql.params.put("cutoff", cutoff());
        if (mine) {
            sql.add("a.publisher_id = :user", "user", user);
            sql.equal(EFFECTIVE_STATUS, "status", q.choice("status", null, "PUBLISHED", "PENDING", "EXPIRED", "COMPLETED", "CANCELLED"));
            sql.equal("a.is_private", "isPrivate", q.bool("isPrivate"));
        } else {
            sql.where.add("NOT a.is_private AND a.status = 'PUBLISHED' AND a.expires_at > :cutoff");
            sql.equal("a.publisher_id", "publisherId", q.integer("publisherId", 1));
        }
        sql.equal("a.is_negotiable", "isNegotiable", q.bool("isNegotiable"));
        offerFilter(sql, q, "offered", "p");
        offerFilter(sql, q, "requested", "r");
        String sort = q.choice("sort", "createdAt", "createdAt", "expiresAt");
        sql.order = (sort.equals("createdAt") ? "a.created_at" : "a.expires_at") + " " + q.direction("desc") + ", a.id ASC";
        return page("a.*, n.id AS negotiation_id, " + EFFECTIVE_STATUS + " AS effective_status", ANNOUNCEMENTS, sql, this::announcement);
    }

    private void offerFilter(Search sql, TradeQuery q, String prefix, String side) {
        String card = prefix + "CardId", art = prefix + "CardArtId";
        q.requires(art, card);
        Integer cardId = q.integer(card, 1), artId = q.integer(art, 1);
        if (cardId != null) {
            sql.add("EXISTS (SELECT 1 FROM jsonb_array_elements(a.original_" + side + "_cards_offer) item WHERE (item->>'cardId')::int = :" + card
                    + (artId == null ? "" : " AND (item->>'cardArtId')::int = :" + art) + ")", card, cardId);
            if (artId != null) sql.params.put(art, artId);
        }
        Long min = q.money(prefix + "ScaglieMin"), max = q.money(prefix + "ScaglieMax");
        if (min != null && max != null && min > max) throw TradeFailure.query();
        sql.compare("a.original_" + side + "_token_offer", ">=", prefix + "ScaglieMin", min);
        sql.compare("a.original_" + side + "_token_offer", "<=", prefix + "ScaglieMax", max);
    }

    public AnnouncementView announcement(int user, int id) {
        var params = Map.<String, Object>of("user", user, "id", id, "cutoff", cutoff());
        return jdbc.sql("SELECT a.*, n.id AS negotiation_id, " + EFFECTIVE_STATUS + " AS effective_status" + ANNOUNCEMENTS + """
                WHERE a.id = :id AND (a.publisher_id = :user
                    OR (a.status = 'PENDING' AND a.expires_at > :cutoff AND n.responder_id = :user)
                    OR (NOT a.is_private AND a.status = 'PUBLISHED' AND a.expires_at > :cutoff))
                """).params(params).query(this::announcement).optional().orElseThrow(() -> missing("ANNOUNCEMENT"));
    }

    public Page<NegotiationView> negotiations(int user, MultiValueMap<String, String> values) {
        var q = new TradeQuery(values, "scope", "page", "size", "sort", "direction", "role", "counterpartyId", "isPrivate", "awaitingMyAcceptance");
        requireMine(q);
        var sql = new Search(q);
        sql.params.put("cutoff", cutoff());
        sql.add("(n.publisher_id = :user OR n.responder_id = :user)", "user", user);
        sql.where.add("a.status = 'PENDING' AND a.expires_at > :cutoff");
        String role = q.choice("role", null, "publisher", "responder");
        if (role != null) sql.where.add("n." + (role.equals("publisher") ? "publisher_id" : "responder_id") + " = :user");
        sql.equal("CASE WHEN n.publisher_id = :user THEN n.responder_id ELSE n.publisher_id END", "counterpartyId", q.integer("counterpartyId", 1));
        sql.equal("n.is_private", "isPrivate", q.bool("isPrivate"));
        Boolean awaiting = q.bool("awaitingMyAcceptance");
        sql.equal("CASE WHEN n.publisher_id = :user THEN n.p_acceptance ELSE n.r_acceptance END", "accepted", awaiting == null ? null : !awaiting);
        String sort = q.choice("sort", "expiresAt", "expiresAt", "announcementId");
        sql.order = (sort.equals("expiresAt") ? "a.expires_at" : "n.announce_id") + " " + q.direction("asc") + ", n.id ASC";
        return page("n.*, a.expires_at, " + EFFECTIVE_STATUS + " AS effective_status", NEGOTIATIONS, sql, this::negotiation);
    }
    public NegotiationView negotiation(int user, int id) {
        return jdbc.sql("SELECT n.*, a.expires_at, " + EFFECTIVE_STATUS + " AS effective_status" + NEGOTIATIONS
                + " WHERE n.id = :id AND (n.publisher_id = :user OR n.responder_id = :user)")
                .param("cutoff", cutoff()).param("user", user).param("id", id).query(this::negotiation)
                .optional().orElseThrow(() -> missing("NEGOTIATION"));
    }

    public Page<CompletedTradeView> trades(int user, MultiValueMap<String, String> values) {
        var q = new TradeQuery(values, "scope", "page", "size", "sort", "direction", "counterpartyId", "isPrivate", "completedFrom", "completedTo");
        requireMine(q);
        var sql = new Search(q);
        sql.add("(t.publisher_id = :user OR t.responder_id = :user)", "user", user);
        sql.equal("CASE WHEN t.publisher_id = :user THEN t.responder_id ELSE t.publisher_id END", "counterpartyId", q.integer("counterpartyId", 1));
        sql.equal("t.is_private", "isPrivate", q.bool("isPrivate"));
        var from = q.date("completedFrom");
        var to = q.date("completedTo");
        if (from != null && to != null && from.isAfter(to)) throw TradeFailure.query();
        sql.compare("t.completed_at", ">=", "completedFrom", from == null ? null : from.atOffset(ZoneOffset.UTC));
        sql.compare("t.completed_at", "<=", "completedTo", to == null ? null : to.atOffset(ZoneOffset.UTC));
        q.choice("sort", "completedAt", "completedAt");
        sql.order = "t.completed_at " + q.direction("desc") + ", t.id ASC";
        return page("t.*", " FROM trades_completed t ", sql, this::trade);
    }
    public CompletedTradeView trade(int user, int id) {
        return jdbc.sql("SELECT * FROM trades_completed WHERE id = :id AND (publisher_id = :user OR responder_id = :user)")
                .param("id", id).param("user", user).query(this::trade).optional().orElseThrow(() -> missing("TRADE"));
    }

    public TradeAvailabilityView availability(int user) {
        var cutoff = cutoff();
        var available = reservations.validate(user, cutoff);
        long reserved = available.reservations().scaglie();
        return new TradeAvailabilityView(Long.toString(available.scaglie() + reserved), Long.toString(reserved),
                Long.toString(available.scaglie()), cutoff.toInstant());
    }

    public Page<TradableCardView> cards(int principal, int owner, MultiValueMap<String, String> values) {
        var q = new TradeQuery(values, "page", "size", "sort", "direction", "cardId", "cardArtId", "name", "faction", "rarity", "type", "expansion", "artCode");
        var sql = new Search(q);
        q.requires("cardArtId", "cardId");
        sql.equal("co.id_card", "cardId", q.integer("cardId", 1));
        sql.equal("co.id_card_art", "cardArtId", q.integer("cardArtId", 1));
        String name = q.text("name");
        if (name != null) sql.add("strpos(lower(c.name), lower(:name)) > 0", "name", name);
        for (var entry : Map.of("faction", "f", "rarity", "r", "type", "t", "expansion", "e").entrySet()) {
            String code = q.text(entry.getKey());
            if (code != null) sql.add("lower(" + entry.getValue() + ".code) = lower(:" + entry.getKey() + ")", entry.getKey(), code);
        }
        sql.equal("ca.art_code", "artCode", q.choice("artCode", null, "STANDARD", "EXTENDED_ART", "FULL_ART", "ALTERNATE_ART"));
        String sort = q.choice("sort", "name", "name", "cardId", "availableQuantity");
        sql.order = switch (sort) {
            case "cardId" -> "co.id_card";
            case "availableQuantity" -> "(co.tradable_replica - COALESCE(h.reserved, 0))";
            default -> "lower(c.name)";
        } + " " + q.direction("asc") + ", co.id_card ASC, co.id_card_art ASC";
        if (!jdbc.sql("SELECT EXISTS (SELECT 1 FROM users WHERE id = :id AND NOT is_deleted)").param("id", owner).query(Boolean.class).single()) throw missing("USER");
        var cutoff = cutoff();
        reservations.validate(owner, cutoff);
        sql.params.put("cutoff", cutoff);
        sql.add("co.id_user = :owner", "owner", owner);
        sql.where.add("NOT c.is_deleted AND co.tradable_replica - COALESCE(h.reserved, 0) > 0");
        String from = """
                FROM collections co JOIN cards c ON c.id = co.id_card
                JOIN cards_arts ca ON ca.id_card = co.id_card AND ca.id_art = co.id_card_art
                LEFT JOIN (SELECT id_card, id_card_art, sum(quantity) AS reserved
                    FROM trade_card_reservations WHERE id_user = :owner AND expires_at > :cutoff
                    GROUP BY id_card, id_card_art) h ON h.id_card = co.id_card AND h.id_card_art = co.id_card_art
                """ + CardSearchSql.REFERENCE_JOINS;
        return page("co.*, ca.art_code, ca.url_card_art, c.name, COALESCE(h.reserved, 0) AS reserved", from, sql,
                (r, i) -> new TradableCardView(r.getInt("id_card"), r.getInt("id_card_art"), r.getString("art_code"),
                        r.getString("url_card_art"), r.getString("name"), r.getInt("tradable_replica") - r.getInt("reserved"),
                        owner == principal ? r.getInt("owned_replica") : null,
                        owner == principal ? r.getInt("tradable_replica") : null,
                        owner == principal ? r.getInt("reserved") : null));
    }

    private <T> Page<T> page(String columns, String from, Search search, RowMapper<T> mapper) {
        String where = " WHERE " + String.join(" AND ", search.where);
        long total = jdbc.sql("SELECT count(*) " + from + where).params(search.params).query(Long.class).single();
        int count = Math.toIntExact(total);
        var params = new LinkedHashMap<>(search.params);
        params.put("limit", search.size);
        params.put("offset", (long) search.page * search.size);
        var items = jdbc.sql("SELECT " + columns + " " + from + where + " ORDER BY " + search.order + " LIMIT :limit OFFSET :offset")
                .params(params).query(mapper).list();
        return new Page<>(items, search.page, search.size, count, (int) ((total + search.size - 1) / search.size));
    }
    private AnnouncementView announcement(ResultSet r, int i) throws SQLException {
        return new AnnouncementView(r.getInt("id"), r.getInt("publisher_id"), time(r, "created_at"), time(r, "expires_at"),
                r.getString("effective_status"), r.getBoolean("is_private"), r.getBoolean("is_negotiable"),
                offer(r, "original_p"), offer(r, "original_r"), r.getObject("negotiation_id", Integer.class));
    }
    private NegotiationView negotiation(ResultSet r, int i) throws SQLException {
        return new NegotiationView(r.getInt("id"), r.getInt("announce_id"), r.getInt("publisher_id"), r.getInt("responder_id"),
                r.getBoolean("is_private"), r.getBoolean("is_negotiable"), time(r, "expires_at"), r.getString("effective_status"),
                Long.toString(r.getLong("offer_version")), offer(r, "current_p"), offer(r, "current_r"), r.getBoolean("p_acceptance"), r.getBoolean("r_acceptance"));
    }
    private CompletedTradeView trade(ResultSet r, int i) throws SQLException {
        return new CompletedTradeView(r.getInt("id"), r.getInt("announce_id"), r.getInt("publisher_id"), r.getInt("responder_id"),
                r.getBoolean("is_private"), time(r, "completed_at"), offer(r, "final_p"), offer(r, "final_r"));
    }
    private Offer offer(ResultSet r, String prefix) throws SQLException {
        return new Offer(List.of(json.readValue(r.getString(prefix + "_cards_offer"), CardOffer[].class)), Long.toString(r.getLong(prefix + "_token_offer")));
    }
    private static java.time.Instant time(ResultSet r, String column) throws SQLException { return r.getObject(column, OffsetDateTime.class).toInstant(); }
    private static TradeFailure missing(String kind) { return new TradeFailure(404, kind + "_NOT_FOUND", "The resource was not found."); }
    private static void requireMine(TradeQuery q) { if (q.choice("scope", null, "mine") == null) throw TradeFailure.query(); }
    private static final class Search {
        final List<String> where = new ArrayList<>();
        final Map<String, Object> params = new LinkedHashMap<>();
        final int page, size;
        String order;
        Search(TradeQuery q) { page = q.page(); size = q.size(); }
        void add(String predicate, String key, Object value) { where.add(predicate); params.put(key, value); }
        void equal(String column, String key, Object value) { compare(column, "=", key, value); }
        void compare(String column, String operator, String key, Object value) {
            if (value != null) add(column + " " + operator + " :" + key, key, value);
        }
    }
}
