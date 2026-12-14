<?php
// Search the web with the server's AI key; the provider call is faked through cfg['ai_post'].

function ws_setup(array $ai = []): array {
    $db = fresh_db();
    create_user($db, 'allan', 'Lord Allan', 'hemmelig1');
    return [$db, login_as($db, 'allan'), ['ai' => $ai + ['provider' => 'gemini', 'key' => 'test-key']]];
}

function test_parse_label_finds_json_in_prose(): void {
    $l = parse_label("Found it:\n{\"name\":\"Hoptimist\",\"brewery\":\"Mikkeller\",\"style\":null,\"country\":\"dk\",\"abv\":\"6,5 %\",\"ibu\":40,\"size\":\"33 cl\"}\nSources …");
    eq(['name' => 'Hoptimist', 'brewery' => 'Mikkeller', 'style' => '', 'country' => 'DK', 'abv' => 6.5, 'ibu' => 40.0, 'size' => '33 cl'], $l);
    eq('', parse_label('{"country":"Denmark"}')['country']); // not a two-letter code
    eq(null, parse_label('{"abv":null}')['abv']);
}

function test_search_web_needs_login_and_key(): void {
    [$db, $as] = ws_setup();
    eq(401, handle($db, 'POST', 'search_web', [], ['name' => 'x'], [], ['ai' => ['key' => 'k']])[0]);
    eq([503, ['ok' => false, 'error' => 'no_ai_key']], handle($db, 'POST', 'search_web', [], ['name' => 'x'], $as, []));
    eq(null, handle($db, 'GET', 'me', [], null, $as, [])[1]['ai']); // me names the service, for the web app's button and messages
    eq('Gemini', handle($db, 'GET', 'me', [], null, $as, ['ai' => ['key' => 'k']])[1]['ai']);
    eq('Claude', handle($db, 'GET', 'me', [], null, $as, ['ai' => ['key' => 'k', 'provider' => 'Claude']])[1]['ai']);
}

function test_search_web_with_gemini(): void {
    [$db, $as, $cfg] = ws_setup();
    $sent = [];
    $cfg['ai_post'] = function (string $url, array $headers, array $body) use (&$sent) {
        $sent = [$url, $headers, $body];
        return [200, ['candidates' => [['content' => ['parts' => [['text' => '{"name":"Hoptimist","brewery":"Mikkeller","abv":6.5}']]]]]]];
    };
    [$s, $j] = handle($db, 'POST', 'search_web', [], ['barcode' => '5741000123456', 'name' => 'Hoptimist', 'brewery' => ''], $as, $cfg);
    eq(200, $s);
    eq('Mikkeller', $j['label']['brewery']);
    eq(6.5, $j['label']['abv']);
    ok(str_contains($sent[0], 'gemini'), 'gemini url');
    eq('test-key', $sent[1]['x-goog-api-key']);
    ok(isset($sent[2]['tools'][0]['google_search']), 'google search tool');
    $prompt = $sent[2]['contents'][0]['parts'][0]['text'];
    ok(str_contains($prompt, '5741000123456') && !str_contains($prompt, 'Brewery:'), $prompt);
}

function test_search_web_with_claude_resumes_a_paused_search(): void {
    [$db, $as, $cfg] = ws_setup(['provider' => 'claude']);
    $calls = [];
    $cfg['ai_post'] = function (string $url, array $headers, array $body) use (&$calls) {
        $calls[] = $body;
        if (count($calls) === 1) return [200, ['stop_reason' => 'pause_turn', 'content' => [['type' => 'server_tool_use', 'id' => 's1', 'name' => 'web_search', 'input' => []]]]];
        return [200, ['stop_reason' => 'end_turn', 'content' => [['type' => 'text', 'text' => 'Here: '], ['type' => 'text', 'text' => '{"name":"Pils","country":"DK"}']]]];
    };
    [$s, $j] = handle($db, 'POST', 'search_web', [], ['name' => 'Pils'], $as, $cfg);
    eq(200, $s);
    eq('DK', $j['label']['country']);
    eq(2, count($calls));
    eq('web_search_20260209', $calls[0]['tools'][0]['type']);
    eq('assistant', $calls[1]['messages'][1]['role']);
}

