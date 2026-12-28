<?php
/** Lodge L (allan, puddi; no owner), Puddi's P (owner and only member: puddi) and Bo's B (owner lordbo). */
function request_setup(): array {
    [$db, $l, $a, $p, $bo] = sync_setup();
    $ids = array_column($db->query('SELECT id, username FROM users')->fetchAll(), 'id', 'username');
    $db->exec("INSERT INTO collections (name, owner_id) VALUES ('Puddis', {$ids['puddi']}), ('Bos', {$ids['lordbo']})");
    [$pc, $bc] = array_map('intval', $db->query("SELECT id FROM collections WHERE owner_id > 0 ORDER BY id")->fetchAll(PDO::FETCH_COLUMN));
    $db->exec("INSERT INTO members (collection_id, user_id) VALUES ($pc, {$ids['puddi']}), ($bc, {$ids['lordbo']})");
    push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'Ærø  Ale', 'brewery' => 'Rise', 'style' => 'Ale', 'abv' => 5.5]], ['uid' => U2, 'set' => ['name' => 'Two']]],
        [['beer_uid' => U1, 'set' => ['rating' => 4, 'notes' => 'fin', 'date' => '2024-05-04', 'occasion' => 'lodge']], ['beer_uid' => U2, 'set' => ['rating' => 3]]]);
    return ['db' => $db, 'l' => $l, 'p' => $pc, 'b' => $bc, 'allan' => $a, 'puddi' => $p, 'bo' => $bo, 'ids' => array_map('intval', $ids)];
}

function send_request(array $s, array $uids, bool $move, ?int $to = null, string $as = 'allan'): array {
    return handle($s['db'], 'POST', 'requests', [], ['from' => $s['l'], 'to' => $to ?? $s['p'], 'uids' => $uids, 'move' => $move], $s[$as]);
}
function me_of(array $s, string $who): array { return handle($s['db'], 'GET', 'me', [], null, $s[$who])[1]; }
function answer(array $s, int $id, bool $yes, string $as = 'puddi', array $cfg = []): array {
    return handle($s['db'], 'POST', 'request_answer', [], ['id' => $id, 'approve' => $yes], $s[$as], $cfg);
}
function live(array $rows): array { return array_values(array_filter($rows, fn($r) => !$r['deleted'])); }

function test_request_me_lists_others_collections_by_name_and_owner_only(): void {
    $s = request_setup();
    $me = me_of($s, 'allan');
    eq([['id' => $s['b'], 'name' => 'Bos', 'owner_id' => $s['ids']['lordbo'], 'owner' => 'Lord Bo'],
        ['id' => $s['p'], 'name' => 'Puddis', 'owner_id' => $s['ids']['puddi'], 'owner' => 'Lord Puddi']], $me['others']);
    eq([0, ''], [$me['collections'][0]['owner_id'], $me['collections'][0]['owner']]);
    eq([], me_of($s, 'bo')['collections'][0]['guests']);
    ok(!in_array($s['l'], array_column(me_of($s, 'bo')['others'], 'id'), true), 'no owner: nobody to ask, so not offered');
    $s['db']->exec("UPDATE users SET disabled = 1 WHERE username = 'lordbo'");
    eq(['Puddis'], array_column(me_of($s, 'allan')['others'], 'name'), 'a disabled owner cannot answer');
}

function test_request_changes_nothing_until_approved(): void {
    $s = request_setup();
    [$st, $j] = send_request($s, [U1, U2], true);
    eq([200, 2], [$st, $j['n'] ?? null], json_encode($j));
    eq(2, count(live(pull($s['db'], $s['allan'], $s['l'])['beers'])));
    eq([], pull($s['db'], $s['puddi'], $s['p'])['beers']);
    $in = me_of($s, 'puddi')['requests'];
    eq([['id' => $j['id'], 'incoming' => true, 'user' => 'Lord Allan', 'owner' => 'Lord Puddi', 'collection' => 'Puddis', 'move' => true, 'status' => 'pending', 'n' => 2, 'done' => 0, 'kept' => 0]], $in);
    eq([false, 'pending'], [me_of($s, 'allan')['requests'][0]['incoming'], me_of($s, 'allan')['requests'][0]['status']]);
    eq([], me_of($s, 'bo')['requests']);
}

