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
echo "$out"
