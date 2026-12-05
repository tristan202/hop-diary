<?php
function jpeg_bytes(string $seed = 'a'): string { return "\xFF\xD8\xFF\xE0" . str_repeat($seed, 100) . "\xFF\xD9"; }

function image_cfg(): array {
    $dir = sys_get_temp_dir() . '/hopdiary-test-' . bin2hex(random_bytes(4));
    mkdir($dir);
    return ['data_dir' => $dir];
}

function put_image(PDO $db, array $as, int $c, string $bytes, ?string $name = null, array $cfg = []): array {
    return handle($db, 'PUT', 'image', ['collection' => (string)$c, 'name' => $name ?? hash('sha256', $bytes) . '.jpg'], $bytes, $as, $cfg);
}

function test_upload_and_get(): void {
    [$db, $l, $a, $p] = sync_setup();
    $cfg = image_cfg();
    $bytes = jpeg_bytes();
    $name = hash('sha256', $bytes) . '.jpg';
    eq([200, ['ok' => true]], put_image($db, $a, $l, $bytes, null, $cfg));
    eq([200, ['ok' => true]], put_image($db, $a, $l, $bytes, null, $cfg)); // again: idempotent
    [$s, $j] = handle($db, 'GET', 'image', ['collection' => (string)$l, 'name' => $name], null, $p, $cfg);
    eq(200, $s);
    eq($bytes, file_get_contents($j['_file']));
    eq(404, handle($db, 'GET', 'image', ['collection' => (string)$l, 'name' => str_repeat('b', 64) . '.jpg'], null, $p, $cfg)[0]);
    eq(400, handle($db, 'GET', 'image', ['collection' => (string)$l, 'name' => '../config.php'], null, $p, $cfg)[0]);
}

function test_hash_mismatch(): void {
    [$db, $l, $a] = sync_setup();
    eq([400, ['ok' => false, 'error' => 'hash_mismatch']], put_image($db, $a, $l, jpeg_bytes(), hash('sha256', 'other') . '.jpg', image_cfg()));
    eq([400, ['ok' => false, 'error' => 'bad_name']], put_image($db, $a, $l, jpeg_bytes(), 'x.jpg', image_cfg()));
}

function test_not_jpeg(): void {
    [$db, $l, $a] = sync_setup();
    eq([400, ['ok' => false, 'error' => 'not_jpeg']], put_image($db, $a, $l, '<?php echo 1;', null, image_cfg()));
}

function test_too_large(): void {
    [$db, $l, $a] = sync_setup();
    eq(413, put_image($db, $a, $l, "\xFF\xD8\xFF" . str_repeat('x', 5 * 1024 * 1024), null, image_cfg())[0]);
}

function test_image_non_member_forbidden(): void {
    [$db, $l, $a, , $bo] = sync_setup();
    $cfg = image_cfg();
    $bytes = jpeg_bytes();
    eq(403, put_image($db, $bo, $l, $bytes, null, $cfg)[0]);
    put_image($db, $a, $l, $bytes, null, $cfg);
    eq(403, handle($db, 'GET', 'image', ['collection' => (string)$l, 'name' => hash('sha256', $bytes) . '.jpg'], null, $bo, $cfg)[0]);
}

function test_upload_then_add_to_beer(): void {
    [$db, $l, $a, $p] = sync_setup();
    $cfg = image_cfg();
    $one = jpeg_bytes('1'); $two = jpeg_bytes('2');
    $n1 = hash('sha256', $one) . '.jpg'; $n2 = hash('sha256', $two) . '.jpg';
    eq([['uid' => U1, 'reason' => 'missing_image']], push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'Pils'], 'images_add' => [$n1]]])[1]['rejected']);
    put_image($db, $a, $l, $one, null, $cfg);
    put_image($db, $p, $l, $two, null, $cfg);
    eq([], push($db, $a, $l, [['uid' => U1, 'set' => ['name' => 'Pils'], 'images_add' => [$n1]]])[1]['rejected']);
    push($db, $p, $l, [['uid' => U1, 'images_add' => [$n2]]]);
    eq([$n1, $n2], pull($db, $a, $l)['beers'][0]['images']);
    push($db, $a, $l, [['uid' => U1, 'images_remove' => [$n1]]]);
    eq([$n2], pull($db, $a, $l)['beers'][0]['images']);
}
