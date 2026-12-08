# 02. База данных и хранение

## 1. Что храним

- профиль игрока (в v1 — один локальный профиль);
- справочник игр;
- прохождения (`game_run`): активные, завершённые, брошенные;
- результаты уровней (`level_result`) — очки и время после каждого уровня;
- рекорды (`high_score`) — лучший результат по каждой игре;
- настройки (`setting`) — ключ/значение;
- версия схемы (`schema_version`).

Схема — в [db/migration/V1__init.sql](../db/migration/V1__init.sql). Она проверена
на H2 2.2.224: создаётся с нуля и идемпотентно перезапускается.

## 2. Модель данных

```mermaid
erDiagram
    profile ||--o{ game_run : "проходит"
    game ||--o{ game_run : "игра"
    game_run ||--o{ level_result : "результаты уровней"
    profile ||--o{ high_score : "рекорды"
    game ||--o{ high_score : "по игре"
    game_run ||--o| high_score : "источник рекорда"
    profile ||--o{ setting : "настройки"

    profile {
        bigint id PK
        varchar display_name
        timestamp created_at
    }
    game {
        varchar code PK
        varchar title_ru
        varchar title_en
        int sort_order
        int level_count
        boolean enabled
    }
    game_run {
        bigint id PK
        bigint profile_id FK
        varchar game_code FK
        varchar status
        int current_level
        int lives_remaining
        bigint total_score
        bigint total_time_ms
        bigint seed
        timestamp started_at
        timestamp updated_at
        timestamp finished_at
    }
    level_result {
        bigint id PK
        bigint run_id FK
        int level_no
        bigint score
        bigint time_ms
        int attempts
        timestamp completed_at
    }
    high_score {
        bigint profile_id PK,FK
        varchar game_code PK,FK
        bigint best_score
        bigint best_time_ms
        bigint best_run_id FK
        timestamp achieved_at
    }
    setting {
        bigint profile_id PK,FK
        varchar setting_key PK
        varchar setting_value
    }
```

## 3. Таблицы и инварианты

### `profile`

Один профиль на установку (v1). Поле `display_name` — «Игрок» по умолчанию,
меняется в настройках. Расширение до нескольких профилей не требует смены схемы:
все таблицы уже содержат `profile_id`.

### `game`

Справочник, заполняется миграцией. `code` — стабильный ключ (`PONG`, `TENNIS`,
`SNAKE`, `TETRIS`, `ARKANOID`, `INVADERS`, `TANKS`); `sort_order` задаёт порядок
в списке игр, `level_count` — 10.

### `game_run`

Одно прохождение игры. Инварианты:

- `status ∈ {IN_PROGRESS, COMPLETED, ABANDONED, LOST}`; `LOST` — жизни
  закончились, прохождение проиграно и не предлагается в «Продолжить»;
- `current_level` — уровень, который проходится сейчас: для активного
  прохождения — следующий незакрытый (1…10), после прохождения 10-го остаётся 10;
- `lives_remaining` — остаток жизней (0…3, старт — 3). Списывается на неудачной
  попытке (поражение или недобор порога) и только она; успешный уровень жизни не
  тратит. Число абсолютное, поэтому повтор записи после сбоя безопасен;
- `total_score` и `total_time_ms` — сумма по `level_result` (только по успешным
  уровням);
- `seed` — seed прохождения; seed уровня вычисляется как `mix(seed, level_no)`,
  поэтому уровень воспроизводится при продолжении без сериализации состояния;
- у профиля не больше одного `IN_PROGRESS` на игру (проверяется в транзакции).

### `level_result`

Одна запись на успешно пройденный уровень в рамках прохождения:
`UNIQUE (run_id, level_no)`. `attempts` — сколько попыток потребовалось
(неудачные попытки не создают записей, а увеличивают счётчик в памяти и
фиксируются при успешном завершении уровня). `time_ms` — время успешной попытки
без пауз.

`score` — фактический счёт успешной попытки; он **не обрезается порогом** и может
быть больше `T_n`. Порог `T_n` и множитель `M_n` — правило уровня
([07-levels.md](07-levels.md)), в БД не хранятся: они вычисляются из `level_no`
через `LevelRules`. Запись создаётся только при вердикте `PASSED`; `MISSED_TARGET`
и `FAILED` записей не создают.

### `high_score`

Лучший результат по игре: `PRIMARY KEY (profile_id, game_code)`. Обновляется
только при завершении прохождения (уровень 10). Сравнивается `game_run.total_score`
(сумма фактических счетов уровней, включая очки сверх порогов); при равенстве —
меньше времени.

### `setting`

Настройки в виде ключ/значение (строки). Значения валидируются при чтении,
неизвестные ключи игнорируются. Значения по умолчанию задаются в коде.

