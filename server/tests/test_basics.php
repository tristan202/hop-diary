<?php
function test_migrate_creates_tables(): void {
    $db = fresh_db();
    eq(0, (int)$db->query("SELECT v FROM meta WHERE k = 'rev'")->fetchColumn());
    migrate($db); // running again is harmless
    eq(1, (int)$db->query("SELECT COUNT(*) FROM meta")->fetchColumn());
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
