package webapp.card;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;
import webapp.effect.CardEffectItem;

/** Reads cards not logically deleted and all their artwork variants with bounded queries. */
@Repository("cardApiCatalogRepository")
public class CardCatalogRepository {
    private final JdbcClient jdbc;
    private final JsonMapper json;

    @Autowired
    public CardCatalogRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public CardCatalogRepository(JdbcClient jdbc) {
        this(jdbc, JsonMapper.builder().build());
    }

    public long count(CardSearchCriteria criteria) {
        CardSearchSql.QueryParts query = CardSearchSql.build(criteria, null);
        var statement = jdbc.sql("SELECT COUNT(*) " + CardSearchSql.FROM_AND_JOINS + query.where());
        query.parameters().forEach(statement::param);
        return statement.query(Long.class).single();
    }

    public List<CardCatalogItem> findPage(CardSearchCriteria criteria) {
        CardSearchSql.QueryParts query = CardSearchSql.build(criteria, null);
        var statement = jdbc.sql("""
                SELECT c.id, c.name, c.energy_cost, c.value_atk, c.value_def, c.power,
                       f.id AS faction_id, f.code AS faction_code, f.name AS faction_name,
                       r.id AS rarity_id, r.code AS rarity_code, r.name AS rarity_name,
                       t.id AS type_id, t.code AS type_code, t.name AS type_name,
                       e.id AS expansion_id, e.code AS expansion_code, e.name AS expansion_name
                """ + CardSearchSql.FROM_AND_JOINS + query.where()
                + " ORDER BY " + query.orderBy() + " LIMIT :limit OFFSET :offset");
        query.parameters().forEach(statement::param);
        List<CardCatalogRow> rows = statement
                .param("limit", criteria.size())
                .param("offset", (long) criteria.page() * criteria.size())
                .query(CardCatalogRepository::mapCard)
                .list();
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Integer, List<CardArtwork>> artworks = findArtworks(rows.stream().map(CardCatalogRow::id).toList());
        Map<Integer, List<CardEffectItem>> effects = findEffects(rows.stream().map(CardCatalogRow::id).toList());
        return rows.stream()
                .map(row -> new CardCatalogItem(row.id(), row.name(), row.faction(), row.rarity(),
                        row.energyCost(), row.attack(), row.defense(), row.power(), row.type(),
                        row.expansion(), artworks.getOrDefault(row.id(), List.of()),
                        effects.getOrDefault(row.id(), List.of())))
                .toList();
    }

    public Optional<CardCatalogItem> findById(int cardId) {
        List<CardCatalogRow> rows = jdbc.sql("""
                SELECT c.id, c.name, c.energy_cost, c.value_atk, c.value_def, c.power,
                       f.id AS faction_id, f.code AS faction_code, f.name AS faction_name,
                       r.id AS rarity_id, r.code AS rarity_code, r.name AS rarity_name,
                       t.id AS type_id, t.code AS type_code, t.name AS type_name,
                       e.id AS expansion_id, e.code AS expansion_code, e.name AS expansion_name
                """ + CardSearchSql.FROM_AND_JOINS + """
                WHERE c.id = :cardId AND NOT c.is_deleted
                """)
                .param("cardId", cardId)
                .query(CardCatalogRepository::mapCard)
                .list();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        CardCatalogRow row = rows.getFirst();
        return Optional.of(new CardCatalogItem(row.id(), row.name(), row.faction(), row.rarity(),
                row.energyCost(), row.attack(), row.defense(), row.power(), row.type(), row.expansion(),
                findArtworks(List.of(cardId)).getOrDefault(cardId, List.of()),
                findEffects(List.of(cardId)).getOrDefault(cardId, List.of())));
    }

    private Map<Integer, List<CardArtwork>> findArtworks(List<Integer> cardIds) {
        Map<Integer, List<CardArtwork>> artworks = new HashMap<>();
        jdbc.sql("""
                SELECT id_card, id_art, art_code, url_card_art
                FROM cards_arts
                WHERE id_card IN (:cardIds)
                ORDER BY id_card, art_code
                """)
                .param("cardIds", cardIds)
                .query((row, rowNumber) -> Map.entry(row.getInt("id_card"),
                        new CardArtwork(row.getInt("id_art"), row.getString("art_code"),
                                row.getString("url_card_art"))))
                .list()
                .forEach(entry -> artworks.computeIfAbsent(entry.getKey(), ignored -> new ArrayList<>())
                        .add(entry.getValue()));
        return artworks;
    }

    private Map<Integer, List<CardEffectItem>> findEffects(List<Integer> cardIds) {
        Map<Integer, List<CardEffectItem>> effects = new HashMap<>();
        if (cardIds.isEmpty()) return effects;
        jdbc.sql("""
                SELECT ce.card_id, ce.id, ce.effect_id, e.code, e.description,
                       ce.parameters::text AS parameters, ce.execution_order
                FROM card_effects ce
                JOIN effects e ON e.id = ce.effect_id
                WHERE ce.card_id IN (:cardIds)
                ORDER BY ce.card_id, ce.execution_order
                """)
                .param("cardIds", cardIds)
                .query((row, rowNumber) -> Map.entry(row.getInt("card_id"),
                        new CardEffectItem(row.getInt("id"), row.getInt("effect_id"),
                                row.getString("code"), row.getString("description"),
                                json.readTree(row.getString("parameters")),
                                row.getInt("execution_order"))))
                .list()
                .forEach(entry -> effects.computeIfAbsent(entry.getKey(), ignored -> new ArrayList<>())
                        .add(entry.getValue()));
        return effects;
    }

    private static CardCatalogRow mapCard(ResultSet row, int rowNumber) throws SQLException {
        return new CardCatalogRow(
                row.getInt("id"),
                row.getString("name"),
                reference(row, "faction"),
                reference(row, "rarity"),
                row.getObject("energy_cost", Integer.class),
                row.getObject("value_atk", Integer.class),
                row.getObject("value_def", Integer.class),
                row.getObject("power", Integer.class),
                reference(row, "type"),
                reference(row, "expansion"));
    }

    private static CardReference reference(ResultSet row, String prefix) throws SQLException {
        Integer id = row.getObject(prefix + "_id", Integer.class);
        return id == null ? null
                : new CardReference(id, row.getString(prefix + "_code"), row.getString(prefix + "_name"));
    }

    private record CardCatalogRow(
            int id,
            String name,
            CardReference faction,
            CardReference rarity,
            Integer energyCost,
            Integer attack,
            Integer defense,
            Integer power,
            CardReference type,
            CardReference expansion) {
    }
}
