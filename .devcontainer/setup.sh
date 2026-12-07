#!/usr/bin/env bash
# Runs once when the Codespace is created: makes a .env with random passwords.
set -euo pipefail
cd "$(dirname "$0")/.."

if [ -f .env ]; then
  echo ".env already exists, leaving it as it is."
  exit 0
fi

# Random letters and digits, $1 characters long.
rand() { local s; s="$(head -c 512 /dev/urandom | tr -dc 'A-Za-z0-9')"; printf '%s' "${s:0:$1}"; }
ADMIN_PASSWORD="$(rand 14)"

# The address of port 80 as the browser sees it, e.g. https://name-80.app.github.dev
ORIGIN=""
if [ -n "${CODESPACE_NAME:-}" ] && [ -n "${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN:-}" ]; then
  ORIGIN="https://${CODESPACE_NAME}-80.${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN}"
fi

cat > .env <<EOF
# Made automatically for this Codespace. Not uploaded to GitHub.
DB_USER=society_app
DB_PASSWORD=$(rand 24)
SESSION_SECRET=$(rand 48)
ADMIN_USERNAME=admin
ADMIN_PASSWORD=${ADMIN_PASSWORD}
SOCIETY_NAME=University of Regina Housing
SOCIETY_BLOCKS=A,B,C,D
COOKIE_SECURE=false
TZ=America/Regina
ALLOWED_ORIGINS=${ORIGIN}
DOMAIN=:80
EOF

cat > .devcontainer/login.txt <<EOF
Staff login for this Codespace
  Site:     ${ORIGIN:-http://localhost}
  Username: admin
  Password: ${ADMIN_PASSWORD}
EOF
echo "Created .env with a random admin password (see .devcontainer/login.txt)."
