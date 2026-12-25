<?php
function test_migrate_creates_tables(): void {
    $db = fresh_db();
    eq(0, (int)$db->query("SELECT v FROM meta WHERE k = 'rev'")->fetchColumn());
    migrate($db); // running again is harmless
    eq(1, (int)$db->query("SELECT COUNT(*) FROM meta WHERE k = 'rev'")->fetchColumn());
}

function test_next_rev_increments(): void {
    $db = fresh_db();
    $db->beginTransaction();
    eq(1, next_rev($db));
    eq(2, next_rev($db));
    $db->commit();
}

function test_unknown_route_404(): void {
    eq([404, ['ok' => false, 'error' => 'not_found']], handle(fresh_db(), 'GET', 'nope', [], null, []));
}

function test_migrate_adds_can_proxy_to_old_users_table(): void {
    $db = db_connect(['dsn' => 'sqlite::memory:', 'user' => '', 'pass' => '']);
    $db->exec("CREATE TABLE users (id INTEGER PRIMARY KEY AUTOINCREMENT, username VARCHAR(64) NOT NULL UNIQUE, display_name VARCHAR(100) NOT NULL DEFAULT '',
        password_hash VARCHAR(255) NOT NULL DEFAULT '', is_admin INT NOT NULL DEFAULT 0, disabled INT NOT NULL DEFAULT 0, created BIGINT NOT NULL DEFAULT 0)");
    $db->exec("INSERT INTO users (username) VALUES ('allan')");
    migrate($db);
    migrate($db); // and again: no duplicate column
    eq(0, (int)$db->query("SELECT can_proxy FROM users")->fetchColumn());
}

function test_migrate_adds_tastings_columns(): void {
    $db = db_connect(['dsn' => 'sqlite::memory:', 'user' => '', 'pass' => '']);
    $db->exec("CREATE TABLE tastings (beer_uid CHAR(36) NOT NULL, user_id INT NOT NULL, rating DOUBLE NOT NULL DEFAULT 0, notes TEXT NULL,
        date VARCHAR(10) NOT NULL DEFAULT '', place VARCHAR(200) NOT NULL DEFAULT '', lat DOUBLE NULL, lng DOUBLE NULL, count INT NOT NULL DEFAULT 1,
        price DOUBLE NULL, currency VARCHAR(10) NOT NULL DEFAULT '', wish INT NOT NULL DEFAULT 0, deleted INT NOT NULL DEFAULT 0,
        rev BIGINT NOT NULL DEFAULT 0, PRIMARY KEY (beer_uid, user_id))");
    $db->exec("INSERT INTO tastings (beer_uid, user_id) VALUES ('x', 1)");
    migrate($db);
    migrate($db);
    $r = $db->query("SELECT tags, buy_again FROM tastings")->fetch();
    eq('', $r['tags']);
    eq(null, $r['buy_again']);
}

/** An upload replaces the files but nobody opens install.php again: the first request must add the new columns. */
function test_ensure_schema_upgrades_an_older_database_once(): void {
    $db = fresh_db();
    $db->exec("DELETE FROM meta WHERE k = 'schema'");
    $db->exec('ALTER TABLE tastings DROP COLUMN occasion');
    $db->exec("INSERT INTO tastings (beer_uid, user_id, rating) VALUES ('x', 1, 4)");
    ensure_schema($db);
    $r = $db->query('SELECT rating, occasion FROM tastings')->fetch();
    eq('', $r['occasion']);
    eq(4.0, (float)$r['rating']);
    eq(SCHEMA, (int)$db->query("SELECT v FROM meta WHERE k = 'schema'")->fetchColumn());
    $db->exec('DROP TABLE ai_usage');
    ensure_schema($db); // up to date: nothing runs, so the table stays away
    eq(0, (int)$db->query("SELECT COUNT(*) FROM sqlite_master WHERE name = 'ai_usage'")->fetchColumn());
}
