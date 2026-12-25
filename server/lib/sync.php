<?php
declare(strict_types=1);

// field => [type, max length]. Types: s = string, n = number or null, r = rating, d = date, i = count, b = flag, o = occasion, lat/lng.
const BEER_FIELDS = ['name' => ['s', 200], 'brewery' => ['s', 200], 'style' => ['s', 100], 'country' => ['s', 100],
    'abv' => ['n', 0], 'ibu' => ['n', 0], 'blg' => ['n', 0], 'ebc' => ['s', 50], 'bottle_size' => ['s', 50], 'barcode' => ['s', 20]];
const TASTING_FIELDS = ['rating' => ['r', 0], 'notes' => ['s', 10000], 'date' => ['d', 0], 'place' => ['s', 200],
    'lat' => ['lat', 0], 'lng' => ['lng', 0], 'count' => ['i', 0], 'price' => ['n', 0], 'currency' => ['s', 10], 'wish' => ['b', 0],
    'tags' => ['s', 500], 'buy_again' => ['nb', 0], 'occasion' => ['o', 0]];
const UUID_RE = '/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/';

/** Checks and normalizes one value; 400 on anything a correct client would never send. */
function clean_value(string $type, int $max, $v) {
    $num = fn($v) => (is_int($v) || is_float($v)) && is_finite((float)$v);
    switch ($type) {
        case 's':
            if (!is_string($v)) fail(400, 'bad_value');
            if (text_len($v) > $max) fail(400, 'too_long');
            return $v;
        case 'n': if ($v === null) return null; if (!$num($v)) fail(400, 'bad_value'); return (float)$v;
        case 'lat': case 'lng':
            if ($v === null) return null;
            $lim = $type === 'lat' ? 90 : 180;
            if (!$num($v) || abs((float)$v) > $lim) fail(400, 'bad_value');
            return (float)$v;
        case 'r':
            if (!$num($v) || $v < 0 || $v > 5 || fmod((float)$v * 2, 1.0) != 0.0) fail(400, 'bad_value');
            return (float)$v;
        case 'd':
            if (!is_string($v) || ($v !== '' && (!preg_match('/^\d{4}-\d{2}-\d{2}$/', $v) || !checkdate((int)substr($v, 5, 2), (int)substr($v, 8, 2), (int)substr($v, 0, 4))))) fail(400, 'bad_value');
            return $v;
        case 'i': if (!is_int($v) || $v < 1 || $v > 100000) fail(400, 'bad_value'); return $v;
        case 'b': if (!is_bool($v) && $v !== 0 && $v !== 1) fail(400, 'bad_value'); return $v ? 1 : 0;
        case 'o': if (!in_array($v, ['', 'private', 'lodge', 'both'], true)) fail(400, 'bad_value'); return $v; // tasted privately, with the lodge, or both
        case 'nb': if ($v === null) return null; if (!is_bool($v) && $v !== 0 && $v !== 1) fail(400, 'bad_value'); return $v ? 1 : 0;
    }
    fail(400, 'bad_value');
}

function clean_set($set, array $fields): array {
    if ($set === null) return [];
    if (!is_array($set)) fail(400, 'bad_request');
    $out = [];
    foreach ($set as $k => $v) {
        if (!isset($fields[$k])) fail(400, 'bad_field');
        $out[$k] = clean_value($fields[$k][0], $fields[$k][1], $v);
    }
    return $out;
}

function clean_uid($v): string {
    $u = strtolower((string)$v);
    if (!is_string($v) || !preg_match(UUID_RE, $u)) fail(400, 'bad_uid');
    return $u;
}

const MAX_IMAGES = 100;

function image_names($v): array {
    if ($v === null) return [];
    if (!is_array($v)) fail(400, 'bad_request');
    if (count($v) > MAX_IMAGES) fail(400, 'too_long');
    foreach ($v as $n) if (!is_string($n) || !preg_match('/^[0-9a-f]{64}\.jpg$/', $n)) fail(400, 'bad_image_name');
    return array_values($v);
}

function collection_for(PDO $db, array $u, $c): int {
    $c = (int)$c;
    if (!is_member($db, $u['id'], $c)) fail(403, 'forbidden');
    return $c;
}

function out_beer(array $r): array {
    $f = fn($v) => $v === null ? null : (float)$v;
    return ['uid' => $r['uid'], 'name' => $r['name'], 'brewery' => $r['brewery'], 'style' => $r['style'], 'country' => $r['country'],
        'abv' => $f($r['abv']), 'ibu' => $f($r['ibu']), 'blg' => $f($r['blg']), 'ebc' => $r['ebc'], 'bottle_size' => $r['bottle_size'],
        'barcode' => $r['barcode'], 'images' => split_images($r['images']), 'created_by' => (int)$r['created_by'],
        'deleted' => (bool)$r['deleted'], 'rev' => (int)$r['rev']];
}

