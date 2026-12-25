<?php
const U1 = '11111111-1111-4111-8111-111111111111';
const U2 = '22222222-2222-4222-8222-222222222222';

/** allan (admin) and puddi in collection L, bo outside it. Returns [db, L, allan, puddi, bo] (server arrays for the users). */
function sync_setup(): array {
    $db = fresh_db();
    $a = create_user($db, 'allan', 'Lord Allan', 'hemmelig1', true);
    $p = create_user($db, 'puddi', 'Lord Puddi', 'hemmelig1');
    create_user($db, 'lordbo', 'Lord Bo', 'hemmelig1');
    $db->exec("INSERT INTO collections (name) VALUES ('Magnum Opus')");
    $l = (int)$db->lastInsertId();
    $db->exec("INSERT INTO members (collection_id, user_id) VALUES ($l, $a), ($l, $p)");
    return [$db, $l, login_as($db, 'allan'), login_as($db, 'puddi'), login_as($db, 'lordbo')];
}

function push(PDO $db, array $as, int $c, array $beers = [], array $tastings = []): array {
    return handle($db, 'POST', 'sync', [], ['collection' => $c, 'beers' => $beers, 'tastings' => $tastings], $as);
}

function pull(PDO $db, array $as, int $c, int $since = 0): array {
    [$s, $j] = handle($db, 'GET', 'sync', ['collection' => (string)$c, 'since' => (string)$since], null, $as);
    eq(200, $s, 'pull ' . json_encode($j));
    return $j;
}

function test_push_then_pull_roundtrip(): void {
    [$db, $l, $a, $p] = sync_setup();
    [$s, $j] = push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'Ølfabrikken 🍺 IPA', 'abv' => 6.5, 'brewery' => 'Ølfabrikken']]],
        [['beer_uid' => U1, 'set' => ['rating' => 4, 'notes' => 'Frisk, citrus', 'date' => '2026-12-05', 'lat' => 55.67]]]);
    eq(200, $s, json_encode($j));
    eq([], $j['rejected']);
    $r = pull($db, $p, $l);
    eq($j['rev'], $r['rev']);
    eq(1, count($r['beers']));
    $b = $r['beers'][0];
    eq(U1, $b['uid']);
    eq('Ølfabrikken 🍺 IPA', $b['name']);
    eq(6.5, $b['abv']);
    eq(null, $b['ibu']);
    eq([], $b['images']);
    eq(false, $b['deleted']);
    eq(1, count($r['tastings']));
    $t = $r['tastings'][0];
    eq(4.0, $t['rating']);
    eq('Frisk, citrus', $t['notes']);
    eq(55.67, $t['lat']);
    eq(1, $t['count']);
    eq(false, $t['wish']);
    eq(handle($db, 'GET', 'me', [], null, $a)[1]['user']['id'], $t['user_id']);
}

function test_pull_since_returns_only_newer(): void {
    [$db, $l, $a, $p] = sync_setup();
    push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'A']]]);
    $rev = pull($db, $p, $l)['rev'];
    push($db, $a, $l, [['uid' => U2, 'set' => ['name' => 'B']]]);
    $r = pull($db, $p, $l, $rev);
    eq(['B'], array_column($r['beers'], 'name'));
    $r2 = pull($db, $p, $l, $r['rev']);
    eq([], $r2['beers']);
    eq($r['rev'], $r2['rev']);
}

function test_field_merge_keeps_both_edits(): void {
    [$db, $l, $a, $p] = sync_setup();
    push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'Pils']]]);
    push($db, $a, $l, [['uid' => U1, 'set' => ['style' => 'Pilsner']]]);
    push($db, $p, $l, [['uid' => U1, 'set' => ['abv' => 4.6]]]);
    $b = pull($db, $a, $l)['beers'][0];
    eq(['Pils', 'Pilsner', 4.6], [$b['name'], $b['style'], $b['abv']]);
}

function test_tasting_is_per_user(): void {
    [$db, $l, $a, $p] = sync_setup();
    push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'Pils']]], [['beer_uid' => U1, 'set' => ['rating' => 4]]]);
    push($db, $p, $l, [], [['beer_uid' => U1, 'set' => ['rating' => 2, 'notes' => 'Tynd']]]);
    $ts = pull($db, $a, $l)['tastings'];
    usort($ts, fn($x, $y) => $x['user_id'] <=> $y['user_id']);
    eq([4.0, 2.0], array_column($ts, 'rating'));
    eq(['', 'Tynd'], array_column($ts, 'notes'));
}

