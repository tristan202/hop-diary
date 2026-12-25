<?php
// Entry point: api/index.php?r=<route>. Works without mod_rewrite.
declare(strict_types=1);

require __DIR__ . '/../lib/http.php';

$cfgFile = __DIR__ . '/../config.php';
if (!is_file($cfgFile)) { http_response_code(503); header('Content-Type: application/json'); echo '{"ok":false,"error":"not_installed"}'; exit; }
$cfg = require $cfgFile;

$method = $_SERVER['REQUEST_METHOD'] ?? 'GET';
$route = (string)($_GET['r'] ?? '');
$raw = file_get_contents('php://input');
$body = null;
if ($raw !== '' && $raw !== false) {
    $body = $route === 'image' ? $raw : json_decode($raw, true);
    if ($route !== 'image' && !is_array($body)) { http_response_code(400); header('Content-Type: application/json'); echo '{"ok":false,"error":"bad_json"}'; exit; }
}

try {
    $db = db_connect($cfg);
    ensure_schema($db);
    [$status, $json] = handle($db, $method, $route, $_GET, $body, $_SERVER, $cfg);
} catch (Throwable $e) {
    error_log('hopdiary: ' . $e);
    [$status, $json] = [500, ['ok' => false, 'error' => 'server_error']];
}

http_response_code($status);
if (isset($json['_file'])) { // image download: stream the file instead of JSON
    header('Content-Type: image/jpeg');
    header('Cache-Control: private, max-age=31536000, immutable');
    header('Content-Length: ' . filesize($json['_file']));
    readfile($json['_file']);
    exit;
}
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');
echo json_encode($json, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
