#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"

uso() {
  echo 'Uso: bash indexar.sh [reanudar|estado|pausar|evaluar|exacto]'
  echo 'Sin argumentos activa la indexación en segundo plano. Requiere Lúmina iniciada.'
}

if (( $# > 1 )); then uso >&2; exit 2; fi
accion=${1:-reanudar}
archivo=indexar.sql
case "$accion" in
  reanudar|estado|pausar|exacto) ;;
  evaluar) archivo=pruebas/precision.sql ;;
  -h|--help) uso; exit 0 ;;
  *) uso >&2; exit 2 ;;
esac

if docker compose version >/dev/null 2>&1; then
  comando=(docker compose)
elif docker-compose version >/dev/null 2>&1; then
  comando=(docker-compose)
else
  echo 'Instala Docker con Compose v2 para ejecutar Lúmina.' >&2
  exit 1
fi

"${comando[@]}" -f compose.yaml exec -T db psql -X -U lumina -d lumina \
  -v ON_ERROR_STOP=1 -v accion="$accion" -P pager=off -f - < "$archivo"