function test_request_beers_only_for_the_owner_and_the_sender(): void {
    $s = request_setup();
    $id = send_request($s, [U1], false)[1]['id'];
    $get = fn($who) => handle($s['db'], 'GET', 'request', ['id' => (string)$id], null, $s[$who]);
    eq([['name' => 'Ærø  Ale', 'brewery' => 'Rise', 'style' => 'Ale', 'rating' => 4.0, 'date' => '2024-05-04']], $get('puddi')[1]['beers']);
    eq(200, $get('allan')[0]);
    eq(404, $get('bo')[0]);
}

function test_request_approved_move(): void {
    $s = request_setup();
    push($s['db'], $s['puddi'], $s['l'], [], [['beer_uid' => U2, 'set' => ['rating' => 5]]]); // Two is tasted by both
    $id = send_request($s, [U1, U2], true)[1]['id'];
    [$st, $j] = answer($s, $id, true);
    eq([200, 2, 0], [$st, $j['done'], $j['kept']]);
    $to = pull($s['db'], $s['puddi'], $s['p']);
    eq(['Two', 'Ærø  Ale'], (function ($n) { sort($n); return $n; })(array_column($to['beers'], 'name')));
    $t = array_values(array_filter($to['tastings'], fn($t) => $t['notes'] === 'fin'))[0];
    eq([$s['ids']['allan'], 4.0, '2024-05-04', 'lodge'], [$t['user_id'], $t['rating'], $t['date'], $t['occasion']]);
    $from = pull($s['db'], $s['allan'], $s['l']);
    eq(['Two'], array_column(live($from['beers']), 'name'));
    eq([$s['ids']['puddi']], array_column(live($from['tastings']), 'user_id'));
    eq(['approved', 2], [me_of($s, 'allan')['requests'][0]['status'], me_of($s, 'allan')['requests'][0]['done']]);
    eq([], me_of($s, 'puddi')['requests'], 'answered: gone from the owner');
    eq([['id' => $s['ids']['allan'], 'display_name' => 'Lord Allan']], me_of($s, 'puddi')['collections'][1]['guests']);
}

function test_request_approved_copy_keeps_the_source_and_reaches_phones(): void {
    $s = request_setup();
    $before = pull($s['db'], $s['puddi'], $s['p'])['rev'];
    answer($s, send_request($s, [U1], false)[1]['id'], true);
    eq(2, count(live(pull($s['db'], $s['allan'], $s['l'])['beers'])));
    $news = pull($s['db'], $s['puddi'], $s['p'], $before);
    eq([1, 1], [count($news['beers']), count($news['tastings'])]);
    ok($news['beers'][0]['uid'] !== U1 && preg_match(UUID_RE, $news['beers'][0]['uid']) === 1, 'its own uid');
}

function test_request_rejected_or_withdrawn_changes_nothing(): void {
    $s = request_setup();
    $id = send_request($s, [U1], true)[1]['id'];
    eq(200, answer($s, $id, false)[0]);
    eq([], pull($s['db'], $s['puddi'], $s['p'])['beers']);
    eq('rejected', me_of($s, 'allan')['requests'][0]['status']);
    eq(409, answer($s, $id, true)[0], 'answered once');
    $rm = fn($who, $id) => handle($s['db'], 'POST', 'request_remove', [], ['id' => $id], $s[$who])[0];
    eq(404, $rm('puddi', $id));
    eq(200, $rm('allan', $id));
    eq([], me_of($s, 'allan')['requests']);
    $id = send_request($s, [U1], true)[1]['id'];
    eq(200, $rm('allan', $id)); // withdrawn while waiting
    eq(404, answer($s, $id, true)[0]);
    eq(2, count(live(pull($s['db'], $s['allan'], $s['l'])['beers'])));
}

