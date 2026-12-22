#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
if docker compose version >/dev/null 2>&1; then
  dc=(docker compose -f compose.yaml --profile ia)
elif docker-compose version >/dev/null 2>&1; then
  dc=(docker-compose -f compose.yaml --profile ia)
else
  echo 'Se necesita Docker con Compose v2.' >&2; exit 1
fi
modo=$("${dc[@]}" exec -T servidor printenv MODO_EN_USO) || { echo 'Inicia Lúmina Integral con bash iniciar.sh amd.' >&2; exit 1; }
case "$modo" in
  rocm|vulkan) echo "Comprobando aceleración AMD con $modo." ;;
  *) echo "El servidor está en modo $modo. Ejecuta bash iniciar.sh amd para usar la Radeon." >&2; exit 1 ;;
esac
source scripts/verificar-amd.sh
comprobar_amd actual