function test_same_push_twice_is_idempotent(): void {
    [$db, $l, $a] = sync_setup();
    $beers = [['uid' => U1, 'set' => ['name' => 'Pils', 'abv' => 4.6], 'images_remove' => [str_repeat('a', 64) . '.jpg']]];
    $tastings = [['beer_uid' => U1, 'set' => ['rating' => 3.5]]];
    $first = push($db, $a, $l, $beers, $tastings)[1]['rev'];
    $second = push($db, $a, $l, $beers, $tastings)[1];
    eq($first, $second['rev']);
    eq([], $second['rejected']);
    eq(1, (int)$db->query('SELECT COUNT(*) FROM beers')->fetchColumn());
    eq(1, (int)$db->query('SELECT COUNT(*) FROM tastings')->fetchColumn());
}

function test_non_member_forbidden(): void {
    [$db, $l, $a, , $bo] = sync_setup();
    push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'Pils']]]);
    eq([403, ['ok' => false, 'error' => 'forbidden']], handle($db, 'GET', 'sync', ['collection' => (string)$l, 'since' => '0'], null, $bo));
    eq(403, push($db, $bo, $l, [['uid' => U2, 'set' => ['name' => 'X']]])[0]);
    eq(401, handle($db, 'GET', 'sync', ['collection' => (string)$l], null, [])[0]);
}

function test_removed_member_forbidden(): void {
    [$db, $l, $a, $p] = sync_setup();
    pull($db, $p, $l);
    handle($db, 'POST', 'admin/collection', [], ['id' => $l, 'member_ids' => [handle($db, 'GET', 'me', [], null, $a)[1]['user']['id']]], $a);
    eq(403, handle($db, 'GET', 'sync', ['collection' => (string)$l, 'since' => '0'], null, $p)[0]);
    eq(403, push($db, $p, $l, [['uid' => U1, 'set' => ['name' => 'X']]])[0]);
}

function test_delete_blocked_by_other_tasting(): void {
    [$db, $l, $a, $p] = sync_setup();
    push($db, $p, $l, [['uid' => U1, 'set' => ['name' => 'Pils']]], [['beer_uid' => U1, 'set' => ['rating' => 3]]]);
    push($db, $a, $l, [], [['beer_uid' => U1, 'set' => ['rating' => 4]]]);
    // puddi created it, but allan has tasted it: puddi may not delete it
    eq([['uid' => U1, 'reason' => 'has_other_tastings']], push($db, $p, $l, [['uid' => U1, 'delete' => true]])[1]['rejected']);
    eq(false, pull($db, $p, $l)['beers'][0]['deleted']);
    // once allan removes his tasting, puddi can delete the beer
    push($db, $a, $l, [], [['beer_uid' => U1, 'delete' => true]]);
    eq([], push($db, $p, $l, [['uid' => U1, 'delete' => true]])[1]['rejected']);
    $r = pull($db, $a, $l);
    eq(true, $r['beers'][0]['deleted']);
    eq([true, true], array_column($r['tastings'], 'deleted'));
}

function test_admin_may_delete_tasted_beer(): void {
    [$db, $l, $a, $p] = sync_setup();
    push($db, $p, $l, [['uid' => U1, 'set' => ['name' => 'Pils']]], [['beer_uid' => U1, 'set' => ['rating' => 3]]]);
    eq([], push($db, $a, $l, [['uid' => U1, 'delete' => true]])[1]['rejected']);
}

function test_tasting_resurrects_deleted_beer(): void {
    [$db, $l, $a, $p] = sync_setup();
    push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'Pils']]]);
    push($db, $a, $l, [['uid' => U1, 'delete' => true]]);
    // puddi was offline and rated it meanwhile
    eq([], push($db, $p, $l, [], [['beer_uid' => U1, 'set' => ['rating' => 5]]])[1]['rejected']);
    $r = pull($db, $a, $l);
    eq(false, $r['beers'][0]['deleted']);
    eq(5.0, $r['tastings'][0]['rating']);
    eq([['beer_uid' => U2, 'reason' => 'unknown_beer']], push($db, $p, $l, [], [['beer_uid' => U2, 'set' => ['rating' => 1]]])[1]['rejected']);
}

