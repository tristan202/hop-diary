<?php
declare(strict_types=1);

function db_connect(array $cfg): PDO {
    $db = new PDO($cfg['dsn'], $cfg['user'] ?? '', $cfg['pass'] ?? '', [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
    ]);
    // strict mode: an oversized value fails instead of being cut silently, whatever the host's default
    if (is_mysql($db)) $db->exec("SET NAMES utf8mb4, SESSION sql_mode = CONCAT(@@sql_mode, ',STRICT_ALL_TABLES')");
    return $db;
}

/** Length in characters without mbstring, which some web hotels lack. */
function text_len(string $s): int {
    $n = preg_match_all('/./su', $s);
    if ($n === false) fail(400, 'bad_value'); // not valid UTF-8
    return $n;
}

/** Trimmed text of at most $max characters; longer gives 400 too_long rather than being cut. */
function short_text(string $s, int $max = 100): string {
    $s = trim($s);
    if (text_len($s) > $max) fail(400, 'too_long');
    return $s;
}

function is_mysql(PDO $db): bool { return $db->getAttribute(PDO::ATTR_DRIVER_NAME) === 'mysql'; }

const SCHEMA = 2; // raise it when migrate() gains a table or column, so ensure_schema() runs it on sites already in use

/** Brings an older database up to date on the first request after an upload; install.php is long gone by then. */
function ensure_schema(PDO $db): void {
    if ((int)$db->query("SELECT v FROM meta WHERE k = 'schema'")->fetchColumn() < SCHEMA) migrate($db);
}

