package webapp.effect;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class CardEffectRepository {
    private final JdbcClient jdbc;
    private final EffectParameterValidator parameters;

    public CardEffectRepository(JdbcClient jdbc, EffectParameterValidator parameters) {
        this.jdbc = jdbc;
        this.parameters = parameters;
    }

    public List<EffectDefinition> findAll() {
        return jdbc.sql("SELECT id, code, description FROM effects ORDER BY id")
                .query((row, index) -> new EffectDefinition(row.getInt("id"), row.getString("code"),
                        row.getString("description"), parameters.parameterSpecs(row.getString("code"))))
                .list();
    }

    public Optional<String> findCode(int effectId) {
        return jdbc.sql("SELECT code FROM effects WHERE id = :id")
                .param("id", effectId)
                .query(String.class)
                .optional();
    }

    public Optional<Integer> findIdByCode(String code) {
        return jdbc.sql("SELECT id FROM effects WHERE code = :code")
                .param("code", code)
                .query(Integer.class)
                .optional();
    }
}
