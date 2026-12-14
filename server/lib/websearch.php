<?php
// "Search the web" for the web app: the server asks Gemini (Google Search) or Claude (web search) with the key in
// config.php ('ai' => ['provider' => 'gemini'|'claude', 'key' => '…']). Same prompt and answer format as the phone (Vision.kt).
declare(strict_types=1);

const AI_FIELDS = "name (the beer's name without the brewery), brewery, style (e.g. IPA, Pilsner, Imperial Stout), " .
    "country (ISO 3166-1 alpha-2 code of the brewery's country), abv (alcohol % as a number), ibu (number), size (container volume, e.g. \"33 cl\").";
const GEMINI_URL = 'https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest:generateContent';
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
    curl_close($c);
    if ($out === false) throw new RuntimeException('no answer from the AI provider');
    return [$status, json_decode((string)$out, true) ?? []];
}

function route_search_web(PDO $db, array $req): array {
    current_user($db, $req['server']);
    $ai = $req['cfg']['ai'] ?? [];
    $key = (string)($ai['key'] ?? '');
    if ($key === '') fail(503, 'no_ai_key');
    $b = is_array($req['body']) ? $req['body'] : [];
    $q = [];
    foreach (['barcode', 'name', 'brewery'] as $k) $q[$k] = mb_substr(trim((string)($b[$k] ?? '')), 0, 200);
    if (implode('', $q) === '') fail(400, 'nothing_to_search');
    $post = $req['cfg']['ai_post'] ?? 'ai_post'; // tests pass a fake
    $check = function (array $r): array {
        [$status, $json] = $r;
        $msg = (string)($json['error']['message'] ?? '');
        if ($status === 401 || $status === 403 || ($status === 400 && stripos($msg, 'API key') !== false)) fail(502, 'ai_bad_key');
        if ($status === 429) fail(502, 'ai_quota');
        if ($status !== 200) { error_log("hopdiary: AI search HTTP $status $msg"); fail(502, 'ai_failed'); }
        return $json;
    };
    $label = function (string $text): array {
        try { return parse_label($text); } catch (RuntimeException $e) { fail(502, 'ai_failed'); }
    };
    $prompt = search_prompt($q);
    if (ai_service($req['cfg']) === 'Claude') {
        $body = ['model' => 'claude-opus-5-5', 'max_tokens' => 4096, 'output_config' => ['effort' => 'low'],
            'tools' => [['type' => 'web_search_20260209', 'name' => 'web_search', 'max_uses' => 3]],
            'messages' => [['role' => 'user', 'content' => $prompt]]];
        $headers = ['x-api-key' => $key, 'anthropic-version' => '2026-10-21'];
        for ($i = 0; $i < 4; $i++) { // a long server-side search pauses; resume it a few times at most
            $json = $check($post(CLAUDE_URL, $headers, $body));
            if (($json['stop_reason'] ?? '') !== 'pause_turn') {
                $text = implode('', array_map(fn($c) => ($c['type'] ?? '') === 'text' ? (string)($c['text'] ?? '') : '', $json['content'] ?? []));
                return ['label' => $label($text)];
            }
            $body['messages'] = [$body['messages'][0], ['role' => 'assistant', 'content' => $json['content'] ?? []]];
        }
        fail(502, 'ai_failed');
    }
    $json = $check($post(GEMINI_URL, ['x-goog-api-key' => $key], [
        'contents' => [['parts' => [['text' => $prompt]]]],
        'tools' => [['google_search' => new stdClass()]],
        'generationConfig' => ['temperature' => 0],
    ]));
    $parts = $json['candidates'][0]['content']['parts'] ?? [];
    return ['label' => $label(implode('', array_map(fn($p) => (string)($p['text'] ?? ''), $parts)))];
}