/** Creates the tables that don't exist yet. The same SQL serves MySQL (production) and SQLite (tests). */
function migrate(PDO $db): void {
    $my = is_mysql($db);
    $id = $my ? 'INT AUTO_INCREMENT PRIMARY KEY' : 'INTEGER PRIMARY KEY AUTOINCREMENT';
    $tail = $my ? ' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci' : '';
    $s = fn(int $n) => "VARCHAR($n) NOT NULL DEFAULT ''";
    $tables = [
        'users' => "id $id, username VARCHAR(64) NOT NULL UNIQUE, display_name {$s(100)}, password_hash {$s(255)},
            is_admin INT NOT NULL DEFAULT 0, disabled INT NOT NULL DEFAULT 0, created BIGINT NOT NULL DEFAULT 0,
            can_proxy INT NOT NULL DEFAULT 0",
        'tokens' => "hash CHAR(64) NOT NULL PRIMARY KEY, user_id INT NOT NULL, label {$s(100)},
            created BIGINT NOT NULL DEFAULT 0, last_used BIGINT NOT NULL DEFAULT 0",
        'login_attempts' => "id $id, k VARCHAR(190) NOT NULL, at BIGINT NOT NULL",
        'collections' => "id $id, name {$s(100)}, created BIGINT NOT NULL DEFAULT 0, owner_id INT NOT NULL DEFAULT 0",
        'members' => "collection_id INT NOT NULL, user_id INT NOT NULL, PRIMARY KEY (collection_id, user_id)",
        'beers' => "uid CHAR(36) NOT NULL PRIMARY KEY, collection_id INT NOT NULL, name {$s(200)}, brewery {$s(200)},
            style {$s(100)}, country {$s(100)}, abv DOUBLE NULL, ibu DOUBLE NULL, blg DOUBLE NULL, ebc {$s(50)},
            bottle_size {$s(50)}, barcode {$s(20)}, images TEXT NULL, created_by INT NOT NULL DEFAULT 0,
            updated_by INT NOT NULL DEFAULT 0, created BIGINT NOT NULL DEFAULT 0, deleted INT NOT NULL DEFAULT 0,
            rev BIGINT NOT NULL DEFAULT 0",
        'tastings' => "beer_uid CHAR(36) NOT NULL, user_id INT NOT NULL, rating DOUBLE NOT NULL DEFAULT 0, notes TEXT NULL,
            date {$s(10)}, place {$s(200)}, lat DOUBLE NULL, lng DOUBLE NULL, count INT NOT NULL DEFAULT 1,
            price DOUBLE NULL, currency {$s(10)}, wish INT NOT NULL DEFAULT 0, tags {$s(500)}, buy_again INT NULL, occasion {$s(10)}, deleted INT NOT NULL DEFAULT 0,
            rev BIGINT NOT NULL DEFAULT 0, PRIMARY KEY (beer_uid, user_id)",
        'images' => "name CHAR(68) NOT NULL, collection_id INT NOT NULL, created BIGINT NOT NULL DEFAULT 0,
            PRIMARY KEY (collection_id, name)",
        // beers offered to a collection someone else owns (2.9): status pending, approved or rejected
        'requests' => "id $id, user_id INT NOT NULL, from_id INT NOT NULL, to_id INT NOT NULL, move INT NOT NULL DEFAULT 0, status {$s(10)},
            created BIGINT NOT NULL DEFAULT 0, done INT NOT NULL DEFAULT 0, kept INT NOT NULL DEFAULT 0",
        'request_beers' => "request_id INT NOT NULL, beer_uid CHAR(36) NOT NULL, PRIMARY KEY (request_id, beer_uid)",
        'meta' => "k VARCHAR(32) NOT NULL PRIMARY KEY, v BIGINT NOT NULL DEFAULT 0",
        'ai_usage' => "user_id INT NOT NULL, day CHAR(10) NOT NULL, n INT NOT NULL DEFAULT 0, PRIMARY KEY (user_id, day)", // AI calls per day (2.3)
    ];
    foreach ($tables as $t => $cols) $db->exec("CREATE TABLE IF NOT EXISTS $t ($cols)$tail");
    // columns added after 2.0: a database made then gets them here
    add_column($db, 'collections', 'owner_id', 'INT NOT NULL DEFAULT 0');
    add_column($db, 'users', 'can_proxy', 'INT NOT NULL DEFAULT 0');
    add_column($db, 'tastings', 'tags', $s(500));
    add_column($db, 'tastings', 'buy_again', 'INT NULL');
    add_column($db, 'tastings', 'occasion', $s(10));
    foreach (['login_attempts' => 'k, at', 'beers' => 'collection_id, rev', 'tastings' => 'rev'] as $t => $cols) {
        $name = "ix_$t";
        if ($my) {
            $exists = $db->query("SHOW INDEX FROM $t WHERE Key_name = '$name'")->fetch();
            if (!$exists) $db->exec("CREATE INDEX $name ON $t ($cols)");
        } else {
            $db->exec("CREATE INDEX IF NOT EXISTS $name ON $t ($cols)");
        }
    }
    $db->exec(($my ? 'INSERT IGNORE' : 'INSERT OR IGNORE') . " INTO meta (k, v) VALUES ('rev', 0), ('schema', 0)");
    $db->exec("UPDATE meta SET v = " . SCHEMA . " WHERE k = 'schema'");
}

function add_column(PDO $db, string $table, string $col, string $def): void {
    $has = fn() => is_mysql($db) ? (bool)$db->query("SHOW COLUMNS FROM $table LIKE '$col'")->fetch()
        : in_array($col, array_column($db->query("PRAGMA table_info($table)")->fetchAll(), 'name'), true);
    if ($has()) return;
    try { $db->exec("ALTER TABLE $table ADD COLUMN $col $def"); }
    catch (PDOException $e) { if (!$has()) throw $e; } // another request added it at the same moment
}

/**
 * The next change number. Call inside a transaction. The UPDATE locks the counter row until commit, so writers are
 * serialized and changes become visible in rev order: a client that has seen rev N never misses a later commit of N-1.
 */
function next_rev(PDO $db): int {
    $db->exec("UPDATE meta SET v = v + 1 WHERE k = 'rev'");
    return (int)$db->query("SELECT v FROM meta WHERE k = 'rev'")->fetchColumn();
}

function now_ms(): int { return (int)floor(microtime(true) * 1000); }
