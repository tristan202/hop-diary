<?php
// "Search the web" for the web app: the server asks Gemini (Google Search) or Claude (web search) with the key in
// config.php ('ai' => ['provider' => 'gemini'|'claude', 'key' => '…']). Same prompt and answer format as the phone (Vision.kt).
declare(strict_types=1);

const AI_FIELDS = "name (the beer's name without the brewery), brewery, style (e.g. IPA, Pilsner, Imperial Stout), " .
    "country (ISO 3166-1 alpha-2 code of the brewery's country), abv (alcohol % as a number), ibu (number), size (container volume, e.g. \"33 cl\").";
/** Gemini endpoint for config 'model' (default gemini-flash-latest). */
function gemini_url(array $ai): string {
    $m = preg_replace('/[^a-z0-9.\-]/', '', strtolower((string)($ai['model'] ?? ''))) ?: 'gemini-flash-latest';
    return "https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent";
}
const CLAUDE_URL = 'https://api.anthropic.com/v1/messages';

/** "Gemini" or "Claude" when config.php has an AI key, else null. */
function ai_service(array $cfg): ?string {
    if ((string)($cfg['ai']['key'] ?? '') === '') return null;
    return strtolower((string)($cfg['ai']['provider'] ?? 'gemini')) === 'claude' ? 'Claude' : 'Gemini';
}

function search_prompt(array $q): string {
    $known = [];
    foreach (['Barcode (EAN/UPC)' => 'barcode', 'Name' => 'name', 'Brewery' => 'brewery'] as $label => $k) {
        $v = trim((string)($q[$k] ?? ''));
        if ($v !== '') $known[] = "$label: $v";
    }
    return 'Search the web for this beer. ' . implode('; ', $known) . '. Return only a JSON object with: ' . AI_FIELDS .
        ' Use null for anything you cannot find in a reliable source. Do not guess.';
}

/** The model's JSON answer; tolerates a ``` fence or prose around it. Throws when there is none. */
function parse_label(string $text): array {
    $start = strpos($text, '{');
    $end = strrpos($text, '}');
    $o = ($start === false || $end === false || $end < $start) ? null : json_decode(substr($text, $start, $end - $start + 1), true);
    if (!is_array($o)) throw new RuntimeException('no JSON in the answer');
    $s = fn($k) => is_scalar($o[$k] ?? null) ? trim((string)$o[$k]) : '';
    $n = function ($k) use ($o) {
        $v = $o[$k] ?? null;
        if (is_int($v) || is_float($v)) return (float)$v;
        $v = preg_replace('/[^0-9.]/', '', str_replace(',', '.', (string)$v));
        return is_numeric($v) ? (float)$v : null;
    };
    $c = strtoupper($s('country'));
    return ['name' => $s('name'), 'brewery' => $s('brewery'), 'style' => $s('style'), 'country' => strlen($c) === 2 ? $c : '',
        'abv' => $n('abv'), 'ibu' => $n('ibu'), 'size' => $s('size')];
}

/** POST JSON; returns [status, decoded body]. */
function ai_post(string $url, array $headers, array $body): array {
    if (!function_exists('curl_init')) throw new RuntimeException('curl is not available');
    $h = ['Content-Type: application/json'];
    foreach ($headers as $k => $v) $h[] = "$k: $v";
    $c = curl_init($url);
    curl_setopt_array($c, [CURLOPT_POST => true, CURLOPT_POSTFIELDS => json_encode($body), CURLOPT_HTTPHEADER => $h,
        CURLOPT_RETURNTRANSFER => true, CURLOPT_CONNECTTIMEOUT => 15, CURLOPT_TIMEOUT => 90]);
    $out = curl_exec($c);
    $status = (int)curl_getinfo($c, CURLINFO_RESPONSE_CODE);
    $err = curl_error($c);
    curl_close($c);
    if ($out === false) throw new RuntimeException("no answer from the AI provider: $err");
    return [$status, json_decode((string)$out, true) ?? []];
}

/** Counts one AI call for the user today; over the daily limit (config 'ai' => ['daily' => n], default 30) it fails. */
function ai_count(PDO $db, int $userId, array $ai): void {
    $day = gmdate('Y-m-d');
    $limit = (int)($ai['daily'] ?? 30);
    // the table came with 2.3, and migrate() runs only from install.php: make it here on an upgraded site
    $db->exec('CREATE TABLE IF NOT EXISTS ai_usage (user_id INT NOT NULL, day CHAR(10) NOT NULL, n INT NOT NULL DEFAULT 0, PRIMARY KEY (user_id, day))');
    $db->prepare('DELETE FROM ai_usage WHERE day <> ?')->execute([$day]); // only today matters
    $q = $db->prepare('SELECT n FROM ai_usage WHERE user_id = ? AND day = ?');
    $q->execute([$userId, $day]);
    $n = $q->fetchColumn();
    if ($n !== false && (int)$n >= $limit) fail(429, 'ai_limit');
    if ($n === false) $db->prepare('INSERT INTO ai_usage (user_id, day, n) VALUES (?, ?, 1)')->execute([$userId, $day]);
    else $db->prepare('UPDATE ai_usage SET n = n + 1 WHERE user_id = ? AND day = ?')->execute([$userId, $day]);
}

/** The signed-in user's AI context: [ai config, key, post function]. Checks the key; counts the call only via ai_count. */
function ai_context(PDO $db, array $req): array {
    $u = current_user($db, $req['server']);
    $ai = $req['cfg']['ai'] ?? [];
    $key = (string)($ai['key'] ?? '');
    if ($key === '') fail(503, 'no_ai_key');
    return [$u, $ai, $key, $req['cfg']['ai_post'] ?? 'ai_post']; // tests pass a fake post
}

