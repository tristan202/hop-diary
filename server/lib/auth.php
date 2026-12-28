<?php
declare(strict_types=1);

const LOGIN_WINDOW_MS = 15 * 60 * 1000;
const LOGIN_MAX_FAILURES = 10;

function create_user(PDO $db, string $username, string $display, string $password, bool $admin = false): int {
    $username = strtolower(trim($username));
    if (!preg_match('/^[a-z0-9._-]{3,64}$/', $username)) fail(400, 'bad_username');
    check_password($password);
    $q = $db->prepare('SELECT 1 FROM users WHERE username = ?');
    $q->execute([$username]);
    if ($q->fetch()) fail(409, 'username_taken');
    $db->prepare('INSERT INTO users (username, display_name, password_hash, is_admin, created) VALUES (?, ?, ?, ?, ?)')
        ->execute([$username, short_text($display) ?: $username, password_hash($password, PASSWORD_DEFAULT), $admin ? 1 : 0, now_ms()]);
    return (int)$db->lastInsertId();
}

function check_password(string $p): void {
    if (text_len($p) < 8 || strlen($p) > 200) fail(400, 'weak_password');
}

function token_from(array $server): ?string {
    foreach (['HTTP_AUTHORIZATION', 'REDIRECT_HTTP_AUTHORIZATION'] as $k) {
        if (preg_match('/^Bearer\s+(\S+)$/i', (string)($server[$k] ?? ''), $m)) return $m[1];
    }
    $t = trim((string)($server['HTTP_X_HOPDIARY_TOKEN'] ?? ''));
    return $t === '' ? null : $t;
}

/** The logged-in user (without password hash), or 401. */
function current_user(PDO $db, array $server): array {
    $t = token_from($server) ?? fail(401, 'unauthorized');
    $q = $db->prepare('SELECT u.id, u.username, u.display_name, u.is_admin, u.can_proxy, u.disabled FROM tokens t JOIN users u ON u.id = t.user_id WHERE t.hash = ?');
    $q->execute([hash('sha256', $t)]);
    $u = $q->fetch();
    if (!$u || $u['disabled']) fail(401, 'unauthorized');
    $db->prepare('UPDATE tokens SET last_used = ? WHERE hash = ?')->execute([now_ms(), hash('sha256', $t)]);
    return ['id' => (int)$u['id'], 'username' => $u['username'], 'display_name' => $u['display_name'], 'is_admin' => (bool)$u['is_admin'],
        'can_proxy' => (bool)$u['can_proxy']];
}

function is_member(PDO $db, int $userId, int $collectionId): bool {
    $q = $db->prepare('SELECT 1 FROM members WHERE collection_id = ? AND user_id = ?');
    $q->execute([$collectionId, $userId]);
    return (bool)$q->fetch();
}

function route_login(PDO $db, array $req): array {
    $b = $req['body'] ?? [];
    $username = strtolower(trim((string)($b['username'] ?? '')));
    $keys = ["u:$username", 'ip:' . ($req['server']['REMOTE_ADDR'] ?? '?')];
    $since = now_ms() - LOGIN_WINDOW_MS;
    $db->prepare('DELETE FROM login_attempts WHERE at < ?')->execute([now_ms() - 24 * 3600 * 1000]);
    $count = $db->prepare('SELECT COUNT(*) FROM login_attempts WHERE k = ? AND at >= ?');
    foreach ($keys as $k) {
        $count->execute([$k, $since]);
        if ((int)$count->fetchColumn() >= LOGIN_MAX_FAILURES) fail(429, 'too_many_attempts');
    }
    $q = $db->prepare('SELECT id, password_hash, disabled FROM users WHERE username = ?');
    $q->execute([$username]);
    $u = $q->fetch();
    if (!$u || $u['disabled'] || !password_verify((string)($b['password'] ?? ''), $u['password_hash'])) {
        $ins = $db->prepare('INSERT INTO login_attempts (k, at) VALUES (?, ?)');
        foreach ($keys as $k) $ins->execute([$k, now_ms()]);
        fail(401, 'bad_login');
    }
    $db->prepare('DELETE FROM login_attempts WHERE k = ?')->execute([$keys[0]]);
    $token = bin2hex(random_bytes(32));
    $db->prepare('INSERT INTO tokens (hash, user_id, label, created, last_used) VALUES (?, ?, ?, ?, ?)')
        ->execute([hash('sha256', $token), $u['id'], short_text(is_string($b['device'] ?? null) ? $b['device'] : ''), now_ms(), now_ms()]);
    return ['token' => $token, 'user' => current_user($db, ['HTTP_X_HOPDIARY_TOKEN' => $token])];
}

