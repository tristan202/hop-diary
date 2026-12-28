<?php
declare(strict_types=1);

const IMAGE_MAX_BYTES = 5 * 1024 * 1024;

function image_path(array $cfg, int $collection, string $name): string {
    return rtrim($cfg['data_dir'] ?? (__DIR__ . '/../data'), '/' . chr(92)) . "/images/$collection/$name";
}

function image_name($v): string {
    if (!is_string($v) || !preg_match('/^[0-9a-f]{64}\.jpg$/', $v)) fail(400, 'bad_name');
    return $v;
}

function store_image(string $path, string $bytes): void {
    if (!is_dir(dirname($path)) && !mkdir(dirname($path), 0755, true) && !is_dir(dirname($path))) throw new RuntimeException("cannot create " . dirname($path));
    $tmp = "$path.tmp" . bin2hex(random_bytes(4));
    if (file_put_contents($tmp, $bytes) !== strlen($bytes) || !rename($tmp, $path)) { @unlink($tmp); throw new RuntimeException("cannot write $path"); }
}

function route_image_put(PDO $db, array $req): array {
    $u = current_user($db, $req['server']);
    $c = collection_for($db, $u, $req['query']['collection'] ?? 0);
    $name = image_name($req['query']['name'] ?? null);
    $bytes = is_string($req['body']) ? $req['body'] : '';
    if (strlen($bytes) > IMAGE_MAX_BYTES) fail(413, 'too_large');
    if (hash('sha256', $bytes) . '.jpg' !== $name) fail(400, 'hash_mismatch');
    if (strncmp($bytes, "\xFF\xD8\xFF", 3) !== 0) fail(400, 'not_jpeg');
    $path = image_path($req['cfg'], $c, $name);
    if (!is_file($path)) store_image($path, $bytes);
    $q = $db->prepare('SELECT 1 FROM images WHERE collection_id = ? AND name = ?');
    $q->execute([$c, $name]);
    if (!$q->fetch()) $db->prepare('INSERT INTO images (name, collection_id, created) VALUES (?, ?, ?)')->execute([$name, $c, now_ms()]);
    return [];
}

/** Returns the file path under "_file"; api/index.php streams it instead of sending JSON. */
function route_image_get(PDO $db, array $req): array {
    $u = current_user($db, $req['server']);
    $c = collection_for($db, $u, $req['query']['collection'] ?? 0);
    $path = image_path($req['cfg'], $c, image_name($req['query']['name'] ?? null));
    if (!is_file($path)) fail(404, 'not_found');
    return ['_file' => $path];
}
