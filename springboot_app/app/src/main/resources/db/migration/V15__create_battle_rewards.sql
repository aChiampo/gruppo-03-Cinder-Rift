CREATE TABLE battle_rewards (
    battle_history_id integer NOT NULL
        CONSTRAINT battle_rewards_battle_history_fk REFERENCES battle_history (id) ON DELETE CASCADE,
    user_id integer NOT NULL
        CONSTRAINT battle_rewards_user_fk REFERENCES users (id) ON DELETE CASCADE,
    policy_code varchar NOT NULL,
    resource_type varchar NOT NULL,
    amount integer NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT battle_rewards_battle_user_resource_uk
        UNIQUE (battle_history_id, user_id, resource_type),
    CONSTRAINT battle_rewards_policy_code_check CHECK (policy_code IN ('RANKED_PVP', 'PVE')),
    CONSTRAINT battle_rewards_resource_type_check CHECK (resource_type IN ('COBALT_SHARDS')),
    CONSTRAINT battle_rewards_amount_check CHECK (amount > 0)
);

CREATE INDEX battle_rewards_user_idx ON battle_rewards (user_id);