function route_logout(PDO $db, array $req): array {
    current_user($db, $req['server']);
    $db->prepare('DELETE FROM tokens WHERE hash = ?')->execute([hash('sha256', token_from($req['server']))]);
    return [];
}

function route_me(PDO $db, array $req): array {
    $u = current_user($db, $req['server']);
    $q = $db->prepare('SELECT c.id, c.name, c.owner_id, o.display_name AS owner FROM collections c JOIN members m ON m.collection_id = c.id LEFT JOIN users o ON o.id = c.owner_id WHERE m.user_id = ? ORDER BY c.name');
    $q->execute([$u['id']]);
    $mem = $db->prepare('SELECT u.id, u.display_name FROM members m JOIN users u ON u.id = m.user_id WHERE m.collection_id = ? ORDER BY u.display_name');
    // people whose tastings came along with a beer they sent here
    $guests = $db->prepare('SELECT DISTINCT u.id, u.display_name FROM tastings t JOIN beers b ON b.uid = t.beer_uid JOIN users u ON u.id = t.user_id
        LEFT JOIN members m ON m.collection_id = b.collection_id AND m.user_id = t.user_id
        WHERE b.collection_id = ? AND b.deleted = 0 AND t.deleted = 0 AND m.user_id IS NULL ORDER BY u.id');
    $people = fn($rows) => array_map(fn($m) => ['id' => (int)$m['id'], 'display_name' => $m['display_name']], $rows);
    $cols = [];
    foreach ($q->fetchAll() as $c) {
        $mem->execute([$c['id']]);
        $guests->execute([$c['id']]);
        $cols[] = ['id' => (int)$c['id'], 'name' => $c['name'], 'owner_id' => (int)$c['owner_id'], 'owner' => (string)$c['owner'],
            'members' => $people($mem->fetchAll()), 'guests' => $people($guests->fetchAll())];
    }
    // collections I am not in but can send beers to, once their owner agrees: only the name and the owner
    $q = $db->prepare('SELECT c.id, c.name, c.owner_id, o.display_name AS owner FROM collections c JOIN users o ON o.id = c.owner_id AND o.disabled = 0
        LEFT JOIN members m ON m.collection_id = c.id AND m.user_id = ? WHERE m.user_id IS NULL ORDER BY c.name');
    $q->execute([$u['id']]);
    $others = array_map(fn($c) => ['id' => (int)$c['id'], 'name' => $c['name'], 'owner_id' => (int)$c['owner_id'], 'owner' => $c['owner']], $q->fetchAll());
    return ['user' => $u, 'collections' => $cols, 'others' => $others, 'requests' => requests_of($db, $u['id']), 'ai' => ai_service($req['cfg'])]; // the web app shows "Search the web" only with a service
}

function route_password(PDO $db, array $req): array {
    $u = current_user($db, $req['server']);
    $b = $req['body'] ?? [];
    $q = $db->prepare('SELECT password_hash FROM users WHERE id = ?');
    $q->execute([$u['id']]);
    if (!password_verify((string)($b['old'] ?? ''), (string)$q->fetchColumn())) fail(403, 'bad_login');
    check_password((string)($b['new'] ?? ''));
    $db->prepare('UPDATE users SET password_hash = ? WHERE id = ?')->execute([password_hash((string)$b['new'], PASSWORD_DEFAULT), $u['id']]);
    return [];
}