/** The provider's answer, or the matching error. [$call] makes the request; a network failure is ai_failed. */
function ai_check(callable $call): array {
    try { [$status, $json] = $call(); }
    catch (RuntimeException $e) { error_log('hopdiary: AI ' . $e->getMessage()); fail(502, 'ai_failed'); }
    $msg = (string)($json['error']['message'] ?? '');
    if ($status === 401 || $status === 403 || ($status === 400 && stripos($msg, 'API key') !== false)) fail(502, 'ai_bad_key');
    if ($status === 429) { error_log("hopdiary: AI quota $msg"); fail(502, 'ai_quota'); }
    if ($status !== 200) { error_log("hopdiary: AI HTTP $status $msg"); fail(502, 'ai_failed'); }
    return $json;
}

function ai_label(string $text): array {
    try { return parse_label($text); } catch (RuntimeException $e) { fail(502, 'ai_failed'); }
}

function claude_text(array $json): string {
    return implode('', array_map(fn($c) => ($c['type'] ?? '') === 'text' ? (string)($c['text'] ?? '') : '', $json['content'] ?? []));
}

function gemini_text(array $json): string {
    return implode('', array_map(fn($p) => (string)($p['text'] ?? ''), $json['candidates'][0]['content']['parts'] ?? []));
}

function route_search_web(PDO $db, array $req): array {
    [$u, $ai, $key, $post] = ai_context($db, $req);
    $b = is_array($req['body']) ? $req['body'] : [];
    $q = [];
    foreach (['barcode', 'name', 'brewery'] as $k) $q[$k] = mb_substr(trim((string)($b[$k] ?? '')), 0, 200);
    if (implode('', $q) === '') fail(400, 'nothing_to_search');
    ai_count($db, (int)$u['id'], $ai);
    $prompt = search_prompt($q);
    if (ai_service($req['cfg']) === 'Claude') {
        $body = ['model' => 'claude-opus-5-5', 'max_tokens' => 4096, 'output_config' => ['effort' => 'low'],
            'tools' => [['type' => 'web_search_20260209', 'name' => 'web_search', 'max_uses' => 3]],
            'messages' => [['role' => 'user', 'content' => $prompt]]];
        for ($i = 0; $i < 4; $i++) { // a long server-side search pauses; resume it a few times at most
            $json = ai_check(fn() => $post(CLAUDE_URL, ['x-api-key' => $key, 'anthropic-version' => '2026-10-21'], $body));
            if (($json['stop_reason'] ?? '') !== 'pause_turn') return ['label' => ai_label(claude_text($json))];
            $body['messages'] = [$body['messages'][0], ['role' => 'assistant', 'content' => $json['content'] ?? []]];
        }
        fail(502, 'ai_failed');
    }
    $json = ai_check(fn() => $post(gemini_url($ai), ['x-goog-api-key' => $key], [
        'contents' => [['parts' => [['text' => $prompt]]]],
        'tools' => [['google_search' => new stdClass()]],
        'generationConfig' => ['temperature' => 0],
    ]));
    return ['label' => ai_label(gemini_text($json))];
}

const LABEL_PROMPT = 'This is a photo of a beer bottle or can, or its label. Read the label and return JSON with: ' . AI_FIELDS .
    ' Use null for anything the label does not show. Do not guess.';

/** "Read label": {image: base64 JPEG, at most 5 MB} gives {label}. */
function route_read_label(PDO $db, array $req): array {
    [$u, $ai, $key, $post] = ai_context($db, $req);
    $b64 = is_array($req['body']) ? (string)($req['body']['image'] ?? '') : '';
    $jpeg = strlen($b64) <= 7_000_000 ? base64_decode($b64, true) : false;
    if ($jpeg === false || !str_starts_with($jpeg, "\xFF\xD8\xFF")) fail(400, 'bad_image');
    ai_count($db, (int)$u['id'], $ai);
    if (ai_service($req['cfg']) === 'Claude') {
        $field = fn($t) => ['anyOf' => [['type' => $t], ['type' => 'null']]];
        $props = [];
        foreach (['name', 'brewery', 'style', 'country', 'abv', 'ibu', 'size'] as $f) $props[$f] = $field($f === 'abv' || $f === 'ibu' ? 'number' : 'string');
        $json = ai_check(fn() => $post(CLAUDE_URL, ['x-api-key' => $key, 'anthropic-version' => '2026-10-21'], [
            'model' => 'claude-opus-5-5', 'max_tokens' => 4096,
            'output_config' => ['effort' => 'low', 'format' => ['type' => 'json_schema', 'schema' =>
                ['type' => 'object', 'properties' => $props, 'required' => array_keys($props), 'additionalProperties' => false]]],
            'messages' => [['role' => 'user', 'content' => [
                ['type' => 'image', 'source' => ['type' => 'base64', 'media_type' => 'image/jpeg', 'data' => $b64]],
                ['type' => 'text', 'text' => LABEL_PROMPT]]]],
        ]));
        return ['label' => ai_label(claude_text($json))];
    }
    $json = ai_check(fn() => $post(gemini_url($ai), ['x-goog-api-key' => $key], [
        'contents' => [['parts' => [['text' => LABEL_PROMPT], ['inline_data' => ['mime_type' => 'image/jpeg', 'data' => $b64]]]]],
        'generationConfig' => ['responseMimeType' => 'application/json', 'temperature' => 0],
    ]));
    return ['label' => ai_label(gemini_text($json))];
}
