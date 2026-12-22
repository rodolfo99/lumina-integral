#!/usr/bin/env bash
# Simula psql para comprobar que solo hay cambios tras un rechazo y autorización.
set -euo pipefail
cd -- "$(dirname -- "$0")/.."
temporal=$(mktemp -d)
trap 'rm -rf -- "$temporal"' EXIT
export PATH="$temporal:$PATH" registro="$temporal/cambios"
export POSTGRES_PASSWORD="prueba con espacios y ' signo $"
cat > "$temporal/psql" <<'PSQL'
#!/bin/sh
set -eu
case "$*" in
  *"$POSTGRES_PASSWORD"*) echo 'Clave expuesta en argumentos' >&2; exit 4 ;;
  *'-h db -p 5432 -U lumina -d lumina '*'SELECT 1')
    [ "$PGPASSWORD" = "$POSTGRES_PASSWORD" ] || exit 3
    if [ "$modo" = red ]; then echo 'Connection refused' >&2; exit 1; fi
    if [ "$modo" = bien ] || [ -f "$registro" ]; then exit 0; fi
    echo 'FATAL: password authentication failed for user "lumina"' >&2
    exit 2 ;;
  *'-h /var/run/postgresql '*'\password lumina')
    IFS= read -r clave
    IFS= read -r confirmacion
    [ "$clave" = "$POSTGRES_PASSWORD" ] && [ "$confirmacion" = "$clave" ] || exit 3
    echo cambio >> "$registro" ;;
  *) exit 3 ;;
esac
PSQL
chmod +x "$temporal/psql"
probar() {
  local estado=0
  modo="$1" sh -s -- "$2" < scripts/conexion-db.sh > "$temporal/salida" 2>&1 || estado=$?
  [[ $estado == "$3" ]]
  if grep -Fq -- "$POSTGRES_PASSWORD" "$temporal/salida"; then exit 1; fi
}
probar bien comprobar 0
probar bien sincronizar 0
probar red sincronizar 1
probar rechazo comprobar 2
grep -q '28P01' "$temporal/salida"
[[ ! -e $registro ]]
probar rechazo sincronizar 0
probar rechazo sincronizar 0
[[ $(cat "$registro") == cambio ]]
echo 'OK · Se modifica la clave una sola vez, únicamente por rechazo y con solicitud explícita.'