function out_tasting(array $r): array {
    $f = fn($v) => $v === null ? null : (float)$v;
    return ['beer_uid' => $r['beer_uid'], 'user_id' => (int)$r['user_id'], 'rating' => (float)$r['rating'], 'notes' => (string)$r['notes'],
        'date' => $r['date'], 'place' => $r['place'], 'lat' => $f($r['lat']), 'lng' => $f($r['lng']), 'count' => (int)$r['count'],
        'price' => $f($r['price']), 'currency' => $r['currency'], 'wish' => (bool)$r['wish'],
        'tags' => (string)$r['tags'], 'buy_again' => $r['buy_again'] === null ? null : (bool)$r['buy_again'], 'occasion' => $r['occasion'],
        'deleted' => (bool)$r['deleted'], 'rev' => (int)$r['rev']];
}

function split_images(?string $s): array { return array_values(array_filter(explode("\n", (string)$s), fn($x) => $x !== '')); }

function route_pull(PDO $db, array $req): array {
    $u = current_user($db, $req['server']);
    $c = collection_for($db, $u, $req['query']['collection'] ?? 0);
    $since = max(0, (int)($req['query']['since'] ?? 0));
    // one snapshot for both reads: otherwise a push landing between them could hand out a rev past a beer never sent
    $db->beginTransaction();
    $q = $db->prepare('SELECT * FROM beers WHERE collection_id = ? AND rev > ? ORDER BY rev');
    $q->execute([$c, $since]);
    $beers = array_map('out_beer', $q->fetchAll());
    $q = $db->prepare('SELECT t.* FROM tastings t JOIN beers b ON b.uid = t.beer_uid WHERE b.collection_id = ? AND t.rev > ? ORDER BY t.rev');
    $q->execute([$c, $since]);
    $tastings = array_map('out_tasting', $q->fetchAll());
    $db->commit();
    $rev = max([$since, ...array_column($beers, 'rev'), ...array_column($tastings, 'rev')]);
    return ['rev' => $rev, 'beers' => $beers, 'tastings' => $tastings];
}

