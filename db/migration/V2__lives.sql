-- Old Games — жизни прохождения и статус LOST (H2 2.x).
-- У прохождения три жизни: неудачная попытка (поражение или недобор порога)
-- списывает одну, на нуле прохождение помечается LOST и начинается заново
-- с 1-го уровня. Миграция идемпотентна.

ALTER TABLE game_run
    ADD COLUMN IF NOT EXISTS lives_remaining INTEGER NOT NULL DEFAULT 3;

ALTER TABLE game_run DROP CONSTRAINT IF EXISTS ck_run_status;
ALTER TABLE game_run ADD CONSTRAINT ck_run_status
    CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'ABANDONED', 'LOST'));

ALTER TABLE game_run DROP CONSTRAINT IF EXISTS ck_run_lives;
ALTER TABLE game_run ADD CONSTRAINT ck_run_lives
    CHECK (lives_remaining >= 0);

MERGE INTO schema_version (version, description) KEY (version) VALUES
    (2, 'lives per run and LOST run status');