### `schema_version`

Применённые миграции. Миграции идемпотентны (`IF NOT EXISTS`, `MERGE`), потому что
DDL в H2 может коммититься неявно; перед миграцией делается резервная копия файла.
Версия 2 ([V2__lives.sql](../db/migration/V2__lives.sql)) добавляет
`lives_remaining` и значение `LOST`; старые прохождения получают 3 жизни.

## 4. H2: файловый режим

### 4.1. Расположение файла

| ОС | Каталог | Файл |
|---|---|---|
| Windows | `%APPDATA%\OldGames\data\` | `oldgames.mv.db` |
| macOS | `~/Library/Application Support/OldGames/data/` | `oldgames.mv.db` |
| Linux | `$XDG_DATA_HOME/OldGames/data/` или `~/.local/share/OldGames/data/` | `oldgames.mv.db` |

Путь вычисляется в `Storage` платформы; ядро получает уже готовый каталог.

### 4.2. JDBC URL

```text
jdbc:h2:file:<dataDir>/oldgames;DB_CLOSE_ON_EXIT=FALSE;AUTO_SERVER=FALSE;WRITE_DELAY=0
```

- `DB_CLOSE_ON_EXIT=FALSE` — соединение закрывается явно, без shutdown-hook H2.
- `AUTO_SERVER=FALSE` — одно приложение, один процесс.
- `WRITE_DELAY=0` — коммит чекпойнта сразу пишется на диск (сохранение раз в уровень,
  скорость не критична, надёжность важнее).
- Пароль/шифрование — опционально; по умолчанию локальный файл без пароля.

### 4.3. Соединения и потоки

- Одно долгоживущее соединение в `SaveService` (один фоновый поток).
- Все запросы — `PreparedStatement`; динамический SQL запрещён.
- `try-with-resources` для всех `Statement`/`ResultSet`.
- Транзакция на чекпойнт уровня; `commit`, при ошибке — `rollback` и повтор
  один раз, затем — баннер «не удалось сохранить» без потери кадра.

## 5. Ключевые операции

### 5.1. Старт прохождения

```sql
-- в одной транзакции
UPDATE game_run SET status = 'ABANDONED', updated_at = CURRENT_TIMESTAMP
 WHERE profile_id = ? AND game_code = ? AND status = 'IN_PROGRESS';

INSERT INTO game_run (profile_id, game_code, status, current_level,
                      total_score, total_time_ms, seed)
VALUES (?, ?, 'IN_PROGRESS', 1, 0, 0, ?);
```

### 5.2. Чекпойнт после уровня (главная транзакция)

```sql
-- 1) результат уровня (только при вердикте PASSED, см. docs/07-levels.md)
INSERT INTO level_result (run_id, level_no, score, time_ms, attempts)
VALUES (?, ?, ?, ?, ?);

-- 2) агрегаты прохождения
UPDATE game_run
   SET current_level = CASE WHEN ? < 10 THEN ? + 1 ELSE 10 END,
       total_score   = total_score + ?,
       total_time_ms = total_time_ms + ?,
       updated_at    = CURRENT_TIMESTAMP,
       status        = CASE WHEN ? = 10 THEN 'COMPLETED' ELSE status END,
       finished_at   = CASE WHEN ? = 10 THEN CURRENT_TIMESTAMP ELSE finished_at END
 WHERE id = ? AND status = 'IN_PROGRESS' AND current_level = ?;

-- 3) рекорд (только после уровня 10)
-- Читаем текущий рекорд и сравниваем в коде, чтобы не зависеть от диалекта:
--   SELECT best_score, best_time_ms FROM high_score
--    WHERE profile_id = ? AND game_code = ?;
--   если записи нет -> INSERT;
--   иначе, если score > best_score
--          или (score = best_score и time_ms < best_time_ms) -> UPDATE.
-- H2: MERGE INTO ... KEY (...); SQLite: INSERT ... ON CONFLICT (...) DO UPDATE.
```

Фактический upsert выполняется кодом: прочитать текущий рекорд, сравнить, затем
`UPDATE` или `INSERT`. Это проще и переносимо между H2 и SQLite.

Идемпотентность: `UNIQUE (run_id, level_no)` не даст записать уровень дважды.
Если повтор после сбоя получает нарушение уникальности, чекпойнт считается уже
сохранённым.

Неудачная попытка пишется отдельно и тоже идемпотентно — абсолютным остатком:

```sql
UPDATE game_run SET lives_remaining = ?, updated_at = CURRENT_TIMESTAMP
 WHERE id = ?;
