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
