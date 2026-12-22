#!/usr/bin/env bash
# Reconstruye la distribución de GitHub en una carpeta local excluida de Git.
set -euo pipefail
cd -- "$(dirname -- "$0")/.."
archivo=dist/lumina-integral.jar
marca=dist/.distribucion
# El ZIP inicial distribuía el JAR completo sin marca. Conservar compilaciones propias.
if [[ -s $archivo && ! -f $marca ]]; then
  if command -v sha256sum >/dev/null 2>&1; then
    actual=$(sha256sum "$archivo")
  else
    actual=$(shasum -a 256 "$archivo")
  fi
  [[ -f distribucion/anteriores.sha256 ]] && grep -Fqx "${actual%% *}" distribucion/anteriores.sha256 || exit 0
fi
read -r suma _ < distribucion/servidor.sha256
[[ $suma =~ ^[0-9a-f]{64}$ ]] || { echo 'Falta la suma del servidor.' >&2; exit 1; }
comprobar() {
  if command -v sha256sum >/dev/null 2>&1; then
    printf '%s  %s\n' "$suma" "$1" | sha256sum --check --status
  else
    [[ $(shasum -a 256 "$1" | cut -d ' ' -f 1) == "$suma" ]]
  fi
}
if [[ -s $archivo ]] && comprobar "$archivo"; then exit 0; fi
mkdir -p dist
temporal=$(mktemp dist/servidor.XXXXXX)
trap 'rm -f -- "$temporal"' EXIT
cat distribucion/lumina-integral.jar.[0-9][0-9][0-9] > "$temporal"
if ! comprobar "$temporal"; then
  echo 'Distribución incompleta. Descarga todas las partes o ejecuta bash compilar.sh.' >&2
  exit 1
fi
printf '%s\n' "$suma" > "$marca"
mv -f -- "$temporal" "$archivo"
echo 'Servidor de Lúmina Integral preparado y verificado.'
