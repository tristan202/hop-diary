<?php
// Copy to config.php and fill in the database details from your web hotel's control panel.
return [
    'dsn' => 'mysql:host=localhost;dbname=hopdiary;charset=utf8mb4',
    'user' => '',
    'pass' => '',
    // Optional: "Search the web" in the web app. The server sends the beer's barcode/name/brewery to this service
    // with your key; leave the key empty to hide the button. provider: 'gemini' (free quota) or 'claude' (paid per use).
    // Each user may make 'daily' AI calls a day (default 30). The phone uses this key too when signed in without its own.
    // 'ai' => ['provider' => 'gemini', 'key' => '', 'daily' => 30],
    // Optional for Gemini: 'model' => 'gemini-2.5-flash' (a model your key's free tier allows).
];
