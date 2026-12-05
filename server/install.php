<?php
// One-time setup: creates the tables and the first administrator. Delete this file afterwards.
declare(strict_types=1);

$checks = [];
$checks[] = ['PHP 8.1 eller nyere (har ' . PHP_VERSION . ')', version_compare(PHP_VERSION, '8.1.0', '>=')];
$checks[] = ['PDO MySQL-udvidelsen', extension_loaded('pdo_mysql') || extension_loaded('pdo_sqlite')];
$cfgFile = __DIR__ . '/config.php';
$checks[] = ['config.php findes (kopiér config.example.php og udfyld den)', is_file($cfgFile)];
$db = null; $dbError = '';
if (!in_array(false, array_column($checks, 1), true)) {
    require __DIR__ . '/lib/http.php';
    try { $db = db_connect(require $cfgFile); migrate($db); }
    catch (Throwable $e) { $dbError = $e->getMessage(); }
    $checks[] = ['Forbindelse til databasen' . ($dbError ? ": $dbError" : ''), $db !== null];
}
$done = $db !== null && (int)$db->query('SELECT COUNT(*) FROM users')->fetchColumn() > 0;
$msg = '';
if ($db !== null && !$done && ($_SERVER['REQUEST_METHOD'] ?? '') === 'POST') {
    try {
        if (($_POST['password'] ?? '') !== ($_POST['password2'] ?? '')) throw new ApiError(400, 'De to adgangskoder er ikke ens');
        create_user($db, (string)($_POST['username'] ?? ''), (string)($_POST['display_name'] ?? ''), (string)($_POST['password'] ?? ''), true);
        $done = true;
        $msg = 'Administratoren er oprettet.';
    } catch (ApiError $e) {
        $msg = ['bad_username' => 'Brugernavnet skal være 3-64 tegn: a-z, 0-9, punktum, bindestreg eller understreg.',
            'weak_password' => 'Adgangskoden skal være mindst 8 tegn.'][$e->error] ?? $e->error;
    }
}
$h = fn($s) => htmlspecialchars((string)$s, ENT_QUOTES);
?><!doctype html>
<html lang="da"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Hop Diary – installation</title>
<style>body{font-family:system-ui,sans-serif;max-width:36rem;margin:2rem auto;padding:0 1rem;line-height:1.5}
li.ok::marker{content:"✔ "}li.bad::marker{content:"✘ ";color:#b00}label{display:block;margin-top:.8rem}
input{width:100%;padding:.5rem;font-size:1rem;box-sizing:border-box}button{margin-top:1rem;padding:.6rem 1.2rem;font-size:1rem}
.note{background:#fff3dc;padding:.8rem;border-radius:.5rem}</style></head><body>
<h1>Hop Diary – installation</h1>
<ul><?php foreach ($checks as [$label, $good]) echo '<li class="' . ($good ? 'ok' : 'bad') . '">' . $h($label) . '</li>'; ?></ul>
<?php if ($msg) echo '<p class="note">' . $h($msg) . '</p>'; ?>
<?php if ($done): ?>
  <p class="note"><b>Installationen er færdig. Slet install.php fra serveren nu.</b> Log derefter ind i Hop Diary og opret medlemmer og samlinger under Administration.</p>
<?php elseif ($db !== null): ?>
  <form method="post"><h2>Første administrator</h2>
  <label>Brugernavn <input name="username" required autocomplete="username"></label>
  <label>Navn <input name="display_name" placeholder="fx Lord Allan"></label>
  <label>Adgangskode (mindst 8 tegn) <input name="password" type="password" required minlength="8" autocomplete="new-password"></label>
  <label>Gentag adgangskode <input name="password2" type="password" required minlength="8" autocomplete="new-password"></label>
  <button>Opret</button></form>
<?php else: ?>
  <p>Ret punkterne markeret med ✘ og genindlæs siden.</p>
<?php endif; ?>
</body></html>
