#!/usr/bin/env bash
# Builds build/hopdiary/: the web app plus the server, ready to upload, without tests, config.php or stored images.
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
out="$root/build/hopdiary"
rm -rf "$out"
mkdir -p "$out/data"
# the web app sits at the root, next to api/
(cd "$root/web" && tar --exclude=./tests -cf - .) | (cd "$out" && tar -xf -)
cp -r "$root/server/api" "$root/server/lib" "$out/"
cp "$root/server/install.php" "$root/server/config.example.php" "$root/server/.htaccess" "$out/"
cp "$root/server/data/.htaccess" "$out/data/"
[ -f "$root/server/README.md" ] && cp "$root/server/README.md" "$out/"
# the tables as SQL for phpMyAdmin, next to the folder rather than in it: it is not for the web
php -d extension=pdo_sqlite "$root/tools/web/schema.php" > "$root/build/hopdiary.sql"
# upgrading a server from 2.0: run this once in phpMyAdmin
cp "$root/tools/web/upgrade-2.1.sql" "$root/build/hopdiary-upgrade-2.1.sql"
cp "$root/tools/web/upgrade-2.2.sql" "$root/build/hopdiary-upgrade-2.2.sql"
cp "$root/tools/web/upgrade-2.3.sql" "$root/build/hopdiary-upgrade-2.3.sql"
echo "$out"
echo "$root/build/hopdiary.sql"
