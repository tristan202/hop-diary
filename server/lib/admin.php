<?php
declare(strict_types=1);

function require_admin(PDO $db, array $req): array {
    $u = current_user($db, $req['server']);
    if (!$u['is_admin']) fail(403, 'forbidden');
    return $u;
}

function route_admin_users(PDO $db, array $req): array {
    require_admin($db, $req);
    $rows = $db->query('SELECT id, username, display_name, is_admin, can_proxy, disabled FROM users ORDER BY username')->fetchAll();
    return ['users' => array_map(fn($r) => ['id' => (int)$r['id'], 'username' => $r['username'], 'display_name' => $r['display_name'],
        'is_admin' => (bool)$r['is_admin'], 'can_proxy' => (bool)$r['can_proxy'], 'disabled' => (bool)$r['disabled']], $rows)];
}

function route_admin_create_user(PDO $db, array $req): array {
    require_admin($db, $req);
    $b = $req['body'] ?? [];
    return ['id' => create_user($db, (string)($b['username'] ?? ''), (string)($b['display_name'] ?? ''), (string)($b['password'] ?? ''), !empty($b['is_admin']))];
}

function route_admin_update_user(PDO $db, array $req): array {
    $me = require_admin($db, $req);
    $b = $req['body'] ?? [];
    $id = (int)($b['id'] ?? 0);
    $q = $db->prepare('SELECT 1 FROM users WHERE id = ?');
    $q->execute([$id]);
    if (!$q->fetch()) fail(404, 'not_found');
    if ($id === $me['id'] && ((array_key_exists('is_admin', $b) && !$b['is_admin']) || !empty($b['disabled']))) fail(400, 'cannot_demote_self');
    if (isset($b['display_name'])) $db->prepare('UPDATE users SET display_name = ? WHERE id = ?')->execute([short_text((string)$b['display_name']), $id]);
    if (array_key_exists('is_admin', $b)) $db->prepare('UPDATE users SET is_admin = ? WHERE id = ?')->execute([$b['is_admin'] ? 1 : 0, $id]);
    if (array_key_exists('can_proxy', $b)) $db->prepare('UPDATE users SET can_proxy = ? WHERE id = ?')->execute([$b['can_proxy'] ? 1 : 0, $id]);
    if (array_key_exists('disabled', $b)) {
        $db->prepare('UPDATE users SET disabled = ? WHERE id = ?')->execute([$b['disabled'] ? 1 : 0, $id]);
        if ($b['disabled']) $db->prepare('DELETE FROM tokens WHERE user_id = ?')->execute([$id]);
    }
    if (isset($b['password'])) {
        check_password((string)$b['password']);
        $db->prepare('UPDATE users SET password_hash = ? WHERE id = ?')->execute([password_hash((string)$b['password'], PASSWORD_DEFAULT), $id]);
        $db->prepare('DELETE FROM tokens WHERE user_id = ?')->execute([$id]);
    }
    return [];
}

function route_admin_collections(PDO $db, array $req): array {
    require_admin($db, $req);
    $mem = $db->prepare('SELECT user_id FROM members WHERE collection_id = ? ORDER BY user_id');
    $out = [];
    foreach ($db->query('SELECT id, name, owner_id FROM collections ORDER BY name')->fetchAll() as $c) {
        $mem->execute([$c['id']]);
        $out[] = ['id' => (int)$c['id'], 'name' => $c['name'], 'owner_id' => (int)$c['owner_id'], 'member_ids' => array_map('intval', $mem->fetchAll(PDO::FETCH_COLUMN))];
    }
    return ['collections' => $out];
}

function route_admin_create_collection(PDO $db, array $req): array {
    require_admin($db, $req);
    $name = trim((string)($req['body']['name'] ?? ''));
    if ($name === '' || text_len($name) > 100) fail(400, 'bad_name');
    $db->prepare('INSERT INTO collections (name, created) VALUES (?, ?)')->execute([$name, now_ms()]);
    return ['id' => (int)$db->lastInsertId()];
}

function route_admin_update_collection(PDO $db, array $req): array {
    require_admin($db, $req);
    $b = $req['body'] ?? [];
    $id = (int)($b['id'] ?? 0);
    $q = $db->prepare('SELECT 1 FROM collections WHERE id = ?');
    $q->execute([$id]);
    if (!$q->fetch()) fail(404, 'not_found');
    if (isset($b['name'])) {
        $name = trim((string)$b['name']);
        if ($name === '' || text_len($name) > 100) fail(400, 'bad_name');
        $db->prepare('UPDATE collections SET name = ? WHERE id = ?')->execute([$name, $id]);
    }
    if (isset($b['owner_id'])) {
        $q = $db->prepare('SELECT 1 FROM users WHERE id = ?');
        $q->execute([(int)$b['owner_id']]);
        if ((int)$b['owner_id'] !== 0 && !$q->fetch()) fail(400, 'unknown_user');
        $db->prepare('UPDATE collections SET owner_id = ? WHERE id = ?')->execute([(int)$b['owner_id'], $id]);
    }
    if (isset($b['member_ids'])) {
        $ids = array_values(array_unique(array_map('intval', (array)$b['member_ids'])));
        $known = $ids ? $db->query('SELECT COUNT(*) FROM users WHERE id IN (' . implode(',', $ids) . ')')->fetchColumn() : 0;
        if ((int)$known !== count($ids)) fail(400, 'unknown_user');
        $db->beginTransaction();
        $db->prepare('DELETE FROM members WHERE collection_id = ?')->execute([$id]);
        $ins = $db->prepare('INSERT INTO members (collection_id, user_id) VALUES (?, ?)');
        foreach ($ids as $u) $ins->execute([$id, $u]);
        $db->commit();
    }
    $q = $db->prepare('SELECT owner_id FROM collections WHERE id = ?');
    $q->execute([$id]);
    $owner = (int)$q->fetchColumn();
    if ($owner && !is_member($db, $owner, $id)) $db->prepare('INSERT INTO members (collection_id, user_id) VALUES (?, ?)')->execute([$id, $owner]); // the owner is always in
    return [];
}