function test_search_web_reports_provider_errors(): void {
    [$db, $as, $cfg] = ws_setup();
    foreach ([[401, 'ai_bad_key'], [429, 'ai_quota'], [500, 'ai_failed']] as [$code, $err]) {
        $cfg['ai_post'] = fn() => [$code, ['error' => ['message' => 'nope']]];
        eq([502, ['ok' => false, 'error' => $err]], handle($db, 'POST', 'search_web', [], ['name' => 'x'], $as, $cfg));
    }
    $cfg['ai_post'] = fn() => [200, ['candidates' => [['content' => ['parts' => [['text' => 'I could not find it.']]]]]]];
    eq([502, ['ok' => false, 'error' => 'ai_failed']], handle($db, 'POST', 'search_web', [], ['name' => 'x'], $as, $cfg));
    eq(400, handle($db, 'POST', 'search_web', [], ['name' => ' '], $as, $cfg)[0]); // nothing to search for
}

function test_read_label_sends_the_photo(): void {
    [$db, $as, $cfg] = ws_setup();
    $sent = [];
    $cfg['ai_post'] = function (string $url, array $headers, array $body) use (&$sent) {
        $sent = $body;
        return [200, ['candidates' => [['content' => ['parts' => [['text' => '{"name":"Pils","brewery":"Carlsberg","abv":4.6}']]]]]]];
    };
    $jpeg = base64_encode("\xFF\xD8\xFF fake jpeg");
    [$s, $j] = handle($db, 'POST', 'read_label', [], ['image' => $jpeg], $as, $cfg);
    eq(200, $s, json_encode($j));
    eq('Carlsberg', $j['label']['brewery']);
    eq($jpeg, $sent['contents'][0]['parts'][1]['inline_data']['data']);
    eq('application/json', $sent['generationConfig']['responseMimeType']);
    eq(400, handle($db, 'POST', 'read_label', [], ['image' => base64_encode('not a jpeg')], $as, $cfg)[0]);
    eq(400, handle($db, 'POST', 'read_label', [], ['image' => '%%%'], $as, $cfg)[0]);
}

function test_read_label_with_claude_uses_a_schema(): void {
    [$db, $as, $cfg] = ws_setup(['provider' => 'claude']);
    $sent = [];
    $cfg['ai_post'] = function (string $url, array $headers, array $body) use (&$sent) {
        $sent = $body;
        return [200, ['stop_reason' => 'end_turn', 'content' => [['type' => 'text', 'text' => '{"name":"Pils"}']]]];
    };
    eq(200, handle($db, 'POST', 'read_label', [], ['image' => base64_encode("\xFF\xD8\xFFx")], $as, $cfg)[0]);
    eq('json_schema', $sent['output_config']['format']['type']);
    eq('image', $sent['messages'][0]['content'][0]['type']);
}

function test_daily_limit_per_user(): void {
    [$db, $as, $cfg] = ws_setup(['daily' => 2]);
    $cfg['ai_post'] = fn() => [200, ['candidates' => [['content' => ['parts' => [['text' => '{"name":"x"}']]]]]]];
    eq(200, handle($db, 'POST', 'search_web', [], ['name' => 'a'], $as, $cfg)[0]);
    eq(200, handle($db, 'POST', 'read_label', [], ['image' => base64_encode("\xFF\xD8\xFFx")], $as, $cfg)[0]);
    eq([429, ['ok' => false, 'error' => 'ai_limit']], handle($db, 'POST', 'search_web', [], ['name' => 'a'], $as, $cfg));
    create_user($db, 'puddi', 'Lord Puddi', 'hemmelig1');
    eq(200, handle($db, 'POST', 'search_web', [], ['name' => 'a'], login_as($db, 'puddi'), $cfg)[0]); // per user
    $db->exec("UPDATE ai_usage SET day = '2000-01-01'");
    eq(200, handle($db, 'POST', 'search_web', [], ['name' => 'a'], $as, $cfg)[0]); // a new day
}

function test_unreachable_provider_is_ai_failed(): void {
    [$db, $as, $cfg] = ws_setup();
    $cfg['ai_post'] = function () { throw new RuntimeException('SSL certificate problem'); };
    eq([502, ['ok' => false, 'error' => 'ai_failed']], handle($db, 'POST', 'search_web', [], ['name' => 'x'], $as, $cfg));
    eq([502, ['ok' => false, 'error' => 'ai_failed']], handle($db, 'POST', 'read_label', [], ['image' => base64_encode("\xFF\xD8\xFFx")], $as, $cfg));
}

function test_gemini_model_can_be_chosen_in_config(): void {
    [$db, $as, $cfg] = ws_setup();
    $url = '';
    $cfg['ai']['model'] = 'gemini-2.5-flash';
    $cfg['ai_post'] = function (string $u) use (&$url) { $url = $u; return [200, ['candidates' => [['content' => ['parts' => [['text' => '{"name":"x"}']]]]]]]; };
    handle($db, 'POST', 'search_web', [], ['name' => 'Hoptimist'], $as, $cfg);
    ok(str_contains($url, '/models/gemini-2.5-flash:generateContent'), $url);
}
