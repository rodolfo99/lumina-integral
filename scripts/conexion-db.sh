#!/bin/sh
# Ejecutado en el contenedor db por Compose, sin TTY. La clave nunca sale de db.
set -eu
export LC_ALL=C PGCONNECT_TIMEOUT=6
: "${POSTGRES_PASSWORD:?Falta DB_PASSWORD en la configuracion de Lumina}"
probar() {
  # Usar la red de Compose como el servidor. El socket local puede aceptar sin clave.
  PGPASSWORD="$POSTGRES_PASSWORD" psql -X -w -qAt -h db -p 5432 -U lumina -d lumina \
    -v ON_ERROR_STOP=1 -c 'SELECT 1' >/dev/null
}

if error=$(probar 2>&1); then
  echo 'PostgreSQL acepta la conexion de Lumina.'
  exit 0
fi
case "$error" in
  *'password authentication failed for user "lumina"'*) ;;
  *) printf '%s\n' "$error" >&2; exit 1 ;;
esac

if [ "${1:-}" != sincronizar ]; then
  echo 'PostgreSQL rechazo DB_PASSWORD (28P01). Conserva el volumen acervo.' >&2
  echo 'Recupera el archivo .env de la instalacion original y vuelve a iniciar.' >&2
  echo 'Si perdiste el original, revisa la opcion --sincronizar-db en el README.' >&2
  exit 2
fi

# Solo se llega aqui con una solicitud explicita y un rechazo de contraseña.
# psql calcula el verificador antes de enviar el cambio. No insertar secretos en SQL.
if [ "$(printf '%s' "$POSTGRES_PASSWORD" | tr -d '\r\n')" != "$POSTGRES_PASSWORD" ]; then
  echo 'DB_PASSWORD debe estar en una sola linea.' >&2
  exit 1
fi
printf '%s\n%s\n' "$POSTGRES_PASSWORD" "$POSTGRES_PASSWORD" |
  psql -X -w -q -h /var/run/postgresql -p 5432 -U lumina -d lumina -v ON_ERROR_STOP=1 -c '\password lumina'
probar
echo 'Clave del rol PostgreSQL lumina sincronizada y verificada por TCP.'
exit 0
