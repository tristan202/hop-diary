<?php
declare(strict_types=1);

require_once __DIR__ . '/db.php';
require_once __DIR__ . '/auth.php';
require_once __DIR__ . '/admin.php';
require_once __DIR__ . '/sync.php';
require_once __DIR__ . '/images.php';
require_once __DIR__ . '/requests.php';
require_once __DIR__ . '/websearch.php';

final class ApiError extends Exception {
    public function __construct(public int $status, public string $error) { parent::__construct($error); }
}

function fail(int $status, string $code): never { throw new ApiError($status, $code); }

/**
 * One API request. Route handlers get (PDO, $req) and return the JSON fields to send besides "ok".
 * $req: method, query, body (decoded JSON array, or the raw string for image uploads), server ($_SERVER), cfg.
 * @return array{0:int,1:array} status and JSON
 */
function handle(PDO $db, string $method, string $route, array $query, $body, array $server, array $cfg = []): array {
    $routes = routes();
    $h = $routes["$method $route"] ?? null;
    if ($h === null) return [404, ['ok' => false, 'error' => 'not_found']];
    try {
        $out = $h($db, ['method' => $method, 'query' => $query, 'body' => $body, 'server' => $server, 'cfg' => $cfg]);
        return [200, ['ok' => true] + $out];
    } catch (ApiError $e) {
        if ($db->inTransaction()) $db->rollBack();
        return [$e->status, ['ok' => false, 'error' => $e->error]];
    }
}

/** "METHOD route" => handler */
function routes(): array {
    return [
        'POST login' => 'route_login',
        'POST logout' => 'route_logout',
        'GET me' => 'route_me',
        'POST password' => 'route_password',
        'GET admin/users' => 'route_admin_users',
        'POST admin/users' => 'route_admin_create_user',
        'POST admin/user' => 'route_admin_update_user',
        'GET admin/collections' => 'route_admin_collections',
        'POST admin/collections' => 'route_admin_create_collection',
        'POST admin/collection' => 'route_admin_update_collection',
        'GET sync' => 'route_pull',
        'POST sync' => 'route_push',
        'PUT image' => 'route_image_put',
        'GET image' => 'route_image_get',
        'POST requests' => 'route_request_create',
        'GET request' => 'route_request_get',
        'POST request_answer' => 'route_request_answer',
        'POST request_remove' => 'route_request_remove',
        'POST search_web' => 'route_search_web',
        'POST read_label' => 'route_read_label',
    ];
}