function test_validation(): void {
    [$db, $l, $a] = sync_setup();
    $bad = fn(array $beers, array $tastings, string $err) => eq([400, ['ok' => false, 'error' => $err]], push($db, $a, $l, $beers, $tastings), $err);
    $beer = [['uid' => U1, 'set' => ['name' => 'Pils']]];
    $bad($beer, [['beer_uid' => U1, 'set' => ['rating' => 4.3]]], 'bad_value');
    $bad($beer, [['beer_uid' => U1, 'set' => ['rating' => 6]]], 'bad_value');
    $bad($beer, [['beer_uid' => U1, 'set' => ['date' => '5/12']]], 'bad_value');
    $bad($beer, [['beer_uid' => U1, 'set' => ['notes' => str_repeat('ø', 10001)]]], 'too_long');
    $bad([['uid' => U1, 'set' => ['name' => str_repeat('x', 201)]]], [], 'too_long');
    $bad([['uid' => U1, 'set' => ['owner' => 'me']]], [], 'bad_field');
    $bad([['uid' => U1, 'set' => ['abv' => 'strong']]], [], 'bad_value');
    $bad([['uid' => 'not-a-uuid', 'set' => ['name' => 'X']]], [], 'bad_uid');
    $bad([], [['beer_uid' => U1, 'set' => ['user_id' => 2]]], 'bad_field');
    eq(0, (int)$db->query('SELECT COUNT(*) FROM beers')->fetchColumn(), 'rejected request wrote nothing');
    eq(200, push($db, $a, $l, $beer, [['beer_uid' => U1, 'set' => ['rating' => 4.5, 'date' => '', 'notes' => str_repeat('ø', 10000)]]])[0]);
}

function test_wrong_collection_uid_rejected(): void {
    [$db, $l, $a] = sync_setup();
    push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'Pils']]]);
    $db->exec("INSERT INTO collections (name) VALUES ('Puddis')");
    $other = (int)$db->lastInsertId();
    $db->exec("INSERT INTO members (collection_id, user_id) SELECT $other, id FROM users WHERE username = 'allan'");
    eq([['uid' => U1, 'reason' => 'wrong_collection']], push($db, $a, $other, [['uid' => U1, 'set' => ['name' => 'Kapret']]])[1]['rejected']);
    eq([['beer_uid' => U1, 'reason' => 'unknown_beer']], push($db, $a, $other, [], [['beer_uid' => U1, 'set' => ['rating' => 1]]])[1]['rejected']);
    eq('Pils', pull($db, $a, $l)['beers'][0]['name']);
}

function test_too_many_images_rejected(): void {
    [$db, $l, $a] = sync_setup();
    $imgs = array_map(fn($i) => hash('sha256', (string)$i) . '.jpg', range(1, 101));
    [$s, $j] = push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'X'], 'images_add' => $imgs]]);
    eq([400, 'too_long'], [$s, $j['error'] ?? null]);
    // 100 already on the beer plus one more is turned away for that beer alone
    $ins = $db->prepare('INSERT INTO images (name, collection_id, created) VALUES (?, ?, 0)');
    foreach ($imgs as $n) $ins->execute([$n, $l]);
    [$s] = push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'X'], 'images_add' => array_slice($imgs, 0, 100)]]);
    eq(200, $s);
    [$s, $j] = push($db, $a, $l, [['uid' => U1, 'images_add' => [$imgs[100]]]]);
    eq([200, [['uid' => U1, 'reason' => 'too_many_images']]], [$s, $j['rejected']]);
    eq(100, count(pull($db, $a, $l)['beers'][0]['images']));
}

/** Records transactions, so the test can see that pull reads beers and tastings from one snapshot. */
class TxPdo extends PDO {
    public int $began = 0;
    public function beginTransaction(): bool { $this->began++; return parent::beginTransaction(); }
}

function test_pull_reads_one_snapshot(): void {
    $db = new TxPdo('sqlite::memory:', null, null, [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION, PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC]);
    migrate($db);
    create_user($db, 'allan', 'Lord Allan', 'hemmelig1', true);
    $db->exec("INSERT INTO collections (name) VALUES ('Magnum Opus')");
    $db->exec("INSERT INTO members (collection_id, user_id) VALUES (1, 1)");
    $as = login_as($db, 'allan');
    $db->began = 0;
    pull($db, $as, 1);
    ok($db->began >= 1, 'pull ran outside a transaction');
    ok(!$db->inTransaction(), 'pull left a transaction open');
}

