<?php
declare(strict_types=1);

// Beers offered to a collection someone else owns. Nothing changes in either collection until the owner says yes; then the
// server moves or copies them by the same rules as the clients do between one's own collections (web/js/core/transfer.js).

const REQUEST_MAX_BEERS = 5000;

/** Pending requests to my collections, and my own until I remove them. */
function requests_of(PDO $db, int $me): array {
    $q = $db->prepare("SELECT r.*, c.name AS collection, c.owner_id, s.display_name AS sender, o.display_name AS owner,
            (SELECT COUNT(*) FROM request_beers b WHERE b.request_id = r.id) AS n
        FROM requests r JOIN collections c ON c.id = r.to_id JOIN users s ON s.id = r.user_id LEFT JOIN users o ON o.id = c.owner_id
        WHERE r.user_id = ? OR (c.owner_id = ? AND r.status = 'pending') ORDER BY r.id");
    $q->execute([$me, $me]);
    return array_map(fn($r) => ['id' => (int)$r['id'], 'incoming' => (int)$r['owner_id'] === $me && $r['status'] === 'pending', 'user' => $r['sender'],
        'owner' => (string)$r['owner'], 'collection' => $r['collection'], 'move' => (bool)$r['move'], 'status' => $r['status'],
        'n' => (int)$r['n'], 'done' => (int)$r['done'], 'kept' => (int)$r['kept']], $q->fetchAll());
}

/** Request $id with its collection's owner; 404 for everyone but the sender and the owner. */
function request_for(PDO $db, array $u, $id): array {
    $q = $db->prepare('SELECT r.*, c.owner_id FROM requests r JOIN collections c ON c.id = r.to_id WHERE r.id = ?');
    $q->execute([(int)$id]);
    $r = $q->fetch();
    if (!$r || !in_array($u['id'], [(int)$r['user_id'], (int)$r['owner_id']], true)) fail(404, 'not_found');
    return $r;
}

function request_uids(PDO $db, int $id): array {
    $q = $db->prepare('SELECT beer_uid FROM request_beers WHERE request_id = ?');
    $q->execute([$id]);
    return $q->fetchAll(PDO::FETCH_COLUMN);
}

/** [uid => beer row] of collection $c, and [uid => $user's tasting row]; deleted ones left out. */
function beers_and_tastings(PDO $db, int $c, int $user): array {
    $q = $db->prepare('SELECT * FROM beers WHERE collection_id = ? AND deleted = 0');
    $q->execute([$c]);
    $beers = array_column($q->fetchAll(), null, 'uid');
    $q = $db->prepare('SELECT t.* FROM tastings t JOIN beers b ON b.uid = t.beer_uid WHERE b.collection_id = ? AND b.deleted = 0 AND t.user_id = ? AND t.deleted = 0');
    $q->execute([$c, $user]);
    return [$beers, array_column($q->fetchAll(), null, 'beer_uid')];
}

function route_request_create(PDO $db, array $req): array {
    $u = current_user($db, $req['server']);
    $b = $req['body'] ?? [];
    $from = collection_for($db, $u, $b['from'] ?? 0);
    $to = (int)($b['to'] ?? 0);
    $q = $db->prepare('SELECT c.owner_id FROM collections c JOIN users o ON o.id = c.owner_id AND o.disabled = 0 WHERE c.id = ?');
    $q->execute([$to]);
    $owner = (int)$q->fetchColumn();
    if (!$owner || $owner === $u['id'] || $to === $from) fail(400, 'bad_collection');
    if (!is_array($b['uids'] ?? null)) fail(400, 'bad_request');
    if (count($b['uids']) > REQUEST_MAX_BEERS) fail(400, 'too_long');
    $uids = array_unique(array_map('clean_uid', array_values($b['uids'])));
    $db->beginTransaction();
    $db->exec("UPDATE meta SET v = v WHERE k = 'rev'"); // one at a time, so a double tap does not send twice
    [, $mine] = beers_and_tastings($db, $from, $u['id']);
    $q = $db->prepare("SELECT b.beer_uid FROM request_beers b JOIN requests r ON r.id = b.request_id WHERE r.user_id = ? AND r.to_id = ? AND r.status = 'pending'");
    $q->execute([$u['id'], $to]);
    $waiting = array_flip($q->fetchAll(PDO::FETCH_COLUMN));
    $uids = array_values(array_filter($uids, fn($x) => isset($mine[$x]) && !isset($waiting[$x])));
    if (!$uids) fail(400, 'nothing_to_send');
    $db->prepare('INSERT INTO requests (user_id, from_id, to_id, move, status, created) VALUES (?, ?, ?, ?, ?, ?)')
        ->execute([$u['id'], $from, $to, empty($b['move']) ? 0 : 1, 'pending', now_ms()]);
    $id = (int)$db->lastInsertId();
    $ins = $db->prepare('INSERT INTO request_beers (request_id, beer_uid) VALUES (?, ?)');
    foreach ($uids as $x) $ins->execute([$id, $x]);
    $db->commit();
    return ['id' => $id, 'n' => count($uids)];
}

/** What is offered, for the owner to look at first. */
function route_request_get(PDO $db, array $req): array {
    $r = request_for($db, current_user($db, $req['server']), $req['query']['id'] ?? 0);
    [$beers, $mine] = beers_and_tastings($db, (int)$r['from_id'], (int)$r['user_id']);
    $out = [];
    foreach (request_uids($db, (int)$r['id']) as $x) {
        if (isset($beers[$x], $mine[$x])) $out[] = ['name' => $beers[$x]['name'], 'brewery' => $beers[$x]['brewery'], 'style' => $beers[$x]['style'],
            'rating' => (float)$mine[$x]['rating'], 'date' => $mine[$x]['date']];
    }
    return ['beers' => $out];
}

function route_request_answer(PDO $db, array $req): array {
    $u = current_user($db, $req['server']);
    $b = $req['body'] ?? [];
    @set_time_limit(300); // hundreds of photos to copy
    $db->beginTransaction();
    $db->exec("UPDATE meta SET v = v WHERE k = 'rev'"); // the lock first (see next_rev), so two answers cannot both find it pending
    $r = request_for($db, $u, $b['id'] ?? 0);
    if ((int)$r['owner_id'] !== $u['id']) fail(404, 'not_found');
    if ($r['status'] !== 'pending') fail(409, 'already_answered');
    [$done, $kept] = empty($b['approve']) ? [0, 0] : apply_request($db, $req['cfg'], $r);
    $db->prepare('UPDATE requests SET status = ?, done = ?, kept = ? WHERE id = ?')->execute([empty($b['approve']) ? 'rejected' : 'approved', $done, $kept, $r['id']]);
    $db->commit();
    return ['done' => $done, 'kept' => $kept];
}

/** The sender withdraws a waiting request, or puts an answered one away. */
function route_request_remove(PDO $db, array $req): array {
    $u = current_user($db, $req['server']);
    $db->beginTransaction();
    $db->exec("UPDATE meta SET v = v WHERE k = 'rev'");
    $r = request_for($db, $u, $req['body']['id'] ?? 0);
    if ((int)$r['user_id'] !== $u['id']) fail(404, 'not_found');
    $db->prepare('DELETE FROM request_beers WHERE request_id = ?')->execute([$r['id']]);
    $db->prepare('DELETE FROM requests WHERE id = ?')->execute([$r['id']]);
    $db->commit();
    return [];
}

/** Same beer: name and brewery, ignoring case and spacing, like normKey in the clients. */
function norm_key(array $b): string {
    $s = trim(preg_replace('/\s+/u', ' ', $b['name'])) . '|' . trim(preg_replace('/\s+/u', ' ', $b['brewery']));
    if (function_exists('mb_strtolower')) return mb_strtolower($s, 'UTF-8');
    return strtr(strtolower($s), ['Æ' => 'æ', 'Ø' => 'ø', 'Å' => 'å', 'Ä' => 'ä', 'Ö' => 'ö', 'Ü' => 'ü', 'É' => 'é', 'È' => 'è', 'Ê' => 'ê', 'Á' => 'á', 'À' => 'à',
        'Â' => 'â', 'Í' => 'í', 'Î' => 'î', 'Ó' => 'ó', 'Ô' => 'ô', 'Ú' => 'ú', 'Ñ' => 'ñ', 'Ç' => 'ç', 'Š' => 'š', 'Č' => 'č', 'Ž' => 'ž', 'Ř' => 'ř', 'Ł' => 'ł', 'Ż' => 'ż']);
}

function new_uid(): string {
    $h = bin2hex(random_bytes(16));
    return substr($h, 0, 8) . '-' . substr($h, 8, 4) . '-4' . substr($h, 13, 3) . '-a' . substr($h, 17, 3) . '-' . substr($h, 20);
}

/** Carries out request $r inside the caller's transaction: [done, kept]. Kept = gone or out of reach meanwhile, or the sender has another tasting there. */
function apply_request(PDO $db, array $cfg, array $r): array {
    [$user, $from, $to] = [(int)$r['user_id'], (int)$r['from_id'], (int)$r['to_id']];
    $uids = request_uids($db, (int)$r['id']);
    if (!is_member($db, $user, $from)) return [0, count($uids)];
    [$source, $mine] = beers_and_tastings($db, $from, $user);
    [$target, $theirs] = beers_and_tastings($db, $to, $user);
    $byKey = [];
    foreach ($target as $x) $byKey[norm_key($x)] = $x;
    $others = $db->prepare('SELECT COUNT(*) FROM tastings WHERE beer_uid = ? AND user_id <> ? AND deleted = 0');
    $facts = array_keys(BEER_FIELDS);
    $fields = array_keys(TASTING_FIELDS);
    $put = function (string $table, string $where, array $key, array $set) use ($db) {
        $db->prepare("UPDATE $table SET " . implode(', ', array_map(fn($k) => "$k = ?", array_keys($set))) . " WHERE $where")->execute([...array_values($set), ...$key]);
    };
    $rev = next_rev($db);
    $done = $kept = 0;
    foreach ($uids as $uid) {
        $beer = $source[$uid] ?? null;
        $t = $mine[$uid] ?? null;
        if (!$beer || !$t) { $kept++; continue; }
        $there = $byKey[norm_key($beer)] ?? null;
        $old = $there ? $theirs[$there['uid']] ?? null : null;
        $tasting = array_intersect_key($t, array_flip($fields));
        if ($old && array_intersect_key($old, $tasting) !== $tasting) { $kept++; continue; }

        $have = split_images($there['images'] ?? '');
        $add = [];
        foreach (array_diff(split_images($beer['images']), $have) as $name) {
            if (count($have) + count($add) < MAX_IMAGES && copy_image($db, $cfg, $from, $to, $name)) $add[] = $name;
        }
        if (!$there) {
            $there = ['uid' => new_uid(), 'images' => ''];
            $db->prepare('INSERT INTO beers (uid, collection_id, created_by, updated_by, created, images, rev) VALUES (?, ?, ?, ?, ?, ?, ?)')
                ->execute([$there['uid'], $to, $user, $user, now_ms(), '', $rev]);
        }
        $set = array_filter(array_intersect_key($beer, array_flip($facts)), fn($v, $k) => $v !== null && $v !== '' && ($there[$k] ?? '') === '', ARRAY_FILTER_USE_BOTH);
        if ($add) $set['images'] = implode("\n", [...$have, ...$add]);
        if ($set) $put('beers', 'uid = ?', [$there['uid']], $set + ['rev' => $rev, 'updated_by' => $user]);
        if (!$old) {
            // a tasting removed there earlier still has its row
            $db->prepare('DELETE FROM tastings WHERE beer_uid = ? AND user_id = ?')->execute([$there['uid'], $user]);
            $cols = ['beer_uid' => $there['uid'], 'user_id' => $user, 'rev' => $rev] + $tasting;
            $db->prepare('INSERT INTO tastings (' . implode(', ', array_keys($cols)) . ') VALUES (' . implode(', ', array_fill(0, count($cols), '?')) . ')')->execute(array_values($cols));
        }
        $byKey[norm_key($beer)] = $set + $there; // the same beer twice in one request
        $theirs[$there['uid']] = $tasting;

        if ($r['move']) {
            $put('tastings', 'beer_uid = ? AND user_id = ?', [$uid, $user], ['deleted' => 1, 'rev' => $rev]);
            $others->execute([$uid, $user]);
            if (!(int)$others->fetchColumn()) $put('beers', 'uid = ?', [$uid], ['deleted' => 1, 'rev' => $rev, 'updated_by' => $user]);
        }
        $done++;
    }
    return [$done, $kept];
}

/** A photo from one collection's folder to another's; false when the server has lost it. */
function copy_image(PDO $db, array $cfg, int $from, int $to, string $name): bool {
    [$src, $dst] = [image_path($cfg, $from, $name), image_path($cfg, $to, $name)];
    if (!is_file($src)) return false;
    if (!is_file($dst)) store_image($dst, (string)file_get_contents($src));
    $q = $db->prepare('SELECT 1 FROM images WHERE collection_id = ? AND name = ?');
    $q->execute([$to, $name]);
    if (!$q->fetch()) $db->prepare('INSERT INTO images (name, collection_id, created) VALUES (?, ?, ?)')->execute([$name, $to, now_ms()]);
    return true;
}
