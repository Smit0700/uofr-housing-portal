#!/usr/bin/env bash
# Runs every time the Codespace starts: builds and starts MySQL, the app and Caddy.
set -euo pipefail
cd "$(dirname "$0")/.."

echo "Waiting for Docker..."
for _ in $(seq 1 60); do
  docker info >/dev/null 2>&1 && break
  sleep 2
done

docker compose up -d --build

echo "Waiting for the site..."
for _ in $(seq 1 90); do
  curl -fs -o /dev/null http://localhost/ && break
  sleep 2
done

# Add demo events and visitors the first time only.
if [ ! -f .devcontainer/.demo-loaded ]; then
  docker compose exec -T db sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' \
    < database/sample_data.sql 2>/dev/null && touch .devcontainer/.demo-loaded
fi

echo
cat .devcontainer/login.txt 2>/dev/null || true
echo "Open the PORTS tab and click the globe icon next to port 80 to open the site."