function test_request_answered_twice_applies_once(): void {
    $s = request_setup();
    $id = send_request($s, [U1], false)[1]['id'];
    eq(200, answer($s, $id, true)[0]);
    eq(409, answer($s, $id, true)[0]);
    eq(1, count(pull($s['db'], $s['puddi'], $s['p'])['beers']));
}

function test_request_only_the_owner_answers(): void {
    $s = request_setup();
    $id = send_request($s, [U1], true)[1]['id'];
    eq(404, answer($s, $id, true, 'allan')[0], 'not even an administrator');
    eq(404, answer($s, $id, true, 'bo')[0]);
    eq([], pull($s['db'], $s['puddi'], $s['p'])['beers']);
}

function test_request_refused_when_it_makes_no_sense(): void {
    $s = request_setup();
    eq(403, send_request($s, [U1], true, null, 'bo')[0], 'not in the source');
    eq([400, 'bad_collection'], [send_request($s, [U1], true, $s['l'])[0], send_request($s, [U1], true, $s['l'])[1]['error']]);
    eq([400, 'bad_collection'], [send_request($s, [U1], true, 999)[0], send_request($s, [U1], true, 999)[1]['error']]);
    eq([400, 'bad_collection'], [send_request($s, [U1], true, $s['p'], 'puddi')[0], send_request($s, [U1], true, $s['p'], 'puddi')[1]['error']], 'own collection needs no asking');
    eq([400, 'nothing_to_send'], [send_request($s, ['33333333-3333-4333-8333-333333333333'], true)[0], send_request($s, ['33333333-3333-4333-8333-333333333333'], true)[1]['error']]);
    eq([400, 'nothing_to_send'], [send_request($s, [U1], true, $s['b'], 'puddi')[0], send_request($s, [U1], true, $s['b'], 'puddi')[1]['error']], 'only beers I have tasted');
    eq(400, send_request($s, ['x'], true)[0]);
    eq(200, send_request($s, [U1], true)[0]);
    eq('nothing_to_send', send_request($s, [U1], true)[1]['error'], 'already waiting for an answer');
}

function test_request_never_overwrites(): void {
    $s = request_setup();
    $allan = $s['ids']['allan'];
    // Puddi's collection has the beer in another spelling, with a style of its own and no strength; Allan has another tasting there
    push($s['db'], $s['puddi'], $s['p'], [['uid' => '33333333-3333-4333-8333-333333333333', 'set' => ['name' => 'ærø ale', 'brewery' => ' RISE ', 'style' => 'Bitter']]]);
    $id = send_request($s, [U1], true)[1]['id'];
    eq([1, 0], [($j = answer($s, $id, true)[1])['done'], $j['kept']]);
    $b = pull($s['db'], $s['puddi'], $s['p'])['beers'];
    eq([1, 'ærø ale', 'Bitter', 5.5], [count($b), $b[0]['name'], $b[0]['style'], $b[0]['abv']]);
    push($s['db'], $s['allan'], $s['l'], [['uid' => '44444444-4444-4444-8444-444444444444', 'set' => ['name' => 'Ærø Ale', 'brewery' => 'Rise']]],
        [['beer_uid' => '44444444-4444-4444-8444-444444444444', 'set' => ['rating' => 1]]]);
    $id = send_request($s, ['44444444-4444-4444-8444-444444444444'], true)[1]['id'];
    eq([0, 1], [($j = answer($s, $id, true)[1])['done'], $j['kept']], 'another tasting of mine is there already');
    eq(4.0, pull($s['db'], $s['puddi'], $s['p'])['tastings'][0]['rating']);
    ok(in_array('44444444-4444-4444-8444-444444444444', array_column(live(pull($s['db'], $s['allan'], $s['l'])['beers']), 'uid'), true), 'stays');
}

