<?php
/** Logs in and returns the server array that carries the token. */
function login_as(PDO $db, string $user, string $pass = 'hemmelig1'): array {
    [$s, $j] = handle($db, 'POST', 'login', [], ['username' => $user, 'password' => $pass, 'device' => 'test'], ['REMOTE_ADDR' => '1.2.3.4']);
    eq(200, $s, 'login ' . json_encode($j));
    return ['HTTP_AUTHORIZATION' => 'Bearer ' . $j['token'], 'REMOTE_ADDR' => '1.2.3.4', '_token' => $j['token']];
}

function test_login_and_me(): void {
    $db = fresh_db();
    create_user($db, 'allan', 'Lord Allan', 'hemmelig1');
    $as = login_as($db, 'allan');
    [$s, $j] = handle($db, 'GET', 'me', [], null, $as);
    eq(200, $s);
    eq('allan', $j['user']['username']);
    eq('Lord Allan', $j['user']['display_name']);
    ok(!isset($j['user']['password_hash']), 'no hash in output');
    eq([], $j['collections']);
}

function test_token_from_fallback_headers(): void {
    $db = fresh_db();
    create_user($db, 'allan', 'Allan', 'hemmelig1');
    $t = login_as($db, 'allan')['_token'];
    eq(200, handle($db, 'GET', 'me', [], null, ['REDIRECT_HTTP_AUTHORIZATION' => "Bearer $t"])[0]);
    eq(200, handle($db, 'GET', 'me', [], null, ['HTTP_X_HOPDIARY_TOKEN' => $t])[0]);
    eq([401, ['ok' => false, 'error' => 'unauthorized']], handle($db, 'GET', 'me', [], null, []));
    eq(401, handle($db, 'GET', 'me', [], null, ['HTTP_X_HOPDIARY_TOKEN' => 'nope'])[0]);
}

function test_bad_login_401(): void {
    $db = fresh_db();
    create_user($db, 'allan', 'Allan', 'hemmelig1');
    eq([401, ['ok' => false, 'error' => 'bad_login']], handle($db, 'POST', 'login', [], ['username' => 'allan', 'password' => 'forkert!!'], ['REMOTE_ADDR' => '1.1.1.1']));
    eq(401, handle($db, 'POST', 'login', [], ['username' => 'ukendt', 'password' => 'hemmelig1'], ['REMOTE_ADDR' => '1.1.1.1'])[0]);
}

function test_rate_limit_429_after_10_failures(): void {
    $db = fresh_db();
    create_user($db, 'allan', 'Allan', 'hemmelig1');
    for ($i = 0; $i < 10; $i++) handle($db, 'POST', 'login', [], ['username' => 'allan', 'password' => 'forkert!!'], ['REMOTE_ADDR' => "9.9.9.$i"]);
    eq([429, ['ok' => false, 'error' => 'too_many_attempts']],
        handle($db, 'POST', 'login', [], ['username' => 'allan', 'password' => 'hemmelig1'], ['REMOTE_ADDR' => '8.8.8.8']));
    // the same IP guessing across many usernames is limited too
    $db2 = fresh_db();
    create_user($db2, 'bob', 'Bo', 'hemmelig1');
    for ($i = 0; $i < 10; $i++) handle($db2, 'POST', 'login', [], ['username' => "x$i", 'password' => 'forkert!!'], ['REMOTE_ADDR' => '7.7.7.7']);
    eq(429, handle($db2, 'POST', 'login', [], ['username' => 'bob', 'password' => 'hemmelig1'], ['REMOTE_ADDR' => '7.7.7.7'])[0]);
}

function test_logout_revokes_token(): void {
    $db = fresh_db();
    create_user($db, 'allan', 'Allan', 'hemmelig1');
    $as = login_as($db, 'allan');
    eq(200, handle($db, 'POST', 'logout', [], null, $as)[0]);
    eq(401, handle($db, 'GET', 'me', [], null, $as)[0]);
}

function test_disabled_user_401(): void {
    $db = fresh_db();
    $id = create_user($db, 'allan', 'Allan', 'hemmelig1');
    $as = login_as($db, 'allan');
    $db->exec("UPDATE users SET disabled = 1 WHERE id = $id");
    eq(401, handle($db, 'GET', 'me', [], null, $as)[0]);
    eq(401, handle($db, 'POST', 'login', [], ['username' => 'allan', 'password' => 'hemmelig1'], ['REMOTE_ADDR' => '1.1.1.1'])[0]);
}

function test_token_stored_hashed(): void {
    $db = fresh_db();
    create_user($db, 'allan', 'Allan', 'hemmelig1');
    $t = login_as($db, 'allan')['_token'];
    eq(64, strlen($t));
    eq([hash('sha256', $t)], $db->query('SELECT hash FROM tokens')->fetchAll(PDO::FETCH_COLUMN));
}

function test_password_change(): void {
    $db = fresh_db();
    create_user($db, 'allan', 'Allan', 'hemmelig1');
    $as = login_as($db, 'allan');
    eq(403, handle($db, 'POST', 'password', [], ['old' => 'forkert!!', 'new' => 'nytkodeord'], $as)[0]);
    eq(400, handle($db, 'POST', 'password', [], ['old' => 'hemmelig1', 'new' => 'kort'], $as)[0]);
    eq(200, handle($db, 'POST', 'password', [], ['old' => 'hemmelig1', 'new' => 'nytkodeord'], $as)[0]);
    login_as($db, 'allan', 'nytkodeord');
}

function test_create_user_validation(): void {
    $db = fresh_db();
    create_user($db, 'Allan', 'Allan', 'hemmelig1'); // stored lowercase
    login_as($db, 'allan');
    foreach ([['a b', 'hemmelig1', 'bad_username'], ['xy', 'hemmelig1', 'bad_username'], ['boo', 'kort', 'weak_password'], ['allan', 'hemmelig1', 'username_taken']] as [$u, $p, $err]) {
        try { create_user($db, $u, 'X', $p); ok(false, "accepted $u"); } catch (ApiError $e) { eq($err, $e->error); }
    }
}

function test_overlong_names_rejected_not_cut(): void {
    $db = fresh_db();
    try { create_user($db, 'longname', str_repeat('Ø', 101), 'hemmelig1'); ok(false, 'long display name accepted'); }
    catch (ApiError $e) { eq('too_long', $e->error); }
    create_user($db, 'allan', 'Lord Allan', 'hemmelig1');
    [$s, $j] = handle($db, 'POST', 'login', [], ['username' => 'allan', 'password' => 'hemmelig1', 'device' => str_repeat('x', 101)], ['REMOTE_ADDR' => '1.2.3.4']);
    eq([400, 'too_long'], [$s, $j['error'] ?? null]);
}
