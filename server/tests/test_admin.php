<?php
/** An admin "allan" and a member "puddi"; returns [db, admin server, puddi id]. */
function admin_setup(): array {
    $db = fresh_db();
    create_user($db, 'allan', 'Lord Allan', 'hemmelig1', true);
    $pid = create_user($db, 'puddi', 'Lord Puddi', 'hemmelig1');
    return [$db, login_as($db, 'allan'), $pid];
}

function test_non_admin_forbidden(): void {
    [$db, , ] = admin_setup();
    $p = login_as($db, 'puddi');
    foreach ([['GET', 'admin/users', null], ['POST', 'admin/users', ['username' => 'bob', 'password' => 'hemmelig1']],
              ['POST', 'admin/user', ['id' => 1, 'is_admin' => true]], ['GET', 'admin/collections', null],
              ['POST', 'admin/collections', ['name' => 'X']], ['POST', 'admin/collection', ['id' => 1, 'name' => 'X']]] as [$m, $r, $b]) {
        eq([403, ['ok' => false, 'error' => 'forbidden']], handle($db, $m, $r, [], $b, $p), "$m $r");
    }
    eq(401, handle($db, 'GET', 'admin/users', [], null, [])[0]);
}

function test_create_user_and_collection_with_members(): void {
    [$db, $a, $pid] = admin_setup();
    [$s, $j] = handle($db, 'POST', 'admin/users', [], ['username' => 'bo', 'display_name' => 'Lord Bo', 'password' => 'hemmelig1', 'is_admin' => false], $a);
    eq(400, $s); // 'bo' is too short
    [$s, $j] = handle($db, 'POST', 'admin/users', [], ['username' => 'lordbo', 'display_name' => 'Lord Bo', 'password' => 'hemmelig1'], $a);
    eq(200, $s);
    $bo = $j['id'];
    [, $j] = handle($db, 'GET', 'admin/users', [], null, $a);
    eq(['allan', 'lordbo', 'puddi'], array_column($j['users'], 'username'));
    [$s, $j] = handle($db, 'POST', 'admin/collections', [], ['name' => 'Magnum Opus'], $a);
    eq(200, $s);
    $lodge = $j['id'];
    eq(200, handle($db, 'POST', 'admin/collection', [], ['id' => $lodge, 'member_ids' => [$pid, $bo]], $a)[0]);
    eq(400, handle($db, 'POST', 'admin/collection', [], ['id' => $lodge, 'member_ids' => [999]], $a)[0]);
    [, $j] = handle($db, 'GET', 'admin/collections', [], null, $a);
    eq([['id' => $lodge, 'name' => 'Magnum Opus', 'owner_id' => 0, 'member_ids' => [$pid, $bo]]], $j['collections']);
    [, $j] = handle($db, 'GET', 'me', [], null, login_as($db, 'puddi'));
    eq('Magnum Opus', $j['collections'][0]['name']);
    eq(['Lord Bo', 'Lord Puddi'], array_column($j['collections'][0]['members'], 'display_name'));
    eq(200, handle($db, 'POST', 'admin/collection', [], ['id' => $lodge, 'name' => 'Logen'], $a)[0]);
    eq(404, handle($db, 'POST', 'admin/collection', [], ['id' => 999, 'name' => 'X'], $a)[0]);
}

function test_reset_password_revokes_tokens(): void {
    [$db, $a, $pid] = admin_setup();
    $p = login_as($db, 'puddi');
    eq(200, handle($db, 'POST', 'admin/user', [], ['id' => $pid, 'password' => 'nytkodeord', 'display_name' => 'Puddi'], $a)[0]);
    eq(401, handle($db, 'GET', 'me', [], null, $p)[0]);
    [, $j] = handle($db, 'GET', 'me', [], null, login_as($db, 'puddi', 'nytkodeord'));
    eq('Puddi', $j['user']['display_name']);
    eq(200, handle($db, 'POST', 'admin/user', [], ['id' => $pid, 'disabled' => true], $a)[0]);
    eq(401, handle($db, 'POST', 'login', [], ['username' => 'puddi', 'password' => 'nytkodeord'], ['REMOTE_ADDR' => '1.1.1.1'])[0]);
}

function test_cannot_demote_self(): void {
    [$db, $a, ] = admin_setup();
    $me = handle($db, 'GET', 'me', [], null, $a)[1]['user']['id'];
    eq([400, ['ok' => false, 'error' => 'cannot_demote_self']], handle($db, 'POST', 'admin/user', [], ['id' => $me, 'is_admin' => false], $a));
    eq(400, handle($db, 'POST', 'admin/user', [], ['id' => $me, 'disabled' => true], $a)[0]);
    eq(200, handle($db, 'POST', 'admin/user', [], ['id' => $me, 'display_name' => 'Allan'], $a)[0]);
}

function test_admin_overlong_display_name_rejected(): void {
    [$db, $a, $pid] = admin_setup();
    [$s, $j] = handle($db, 'POST', 'admin/user', [], ['id' => $pid, 'display_name' => str_repeat('🍺', 101)], $a);
    eq([400, 'too_long'], [$s, $j['error'] ?? null]);
}

function test_admin_sets_can_proxy(): void {
    [$db, $a, $pid] = admin_setup();
    $p = login_as($db, 'puddi');
    eq(false, handle($db, 'GET', 'me', [], null, $p)[1]['user']['can_proxy']);
    eq(200, handle($db, 'POST', 'admin/user', [], ['id' => $pid, 'can_proxy' => true], $a)[0]);
    [, $j] = handle($db, 'GET', 'admin/users', [], null, $a);
    eq([false, true], array_column($j['users'], 'can_proxy')); // allan, puddi
    eq(true, handle($db, 'GET', 'me', [], null, $p)[1]['user']['can_proxy']);
    eq(false, handle($db, 'GET', 'me', [], null, $p)[1]['user']['is_admin']);
    eq(403, handle($db, 'POST', 'admin/user', [], ['id' => $pid, 'can_proxy' => false], $p)[0]);
}