function test_request_beer_gone_or_sender_out_meanwhile_is_kept(): void {
    $s = request_setup();
    $id = send_request($s, [U1, U2], true)[1]['id'];
    push($s['db'], $s['allan'], $s['l'], [['uid' => U2, 'delete' => true]]);
    eq([1, 1], [($j = answer($s, $id, true)[1])['done'], $j['kept']]);
    $s = request_setup();
    $id = send_request($s, [U1], true)[1]['id'];
    $s['db']->exec("DELETE FROM members WHERE collection_id = {$s['l']} AND user_id = {$s['ids']['allan']}");
    eq([0, 1], [($j = answer($s, $id, true)[1])['done'], $j['kept']]);
}

function test_request_takes_the_photos_along(): void {
    $s = request_setup();
    $cfg = image_cfg();
    $bytes = jpeg_bytes('q'); $name = hash('sha256', $bytes) . '.jpg';
    $lost = jpeg_bytes('z'); $lostName = hash('sha256', $lost) . '.jpg';
    put_image($s['db'], $s['allan'], $s['l'], $bytes, null, $cfg); put_image($s['db'], $s['allan'], $s['l'], $lost, null, $cfg);
    push($s['db'], $s['allan'], $s['l'], [['uid' => U1, 'images_add' => [$name, $lostName]]]);
    unlink(image_path($cfg, $s['l'], $lostName));
    eq(200, answer($s, send_request($s, [U1], true)[1]['id'], true, 'puddi', $cfg)[0]);
    eq([$name], pull($s['db'], $s['puddi'], $s['p'])['beers'][0]['images'], 'one the server has lost is left out');
    $j = handle($s['db'], 'GET', 'image', ['collection' => (string)$s['p'], 'name' => $name], null, $s['puddi'], $cfg)[1];
    eq($bytes, file_get_contents($j['_file']));
}

function test_admin_sets_the_owner(): void {
    [$db, $a, $pid] = admin_setup();
    $c = handle($db, 'POST', 'admin/collections', [], ['name' => 'Puddis'], $a)[1]['id'];
    $save = fn($b) => handle($db, 'POST', 'admin/collection', [], ['id' => $c] + $b, $a)[0];
    eq(200, $save(['owner_id' => $pid]));
    $get = fn() => handle($db, 'GET', 'admin/collections', [], null, $a)[1]['collections'][0];
    eq([$pid, [$pid]], [$get()['owner_id'], $get()['member_ids']], 'the owner is always a member');
    eq(200, $save(['member_ids' => []]));
    eq([$pid], $get()['member_ids']);
    eq(400, $save(['owner_id' => 999]));
    eq(200, $save(['owner_id' => 0]));
    eq(0, $get()['owner_id']);
}

function test_migrate_adds_owner_to_old_collections_table(): void {
    $db = db_connect(['dsn' => 'sqlite::memory:']);
    $db->exec("CREATE TABLE collections (id INTEGER PRIMARY KEY AUTOINCREMENT, name VARCHAR(100) NOT NULL DEFAULT '', created BIGINT NOT NULL DEFAULT 0)");
    $db->exec("CREATE TABLE meta (k VARCHAR(32) NOT NULL PRIMARY KEY, v BIGINT NOT NULL DEFAULT 0)");
    $db->exec("INSERT INTO meta VALUES ('rev', 7), ('schema', 1)"); // a 2.8 server
    $db->exec("INSERT INTO collections (name) VALUES ('Magnum Opus')");
    ensure_schema($db);
    eq(0, (int)$db->query('SELECT owner_id FROM collections')->fetchColumn());
    eq(0, (int)$db->query('SELECT COUNT(*) FROM requests')->fetchColumn());
}

function test_request_no_answer_and_no_are_different_tastings(): void {
    $s = request_setup();
    answer($s, send_request($s, [U1], false)[1]['id'], true);
    push($s['db'], $s['allan'], $s['l'], [], [['beer_uid' => U1, 'set' => ['buy_again' => false]]]);
    eq([0, 1], [($j = answer($s, send_request($s, [U1], true)[1]['id'], true)[1])['done'], $j['kept']]);
    eq(2, count(live(pull($s['db'], $s['allan'], $s['l'])['beers'])));
}
