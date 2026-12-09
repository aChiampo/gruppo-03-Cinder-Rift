package webapp.pack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import webapp.card.CardReference;

@Repository
public class SlotPullTypeManagementRepository {
    private final JdbcClient jdbc;

    public SlotPullTypeManagementRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<SlotPullType> findAll() {
        Map<Integer, String> descriptions = new LinkedHashMap<>();
        Map<Integer, List<SlotPullType.RarityPullRate>> rates = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT t.id, t.description, r.id AS rarity_id, r.code AS rarity_code, p.probability
                FROM slot_pull_type t
                LEFT JOIN type_pull_rate p ON p.id_slot_pull_type = t.id
                LEFT JOIN rarities r ON r.id = p.id_rarity
                ORDER BY t.id, r.id
                """)
                .query((row, index) -> {
                    int slotId = row.getInt("id");
                    descriptions.putIfAbsent(slotId, row.getString("description"));
                    Integer rarityId = row.getObject("rarity_id", Integer.class);
                    if (rarityId != null) {
                        rates.computeIfAbsent(slotId, ignored -> new ArrayList<>())
                                .add(new SlotPullType.RarityPullRate(rarityId, row.getString("rarity_code"),
                                        row.getBigDecimal("probability")));
                    }
                    return slotId;
                })
                .list();
        return descriptions.entrySet().stream()
                .map(entry -> new SlotPullType(entry.getKey(), entry.getValue(),
                        List.copyOf(rates.getOrDefault(entry.getKey(), List.of()))))
                .toList();
    }

    public Optional<SlotPullType> findById(int id) {
        return findAll().stream().filter(slot -> slot.id() == id).findFirst();
    }

    public Optional<CardReference> findActiveRarity(int id) {
        return jdbc.sql("""
                SELECT id, code, name FROM rarities
                WHERE id = :id AND NOT is_deleted
                """)
                .param("id", id)
                .query((row, index) -> new CardReference(row.getInt("id"),
                        row.getString("code"), row.getString("name")))
                .optional();
    }

    public Optional<CardReference> findActiveRarity(String code) {
        return jdbc.sql("""
                SELECT id, code, name FROM rarities
                WHERE code = :code AND NOT is_deleted
                """)
                .param("code", code)
                .query((row, index) -> new CardReference(row.getInt("id"),
                        row.getString("code"), row.getString("name")))
                .optional();
    }

    public int insertSlotPullType(String description) {
        return jdbc.sql("""
                INSERT INTO slot_pull_type (description)
                VALUES (:description)
                RETURNING id
                """)
                .param("description", description)
                .query(Integer.class)
                .single();
    }

    public void insertRate(int slotPullTypeId, int rarityId, java.math.BigDecimal probability) {
        jdbc.sql("""
                INSERT INTO type_pull_rate (id_slot_pull_type, id_rarity, probability)
                VALUES (:slotPullTypeId, :rarityId, :probability)
                """)
                .param("slotPullTypeId", slotPullTypeId)
                .param("rarityId", rarityId)
                .param("probability", probability)
                .update();
    }
}
