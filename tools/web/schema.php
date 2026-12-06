<?php
// Prints the MySQL tables as an SQL file for phpMyAdmin, taken from migrate() itself so the two cannot drift apart.
declare(strict_types=1);
require __DIR__ . '/../../server/lib/db.php';

/** Answers as MySQL and records every statement instead of running it. */
final class Recorder extends PDO {
    public array $sql = [];
    public function __construct() { parent::__construct('sqlite::memory:'); }
    public function getAttribute(int $a): mixed { return $a === PDO::ATTR_DRIVER_NAME ? 'mysql' : parent::getAttribute($a); }
    public function exec(string $s): int|false { $this->sql[] = $s; return 0; }
    public function query(string $s, ?int $mode = null, mixed ...$args): PDOStatement|false {
        // SHOW INDEX: not there yet, so it is created; SHOW COLUMNS: there, since CREATE TABLE already has it
        return parent::query(str_starts_with($s, 'SHOW COLUMNS') ? 'SELECT 1' : 'SELECT 1 WHERE 0');
    }
}

$db = new Recorder();
migrate($db);
echo "-- Hop Diary: tables for MySQL/MariaDB. Import into the empty database in phpMyAdmin.\n";
echo "-- Then open install.php once to create the first administrator, and delete it afterwards.\n\n";
echo "SET NAMES utf8mb4;\n\n";
foreach ($db->sql as $s) echo preg_replace('/\s*\n\s*/', "\n  ", trim($s)), ";\n\n";
