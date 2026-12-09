package webapp.catalog;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import webapp.card.CardReference;

@Repository
public class AdminCatalogRepository {
    private final JdbcClient jdbc;

    public AdminCatalogRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<CardReference> findFactions() {
        return jdbc.sql("""
                SELECT id, code, name FROM factions
                WHERE NOT is_deleted ORDER BY id
                """).query(AdminCatalogRepository::mapReference).list();
    }

    public List<CardReference> findTypes() {
        return jdbc.sql("""
                SELECT id, code, name FROM card_types
                WHERE NOT is_deleted ORDER BY id
                """).query(AdminCatalogRepository::mapReference).list();
    }

    public List<CardReference> findRarityReferences() {
        return jdbc.sql("""
                SELECT id, code, name FROM rarities
                WHERE NOT is_deleted ORDER BY COALESCE(order_index, 999), id
                """).query(AdminCatalogRepository::mapReference).list();
    }

    public List<CardReference> findExpansionReferences() {
        return jdbc.sql("""
                SELECT id, code, name FROM expansions
                WHERE NOT is_deleted ORDER BY id
                """).query(AdminCatalogRepository::mapReference).list();
    }

    public List<ExpansionItem> findExpansions() {
        return jdbc.sql("""
                SELECT id, code, name, released_at, is_active, url_expansion_icon
                FROM expansions WHERE NOT is_deleted ORDER BY id
                """).query((row, index) -> mapExpansion(row)).list();
    }

    public List<RarityItem> findRarities() {
        return jdbc.sql("""
                SELECT id, code, name, order_index FROM rarities
                WHERE NOT is_deleted ORDER BY COALESCE(order_index, 999), id
                """).query((row, index) -> new RarityItem(row.getInt("id"), row.getString("code"),
                        row.getString("name"), row.getObject("order_index", Integer.class))).list();
    }

    public ExpansionItem insertExpansion(ExpansionWriteRequest request) {
        try {
            return jdbc.sql("""
                    INSERT INTO expansions (code, name, released_at, is_active, url_expansion_icon)
                    VALUES (:code, :name, :releasedAt, :isActive, :icon)
                    RETURNING id, code, name, released_at, is_active, url_expansion_icon
                    """)
                    .param("code", request.code())
                    .param("name", request.name())
                    .param("releasedAt", request.releasedAt())
                    .param("isActive", request.isActive())
                    .param("icon", request.urlExpansionIcon())
                    .query((row, index) -> mapExpansion(row))
                    .single();
        } catch (DataIntegrityViolationException exception) {
            if (isUniqueViolation(exception)) throw duplicateCatalogValue();
            throw exception;
        }
    }

    public RarityItem insertRarity(RarityWriteRequest request) {
        try {
            return jdbc.sql("""
                    INSERT INTO rarities (code, name, order_index)
                    VALUES (:code, :name, COALESCE(:orderIndex, (SELECT COALESCE(MAX(order_index), 0) + 1 FROM rarities)))
                    RETURNING id, code, name, order_index
                    """)
                    .param("code", request.code())
                    .param("name", request.name())
                    .param("orderIndex", request.orderIndex())
                    .query((row, index) -> new RarityItem(row.getInt("id"), row.getString("code"),
                            row.getString("name"), row.getObject("order_index", Integer.class)))
                    .single();
        } catch (DataIntegrityViolationException exception) {
            if (isUniqueViolation(exception)) throw duplicateCatalogValue();
            throw exception;
        }
    }

    private static CardReference mapReference(ResultSet row, int index) throws SQLException {
        return new CardReference(row.getInt("id"), row.getString("code"), row.getString("name"));
    }

    private static ExpansionItem mapExpansion(ResultSet row) throws SQLException {
        return new ExpansionItem(row.getInt("id"), row.getString("code"), row.getString("name"),
                row.getObject("released_at", java.time.LocalDate.class),
                row.getObject("is_active", Boolean.class), row.getString("url_expansion_icon"));
    }

    private static ResponseStatusException duplicateCatalogValue() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "A catalog entry with the same code or name already exists.");
    }

    private static boolean isUniqueViolation(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && "23505".equals(sql.getSQLState())) return true;
        }
        return false;
    }
}
