#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
umask 077
if [[ ! -f .env ]]; then
  read -rp 'HTTPS domain (without scheme): ' domain
  [[ "$domain" =~ ^[a-zA-Z0-9.-]+$ ]] || exit 1
  read -rsp 'OpenAI API key: ' key
  echo
  [[ "$key" =~ ^sk-[a-zA-Z0-9_-]+$ ]] || exit 1
  printf 'DOMAIN=%s\nAPP_TOKEN=%s\nOPENAI_API_KEY=%s\nDB_PASSWORD=%s\n' "$domain" "$(openssl rand -hex 24)" "$key" "$(openssl rand -hex 24)" > .env
fi
docker compose up -d --build
for i in {1..30}; do
 if curl -fsS http://127.0.0.1:8080/health >/dev/null 2>&1; then
 echo 'Local API ready. Keep this pairing token private:'
 grep -E '^(DOMAIN|APP_TOKEN)=' .env
 exit 0
 fi
 sleep 2
done
echo "Check docker compose logs api"
exit 1
