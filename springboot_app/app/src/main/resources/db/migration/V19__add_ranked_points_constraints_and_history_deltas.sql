ALTER TABLE users
    ADD CONSTRAINT users_ranking_points_check CHECK (ranking_points >= 0);

ALTER TABLE battle_history
    ADD COLUMN player_a_ranking_delta integer NOT NULL DEFAULT 0,
    ADD COLUMN player_b_ranking_delta integer NOT NULL DEFAULT 0;