/** The user id behind a login, from "me". */
function uid_of(PDO $db, array $as): int { return handle($db, 'GET', 'me', [], null, $as)[1]['user']['id']; }

/** A beer U1 in L, made by allan; puddi gets can_proxy when [right]. */
function proxy_setup(bool $right): array {
    [$db, $l, $a, $p, $bo] = sync_setup();
    push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'Hvede']]]);
    if ($right) $db->exec("UPDATE users SET can_proxy = 1 WHERE username = 'puddi'");
    return [$db, $l, $a, $p, $bo];
}

function tasting_of(PDO $db, array $as, int $l, int $user): ?array {
    foreach (pull($db, $as, $l)['tastings'] as $t) if ($t['user_id'] === $user && !$t['deleted']) return $t;
    return null;
}

function test_proxy_sets_others_rating(): void {
    [$db, $l, $a, $p] = proxy_setup(true);
    $aid = uid_of($db, $a);
    [$s, $j] = push($db, $p, $l, [], [['beer_uid' => U1, 'user_id' => $aid, 'set' => ['rating' => 4, 'date' => '2026-12-06']]]);
    eq(200, $s, json_encode($j));
    eq([], $j['rejected']);
    $t = tasting_of($db, $a, $l, $aid);
    eq(4.0, $t['rating']);
    eq('2026-12-06', $t['date']);
    eq(null, tasting_of($db, $a, $l, uid_of($db, $p))); // nothing written for puddi himself
}

function test_proxy_without_right_is_forbidden(): void {
    [$db, $l, $a, $p] = proxy_setup(false);
    $aid = uid_of($db, $a);
    [, $j] = push($db, $p, $l, [], [['beer_uid' => U1, 'user_id' => $aid, 'set' => ['rating' => 4]]]);
    eq([['beer_uid' => U1, 'user_id' => $aid, 'reason' => 'forbidden']], $j['rejected']);
    eq(null, tasting_of($db, $a, $l, $aid));
}

function test_proxy_target_must_be_member(): void {
    [$db, $l, $a, $p, $bo] = proxy_setup(true);
    $boid = (int)$db->query("SELECT id FROM users WHERE username = 'lordbo'")->fetchColumn();
    [, $j] = push($db, $p, $l, [], [['beer_uid' => U1, 'user_id' => $boid, 'set' => ['rating' => 4]]]);
    eq([['beer_uid' => U1, 'user_id' => $boid, 'reason' => 'forbidden']], $j['rejected']);
}

function test_admin_may_enter_for_others(): void {
    [$db, $l, $a, $p] = proxy_setup(false);
    $pid = uid_of($db, $p);
    [, $j] = push($db, $a, $l, [], [['beer_uid' => U1, 'user_id' => $pid, 'set' => ['rating' => 2.5]]]);
    eq([], $j['rejected']);
    eq(2.5, tasting_of($db, $a, $l, $pid)['rating']);
}

function test_proxy_delete_removes_others_tasting(): void {
    [$db, $l, $a, $p] = proxy_setup(true);
    $aid = uid_of($db, $a);
    push($db, $a, $l, [], [['beer_uid' => U1, 'set' => ['rating' => 3, 'notes' => 'min']]]);
    [, $j] = push($db, $p, $l, [], [['beer_uid' => U1, 'user_id' => $aid, 'delete' => true]]);
    eq([], $j['rejected']);
    eq(null, tasting_of($db, $a, $l, $aid));
}

function test_push_without_user_id_is_mine(): void {
    [$db, $l, $a, $p] = proxy_setup(true);
    push($db, $p, $l, [], [['beer_uid' => U1, 'set' => ['rating' => 5]]]);
    eq(5.0, tasting_of($db, $a, $l, uid_of($db, $p))['rating']);
    eq(null, tasting_of($db, $a, $l, uid_of($db, $a)));
}

function test_proxy_writes_only_the_vote(): void {
    [$db, $l, $a, $p] = proxy_setup(true);
    $aid = uid_of($db, $a);
    push($db, $a, $l, [], [['beer_uid' => U1, 'set' => ['rating' => 3, 'notes' => 'min', 'date' => '2026-11-01']]]);
    push($db, $p, $l, [], [['beer_uid' => U1, 'user_id' => $aid, 'set' => ['rating' => 4, 'notes' => 'puddis', 'place' => 'X', 'date' => '2026-12-06']]]);
    $t = tasting_of($db, $a, $l, $aid);
    eq(4.0, $t['rating']);
    eq('min', $t['notes']);
    eq('', $t['place']);
    eq('2026-11-01', $t['date']); // an existing tasting keeps its own date
}

