<?php
// Tiny test runner: php -d extension=pdo_sqlite server/tests/run.php [filter]
declare(strict_types=1);
error_reporting(E_ALL);
set_error_handler(function ($no, $str, $file, $line) { throw new ErrorException($str, 0, $no, $file, $line); });

require __DIR__ . '/../lib/http.php';

final class TestFailure extends Exception {}

function eq($expected, $actual, string $msg = ''): void {
    if ($expected !== $actual) {
        throw new TestFailure(($msg ? "$msg: " : '') . 'expected ' . var_export($expected, true) . ', got ' . var_export($actual, true));
    }
}
function ok(bool $c, string $msg = 'assertion failed'): void { if (!$c) throw new TestFailure($msg); }

/** A migrated database: SQLite in memory, or the server named by HOPDIARY_TEST_DSN (tables emptied first). */
function fresh_db(): PDO {
    $dsn = getenv('HOPDIARY_TEST_DSN');
    if (!$dsn) { $db = db_connect(['dsn' => 'sqlite::memory:', 'user' => '', 'pass' => '']); migrate($db); return $db; }
    $db = db_connect(['dsn' => $dsn, 'user' => getenv('HOPDIARY_TEST_USER') ?: '', 'pass' => getenv('HOPDIARY_TEST_PASS') ?: '']);
    migrate($db);
    foreach (['users', 'tokens', 'login_attempts', 'collections', 'members', 'beers', 'tastings', 'images', 'ai_usage', 'requests', 'request_beers'] as $t) $db->exec("DELETE FROM $t");
    $db->exec("UPDATE meta SET v = 0 WHERE k = 'rev'");
    return $db;
}

foreach (glob(__DIR__ . '/test_*.php') as $f) require $f;
$filter = $argv[1] ?? '';
$tests = array_filter(get_defined_functions()['user'], fn($f) => str_starts_with($f, 'test_') && str_contains($f, $filter));
$failed = 0;
foreach ($tests as $t) {
    try { $t(); }
    catch (Throwable $e) { $failed++; echo "FAIL $t: " . get_class($e) . ': ' . $e->getMessage() . ' (' . basename($e->getFile()) . ':' . $e->getLine() . ")\n"; }
}
echo $failed ? "FAILED $failed of " . count($tests) . " tests\n" : 'OK ' . count($tests) . " tests\n";
exit($failed ? 1 : 0);
