#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
if docker compose version >/dev/null 2>&1; then
  motor=(docker compose)
elif docker-compose version >/dev/null 2>&1; then
  motor=(docker-compose)
else
  echo 'Se necesita Docker con Compose v2.' >&2
  exit 1
fi
dc=("${motor[@]}" -f compose.yaml --profile ia)
# Consultar el puerto publicado antes de detener el servidor, incluso si cambió el .env.
direccion=$("${dc[@]}" port servidor 8080 2>/dev/null || true)
puerto=${direccion##*:}
"${dc[@]}" stop
activos=$("${dc[@]}" ps --status running --services)
if [[ -n $activos ]]; then
  printf 'Quedan servicios de Lúmina Integral en ejecución.\n%s\n' "$activos" >&2
  exit 1
fi
echo 'Lúmina Integral se detuvo. El mismo servidor aloja la web y la API.'
if [[ $puerto =~ ^[0-9]+$ ]] && command -v ss >/dev/null 2>&1; then
  if escucha=$(ss -H -ltn "sport = :$puerto") && [[ -n $escucha ]]; then
    echo "Todavía hay un proceso escuchando en el puerto local $puerto. Identifícalo con el siguiente comando." >&2
    echo "sudo ss -ltnp 'sport = :$puerto'" >&2
    exit 1
  fi
fi