```

При `lives_remaining = 0` в той же операции прохождение получает
`status = 'LOST'`, `finished_at = CURRENT_TIMESTAMP`.

### 5.3. Список незаконченных

```sql
SELECT r.*, g.title_ru
  FROM game_run r
  JOIN game g ON g.code = r.game_code
 WHERE r.profile_id = ? AND r.status = 'IN_PROGRESS'
 ORDER BY r.updated_at DESC;
```

### 5.4. Рекорды

```sql
SELECT g.code, g.title_ru, h.best_score, h.best_time_ms, h.achieved_at
  FROM game g
  LEFT JOIN high_score h ON h.game_code = g.code AND h.profile_id = ?
 WHERE g.enabled = TRUE
 ORDER BY g.sort_order;
```

### 5.5. Итоговая таблица прохождения

```sql
SELECT level_no, score, time_ms, attempts
  FROM level_result
 WHERE run_id = ?
 ORDER BY level_no;
```

Плюс агрегаты из `game_run` (`total_score`, `total_time_ms`, `finished_at`).

## 6. Миграции

- Каталог `db/migration`, имена `V<номер>__<описание>.sql`.
- На старте: открыть соединение → создать `schema_version`, если нет →
  прочитать максимальную версию → применить недостающие по порядку.
- Перед применением — копия файла БД: `oldgames.mv.db.bak-v<текущая>`.
- Миграция идемпотентна; повторный запуск безопасен.
- Ошибка миграции: откат транзакции (где возможно), восстановление из копии,
  экран ошибки с кнопками «Повторить» и «Сбросить прогресс».
- Версия схемы хранится и в коде (`SchemaVersion.CURRENT`); несовпадение
  «БД новее приложения» — отказ запуска с понятным сообщением.

## 7. Переносимость на мобильные

`SaveRepository` — интерфейс; H2 и SQLite реализуют один и тот же контракт:

```java
public interface SaveRepository extends AutoCloseable {
    Profile loadOrCreateProfile();
    List<GameRun> findInProgressRuns(long profileId);
    GameRun startRun(long profileId, String gameCode, long seed);
    void completeLevel(long runId, int levelNo, long score, long timeMs, int attempts);
    void setLives(long runId, int lives);
    void markRunLost(long runId);
    Optional<GameRun> findRun(long runId);
    List<LevelResult> findResults(long runId);
    List<HighScore> findHighScores(long profileId);
    void abandonRun(long runId);
    void deleteRun(long runId);
    Map<String, String> loadSettings(long profileId);
    void saveSettings(long profileId, Map<String, String> values);
}
```

Различия диалектов:

| H2 | SQLite |
|---|---|
| `BIGINT GENERATED BY DEFAULT AS IDENTITY` | `INTEGER PRIMARY KEY AUTOINCREMENT` |
| `BOOLEAN` | `INTEGER` (0/1) |
| `TIMESTAMP` | `TEXT` ISO-8601 или `INTEGER` epoch-ms |
| `MERGE` | `INSERT … ON CONFLICT … DO UPDATE` |

Поэтому DDL — два файла (`V1__init.sql` для H2 и `V1__init_sqlite.sql` для
мобильных) с одинаковым набором таблиц; запросы — общие, кроме upsert рекорда.

## 8. Удаление, сброс, экспорт

- **Удалить незаконченную** — `DELETE FROM game_run WHERE id = ?`; результаты
  уровней удаляются каскадом; `high_score.best_run_id` становится `NULL`.
- **Бросить** — `status = 'ABANDONED'` (данные остаются для истории).
- **Сбросить прогресс** — `DELETE` из `game_run`, `level_result`, `high_score`;
  `setting` и `profile` сохраняются (или сбрасываются отдельной кнопкой).
- **Экспорт** — JSON (`profile`, `runs`, `results`, `records`, `settings`) в выбранный
  файл; импорт — с подтверждением и проверкой версии схемы.
- **Резервные копии** — при миграции и по кнопке «Экспорт»; автоматически хранить
  не более 3 последних копий.

## 9. Сбои и восстановление

- H2 сам восстанавливает файл после аварийного завершения; последний
  закоммиченный чекпойнт сохраняется.
- Если файл повреждён: `org.h2.tools.Recover` в отдельном процессе; при неудаче —
  переименовать файл в `oldgames.mv.db.corrupt-<дата>` и создать пустую БД.
- Потеря текущего уровня при падении допустима: продолжение начинается с последнего
  сохранённого уровня (см. [04-save-load.md](04-save-load.md)).
- Все ошибки БД логируются; пользователю показывается понятный текст без стека.

## 10. Безопасность

- Только `PreparedStatement`; никакой конкатенации пользовательских строк в SQL.
- Нет сетевого доступа и загрузки SQL извне.
- Файл БД — в каталоге приложения с правами текущего пользователя.
- Пароль H2 (если включается) хранится не в репозитории; для локальной игры
  достаточно отсутствия пароля.