function route_push(PDO $db, array $req): array {
    $u = current_user($db, $req['server']);
    $b = $req['body'] ?? [];
    $c = collection_for($db, $u, $b['collection'] ?? 0);
    if (!is_array($b['beers'] ?? []) || !is_array($b['tastings'] ?? [])) fail(400, 'bad_request');

    // validate everything before writing anything: a malformed request changes nothing
    $beers = [];
    foreach ($b['beers'] ?? [] as $x) {
        if (!is_array($x)) fail(400, 'bad_request');
        $beers[] = ['uid' => clean_uid($x['uid'] ?? null), 'set' => clean_set($x['set'] ?? null, BEER_FIELDS),
            'add' => image_names($x['images_add'] ?? null), 'remove' => image_names($x['images_remove'] ?? null), 'delete' => !empty($x['delete'])];
    }
    $tastings = [];
    foreach ($b['tastings'] ?? [] as $x) {
        if (!is_array($x)) fail(400, 'bad_request');
        $who = $x['user_id'] ?? $u['id'];
        if (!is_int($who)) fail(400, 'bad_request');
        $tastings[] = ['uid' => clean_uid($x['beer_uid'] ?? null), 'user' => $who, 'set' => clean_set($x['set'] ?? null, TASTING_FIELDS), 'delete' => !empty($x['delete'])];
    }

    $db->beginTransaction();
    $db->exec("UPDATE meta SET v = v WHERE k = 'rev'"); // take the counter lock first: see next_rev()
    $rev = null;
    $newRev = function () use ($db, &$rev): int { return $rev ??= next_rev($db); };
    $rejected = [];
    $getBeer = $db->prepare('SELECT * FROM beers WHERE uid = ?');

    foreach ($beers as $ch) {
        $getBeer->execute([$ch['uid']]);
        $row = $getBeer->fetch() ?: null;
        if ($row && (int)$row['collection_id'] !== $c) { $rejected[] = ['uid' => $ch['uid'], 'reason' => 'wrong_collection']; continue; }
        if ($ch['delete']) {
            if (!$row || $row['deleted']) continue;
            $q = $db->prepare('SELECT COUNT(*) FROM tastings WHERE beer_uid = ? AND user_id <> ? AND deleted = 0');
            $q->execute([$ch['uid'], $u['id']]);
            if ((int)$q->fetchColumn() > 0 && !$u['is_admin']) { $rejected[] = ['uid' => $ch['uid'], 'reason' => 'has_other_tastings']; continue; }
            $r = $newRev();
            $db->prepare('UPDATE beers SET deleted = 1, rev = ?, updated_by = ? WHERE uid = ?')->execute([$r, $u['id'], $ch['uid']]);
            $db->prepare('UPDATE tastings SET deleted = 1, rev = ? WHERE beer_uid = ? AND deleted = 0')->execute([$r, $ch['uid']]);
            continue;
        }
        if ($ch['add']) {
            $q = $db->prepare('SELECT COUNT(*) FROM images WHERE collection_id = ? AND name IN (' . implode(',', array_fill(0, count($ch['add']), '?')) . ')');
            $q->execute([$c, ...$ch['add']]);
            if ((int)$q->fetchColumn() !== count(array_unique($ch['add']))) { $rejected[] = ['uid' => $ch['uid'], 'reason' => 'missing_image']; continue; }
        }
        if (!$row) {
            if (!$ch['set'] && !$ch['add']) continue;
            $db->prepare('INSERT INTO beers (uid, collection_id, created_by, updated_by, created, images, rev) VALUES (?, ?, ?, ?, ?, ?, ?)')
                ->execute([$ch['uid'], $c, $u['id'], $u['id'], now_ms(), '', $newRev()]);
            $getBeer->execute([$ch['uid']]);
            $row = $getBeer->fetch();
        }
        $changes = [];
        foreach ($ch['set'] as $k => $v) if (!same_value($row[$k], $v)) $changes[$k] = $v;
        $images = split_images($row['images']);
        $newImages = array_values(array_diff(array_values(array_unique([...$images, ...$ch['add']])), $ch['remove']));
        if (count($newImages) > MAX_IMAGES) { $rejected[] = ['uid' => $ch['uid'], 'reason' => 'too_many_images']; continue; }
        if ($newImages !== $images) $changes['images'] = implode("\n", $newImages);
        if ($row['deleted'] && ($ch['set'] || $ch['add'])) $changes['deleted'] = 0; // an offline edit brings it back
        if (!$changes) continue;
        $sets = implode(', ', array_map(fn($k) => "$k = ?", array_keys($changes)));
        $db->prepare("UPDATE beers SET $sets, rev = ?, updated_by = ? WHERE uid = ?")->execute([...array_values($changes), $newRev(), $u['id'], $ch['uid']]);
    }

    $getTasting = $db->prepare('SELECT * FROM tastings WHERE beer_uid = ? AND user_id = ?');
    foreach ($tastings as $ch) {
        $getBeer->execute([$ch['uid']]);
        $beer = $getBeer->fetch() ?: null;
        if (!$beer || (int)$beer['collection_id'] !== $c) { $rejected[] = ['beer_uid' => $ch['uid'], 'reason' => 'unknown_beer']; continue; }
        // another member's vote: only with the right, and only for a member of this collection
        $who = $ch['user'];
        if ($who !== $u['id'] && (!($u['is_admin'] || $u['can_proxy']) || !is_member($db, $who, $c))) {
            $rejected[] = ['beer_uid' => $ch['uid'], 'user_id' => $who, 'reason' => 'forbidden']; continue;
        }
        $getTasting->execute([$ch['uid'], $who]);
        $row = $getTasting->fetch() ?: null;
        if ($who !== $u['id']) {
            // for someone else only the vote: the rating, a date on a new tasting, and a vote is no longer a wish
            $ch['set'] = array_intersect_key($ch['set'], ['rating' => 0, 'date' => 0]);
            if ($row && !$row['deleted']) unset($ch['set']['date']);
            if (($ch['set']['rating'] ?? 0) > 0) $ch['set']['wish'] = 0;
        }
        if ($ch['delete']) {
            if ($row && !$row['deleted']) $db->prepare('UPDATE tastings SET deleted = 1, rev = ? WHERE beer_uid = ? AND user_id = ?')->execute([$newRev(), $ch['uid'], $who]);
            continue;
        }
        if (!$ch['set']) continue;
        if (!$row) {
            $db->prepare('INSERT INTO tastings (beer_uid, user_id, notes, rev) VALUES (?, ?, ?, ?)')->execute([$ch['uid'], $who, '', $newRev()]);
            $getTasting->execute([$ch['uid'], $who]);
            $row = $getTasting->fetch();
        }
        $changes = [];
        foreach ($ch['set'] as $k => $v) if (!same_value($row[$k], $v)) $changes[$k] = $v;
        if ($row['deleted']) $changes['deleted'] = 0;
        if ($beer['deleted']) $db->prepare('UPDATE beers SET deleted = 0, rev = ? WHERE uid = ?')->execute([$newRev(), $ch['uid']]);
        if (!$changes) continue;
        $sets = implode(', ', array_map(fn($k) => "$k = ?", array_keys($changes)));
        $db->prepare("UPDATE tastings SET $sets, rev = ? WHERE beer_uid = ? AND user_id = ?")->execute([...array_values($changes), $newRev(), $ch['uid'], $who]);
    }
    $db->commit();

    $current = (int)$db->query("SELECT v FROM meta WHERE k = 'rev'")->fetchColumn();
    return ['rev' => $current, 'rejected' => $rejected];
}

/** Database value (string from MySQL, native from SQLite) equals the cleaned new value. */
function same_value($old, $new): bool {
    if ($new === null || $old === null) return $new === $old;
    if (is_float($new)) return abs((float)$old - $new) < 1e-9;
    if (is_int($new)) return (int)$old === $new;
    return (string)$old === $new;
}
