#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
uso() {
  echo 'Uso: bash portadas.sh [todas|cantidad|ficha ID|estado|pausar]'
  echo 'Sin argumentos crea las portadas pendientes, excepto las 32 de demostración.'
}
accion=${1:-todas}
if [[ "$accion" == --help || "$accion" == -h ]]; then uso; exit 0; fi
if [[ "$accion" == ficha ]]; then
  if (( $# != 2 )) || [[ ! $2 =~ ^-?[0-9]+$ ]]; then uso >&2; exit 2; fi
elif (( $# > 1 )) || [[ ! $accion =~ ^(todas|estado|pausar|[1-9][0-9]*)$ ]]; then
  uso >&2; exit 2
fi
if docker compose version >/dev/null 2>&1; then
  comando=(docker compose)
elif docker-compose version >/dev/null 2>&1; then
  comando=(docker-compose)
else
  echo 'Se requiere Docker con Compose v2.' >&2; exit 1
fi
"${comando[@]}" -f compose.yaml exec -T servidor java -Djava.awt.headless=true -Xmx256m -jar /app/app.jar portadas "$@"