function test_proxy_vote_takes_it_off_the_wishlist(): void {
    [$db, $l, $a, $p] = proxy_setup(true);
    $aid = uid_of($db, $a);
    push($db, $a, $l, [], [['beer_uid' => U1, 'set' => ['wish' => true]]]);
    push($db, $p, $l, [], [['beer_uid' => U1, 'user_id' => $aid, 'set' => ['rating' => 4]]]);
    eq(false, tasting_of($db, $a, $l, $aid)['wish']);
}

function test_tags_and_buy_again_round_trip(): void {
    [$db, $l, $a] = sync_setup();
    $aid = uid_of($db, $a);
    push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'Pils']]], [['beer_uid' => U1, 'set' => ['rating' => 4]]]);
    $t = tasting_of($db, $a, $l, $aid);
    eq('', $t['tags']);
    eq(null, $t['buy_again']);
    push($db, $a, $l, [], [['beer_uid' => U1, 'set' => ['tags' => 'citrus,coffee', 'buy_again' => true]]]);
    $t = tasting_of($db, $a, $l, $aid);
    eq('citrus,coffee', $t['tags']);
    eq(true, $t['buy_again']);
    push($db, $a, $l, [], [['beer_uid' => U1, 'set' => ['buy_again' => false]]]);
    eq(false, tasting_of($db, $a, $l, $aid)['buy_again']);
    push($db, $a, $l, [], [['beer_uid' => U1, 'set' => ['buy_again' => null]]]);
    eq(null, tasting_of($db, $a, $l, $aid)['buy_again']);
}

function test_tags_and_buy_again_validation(): void {
    [$db, $l, $a] = sync_setup();
    $beer = [['uid' => U1, 'set' => ['name' => 'Pils']]];
    eq([400, ['ok' => false, 'error' => 'bad_value']], push($db, $a, $l, $beer, [['beer_uid' => U1, 'set' => ['buy_again' => 'ja']]]));
    eq([400, ['ok' => false, 'error' => 'too_long']], push($db, $a, $l, $beer, [['beer_uid' => U1, 'set' => ['tags' => str_repeat('x', 501)]]]));
    eq(200, push($db, $a, $l, $beer, [['beer_uid' => U1, 'set' => ['tags' => str_repeat('x', 500), 'buy_again' => 1]]])[0]);
}

function test_proxy_drops_tags_and_buy_again(): void {
    [$db, $l, $a, $p] = proxy_setup(true);
    $aid = uid_of($db, $a);
    [$s, $j] = push($db, $p, $l, [], [['beer_uid' => U1, 'user_id' => $aid, 'set' => ['rating' => 4, 'tags' => 'citrus', 'buy_again' => false]]]);
    eq(200, $s);
    eq([], $j['rejected']);
    $t = tasting_of($db, $a, $l, $aid);
    eq(4.0, $t['rating']);
    eq('', $t['tags']);
    eq(null, $t['buy_again']);
}

function test_occasion_round_trip_and_validation(): void {
    [$db, $l, $a] = sync_setup();
    $aid = uid_of($db, $a);
    push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'Pils']]], [['beer_uid' => U1, 'set' => ['rating' => 4]]]);
    eq('', tasting_of($db, $a, $l, $aid)['occasion']);
    foreach (['private', 'lodge', 'both', ''] as $v) {
        push($db, $a, $l, [], [['beer_uid' => U1, 'set' => ['occasion' => $v]]]);
        eq($v, tasting_of($db, $a, $l, $aid)['occasion']);
    }
    eq(4.0, tasting_of($db, $a, $l, $aid)['rating']);
    foreach (['bar', null, 1] as $v) eq([400, ['ok' => false, 'error' => 'bad_value']], push($db, $a, $l, [], [['beer_uid' => U1, 'set' => ['occasion' => $v]]]));
}

function test_proxy_cannot_set_occasion(): void {
    [$db, $l, $a, $p] = proxy_setup(true);
    $aid = uid_of($db, $a);
    push($db, $p, $l, [], [['beer_uid' => U1, 'user_id' => $aid, 'set' => ['rating' => 4, 'occasion' => 'lodge']]]);
    eq('', tasting_of($db, $a, $l, $aid)['occasion']);
}
