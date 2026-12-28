# Hop Diary server

Plain PHP 8.1+ and MySQL/MariaDB. No framework and no Composer. The phone app and the web app both talk to `api/index.php?r=<route>`.

## Routes

| Route | Method | What it does |
|---|---|---|
| `login` | POST | `{username, password}` gives `{token, user}` |
| `logout`, `me`, `password` | POST, GET, POST | Session and own password |
| `admin/users`, `admin/user` | GET/POST, POST | List, create, disable and reset members, and set `is_admin` and `can_proxy` (admin only) |
| `admin/collections`, `admin/collection` | GET/POST, POST | Collections, who is in them and who owns them (`owner_id`, 0 for nobody; the owner is always a member) (admin only) |
| `requests` | POST | `{from, to, uids, move}`: offer my beers to a collection someone else owns; gives `{id, n}`. Errors: `bad_collection`, `nothing_to_send` 400. `me` lists the collections (`others`: name and owner only) and the requests |
| `request` | GET | `?id=`: the beers offered, for the sender and the owner |
| `request_answer` | POST | `{id, approve}`, the owner only: the server moves or copies the beers, or nothing happens; gives `{done, kept}`. `already_answered` 409 |
| `request_remove` | POST | `{id}`, the sender only: withdraw it, or put an answered one away |
| `sync` | GET, POST | `?collection=&since=` pull, and push of beers and tastings. A tasting may carry `user_id`: another member's vote, allowed for administrators and users with `can_proxy` when that member is in the collection; otherwise it is rejected with `forbidden` (only `rating`, and `date` on a new tasting, are kept from such a vote). A tasting has `tags` (comma-separated flavor keys, max 500 characters) and `buy_again` (`true`, `false` or `null` = not answered) |
| `image` | PUT, GET | `?collection=&name=<sha256>.jpg`, raw JPEG body, at most 5 MB |
| `search_web` | POST | `{barcode, name, brewery}` gives `{label}` from the AI service in `config.php` (`ai`); `me` says which (`ai`: "Gemini", "Claude" or null). Errors: `no_ai_key` 503, `ai_bad_key`/`ai_quota`/`ai_failed` 502, `ai_limit` 429 (per user per day, `ai.daily`, default 30) |
| `read_label` | POST | `{image: base64 JPEG}` gives `{label}` read from the photo; same key, limit and errors as `search_web`, plus `bad_image` 400 |

Send the token as `Authorization: Bearer <token>`. Errors come back as `{"ok":false,"error":"<code>"}`.

## Develop

```
php -d extension=pdo_sqlite server/tests/run.php
```

The tests use SQLite in memory. Set `HOPDIARY_TEST_DSN` (plus `HOPDIARY_TEST_USER` and `HOPDIARY_TEST_PASS`) to run them against a real MySQL database. The tables are emptied first.

## Package

```
bash tools/web/package.sh
```

This writes `build/hopdiary/`, the folder to upload: the web app from `web/` at its root (`index.html`, `css/`, `js/`, `i18n/`, `vendor/`) and the server beside it (`api/`, `lib/`, `install.php`). It leaves out the tests, `config.php` and stored images. It also writes `build/hopdiary.sql`, the MySQL tables for phpMyAdmin, generated from `migrate()` by `tools/web/schema.php`. Upload steps are in the main README under "Hop Diary på nettet".
