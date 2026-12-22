#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
umask 077

uso() {
  echo 'Uso: bash iniciar.sh [auto|cpu|amd|nvidia|rocm|vulkan|base|ia] [--validar|--sincronizar-db]'
  echo 'Sin argumentos se aplica el modo guardado en Administración. El modo automático prueba AMD, NVIDIA y CPU en ese orden.'
  echo 'Con --sincronizar-db, si PostgreSQL rechaza la clave, se cambia la del rol lumina a DB_PASSWORD del .env.'
  echo 'Con --validar solo se comprueban los archivos de Compose, sin arrancar servicios.'
}
modo=${1:-guardado}
validar=0
accion_db=comprobar
case "$modo" in
  -h|--help) uso; exit 0 ;;
  --validar) modo=guardado; validar=1 ;;
  --sincronizar-db) modo=guardado; accion_db=sincronizar ;;
  ia) modo=cpu ;;
  auto|base|cpu|guardado|amd|rocm|vulkan|nvidia) ;;
  *) uso >&2; exit 2 ;;
esac
if (( $# > 2 )); then uso >&2; exit 2; fi
if (( $# == 2 )); then
  if (( validar )) || [[ $accion_db == sincronizar ]]; then uso >&2; exit 2; fi
  case "$2" in
    --validar) validar=1 ;;
    --sincronizar-db) accion_db=sincronizar ;;
    *) uso >&2; exit 2 ;;
  esac
fi
if [[ $accion_db == sincronizar && ( ! -s .env || -n ${DB_PASSWORD+x} ) ]]; then
  echo 'Para sincronizar se requiere el .env local y que DB_PASSWORD no esté definida en la terminal.' >&2
  exit 2
fi
if docker compose version >/dev/null 2>&1; then
  motor=(docker compose)
elif docker-compose version >/dev/null 2>&1; then
  motor=(docker-compose)
else
  echo 'Se necesita Docker con Compose v2.' >&2; exit 1
fi
bash scripts/preparar-jar.sh
if (( validar )); then
  # La validación sin .env no debe generar claves ni preparar volúmenes.
  if [[ ! -e .env ]]; then export DB_PASSWORD=solo-validacion ADMIN_PASSWORD=solo-validacion; fi
elif [[ ! -e .env ]]; then
  temporal=$(mktemp .env.XXXXXX)
  trap 'rm -f -- "$temporal"' EXIT
  while IFS= read -r linea; do
    case "$linea" in
      ADMIN_PASSWORD=|DEMO_PASSWORD=|DB_PASSWORD=) printf '%s%s\n' "$linea" "$(od -An -N18 -tx1 /dev/urandom | tr -d ' \n')" ;;
      *) printf '%s\n' "$linea" ;;
    esac
  done < .env.example > "$temporal"
  mv -- "$temporal" .env
fi

base=("${motor[@]}" -f compose.yaml)
preparar_compose() {
  dc=("${base[@]}")
  export MODO_EN_USO="$1"
  if [[ $1 != base ]]; then
    export OLLAMA_URL=http://ollama:11434 AUTO_DESCARGA=true
    dc+=(--profile ia)
  fi
  case "$1" in
    cpu) dc+=(-f compose.cpu.yaml) ;;
    rocm) dc+=(-f compose.amd.yaml) ;;
    vulkan) dc+=(-f compose.vulkan.yaml) ;;
    nvidia) dc+=(-f compose.gpu.yaml) ;;
    base) ;;
    *) echo 'Modo de inicio desconocido.' >&2; return 2 ;;
  esac
}

if (( validar )); then
  case "$modo" in
    amd) modos=(rocm vulkan) ;;
    guardado|auto) modos=(base cpu rocm vulkan nvidia) ;;
    *) modos=("$modo") ;;
  esac
  export LUMINA_RENDER=/dev/dri/renderD128
  for opcion in "${modos[@]}"; do
    preparar_compose "$opcion"
    "${dc[@]}" config --quiet
    echo "Compose válido para $opcion."
  done
  echo 'Se validó la configuración. No se ha comprobado el hardware.'
  exit 0
fi

"${base[@]}" up -d --wait db
"${base[@]}" exec -T db sh -s -- "$accion_db" < scripts/conexion-db.sh
if [[ $modo == guardado ]]; then
  modo=$("${base[@]}" exec -T db psql -XqAt -U lumina -d lumina -v ON_ERROR_STOP=1 -f - < scripts/modo.sql)
fi

seleccionar_radeon() {
  local nodo fabricante
  local candidatos=(/dev/dri/renderD*)
  if [[ -n ${LUMINA_RENDER:-} ]]; then candidatos=("$LUMINA_RENDER"); fi
  for nodo in "${candidatos[@]}"; do
    [[ "$nodo" =~ ^/dev/dri/renderD[0-9]+$ && -c $nodo ]] || continue
    fabricante="/sys/class/drm/${nodo##*/}/device/vendor"
    if [[ -r $fabricante && $(<"$fabricante") == 0x1002 ]]; then
      export LUMINA_RENDER="$nodo"
      echo "GPU AMD detectada en $LUMINA_RENDER."
      return 0
    fi
  done
  echo 'No se detectó una GPU AMD en /dev/dri.' >&2
  return 1
}

source scripts/verificar-amd.sh
probar_radeon() {
  preparar_compose "$1" || return 1
  echo "Verificando la GPU AMD mediante $1."
  "${dc[@]}" up -d --wait --wait-timeout 150 ollama || return 1
  comprobar_amd arranque || return 1
  echo "Ollama asignó memoria de GPU AMD mediante $1."
}

detectar_nvidia() {
  [[ -c /dev/nvidia0 || -c /dev/nvidiactl ]] && return 0
  if command -v nvidia-smi >/dev/null 2>&1 && nvidia-smi -L 2>/dev/null | grep -q '^GPU '; then return 0; fi
  [[ -c /dev/dxg && -x /usr/lib/wsl/lib/nvidia-smi ]] && /usr/lib/wsl/lib/nvidia-smi -L 2>/dev/null | grep -q '^GPU '
}

probar_nvidia() {
  preparar_compose nvidia || return 1
  echo 'Verificando la GPU NVIDIA.'
  "${dc[@]}" up -d --wait --wait-timeout 150 ollama || return 1
  "${dc[@]}" run --rm --no-deps -T servidor probar-ia || return 1
  "${dc[@]}" exec -T -e OLLAMA_HOST=127.0.0.1:11434 ollama ollama ps || return 1
}

export MODO_SOLICITADO="$modo"
case "$modo" in
  base|cpu)
    preparar_compose "$modo"
    if [[ $modo == base ]]; then "${base[@]}" --profile ia stop ollama; fi
    "${dc[@]}" up --build -d --wait
    ;;
  auto|amd|rocm|vulkan|nvidia)
    amd=()
    nvidia=()
    if seleccionar_radeon; then
      if [[ $modo != vulkan && -c /dev/kfd ]]; then amd+=(rocm); fi
      if [[ $modo != rocm ]]; then amd+=(vulkan); fi
    fi
    if detectar_nvidia; then nvidia+=(nvidia); else echo 'No se detectó una GPU NVIDIA.'; fi
    if [[ $modo == nvidia ]]; then
      intentos=("${nvidia[@]}" "${amd[@]}")
    else
      intentos=("${amd[@]}" "${nvidia[@]}")
    fi
    "${base[@]}" build servidor
    verificado=0
    for opcion in "${intentos[@]}"; do
      if [[ $opcion == nvidia ]]; then
        if probar_nvidia; then verificado=1; break; fi
      else
        if probar_radeon "$opcion"; then verificado=1; break; fi
      fi
      echo "No se pudo confirmar la aceleración con $opcion. Se probará la siguiente opción." >&2
      "${dc[@]}" stop ollama || true
    done
    if (( ! verificado )); then
      echo 'Ninguna GPU pasó la comprobación. Se usará la CPU automáticamente.'
      preparar_compose cpu
    fi
    "${dc[@]}" up -d --wait
    ;;
  *) echo 'No se reconoce la preferencia. Ejecuta bash iniciar.sh auto.' >&2; exit 2 ;;
esac
puerto=$(sed -n 's/^PUERTO_WEB=//p' .env | head -n 1)
puerto=${puerto%$'\r'}
puerto=${PUERTO_WEB:-${puerto:-8091}}
interfaz=$(sed -n 's/^IP_WEB=//p' .env | head -n 1)
interfaz=${IP_WEB-${interfaz%$'\r'}}
if [[ -z $interfaz || $interfaz == 0.0.0.0 ]]; then
  echo "Lúmina Integral · $MODO_EN_USO · http://localhost:$puerto/"
  echo "Acceso por red activo en el puerto $puerto. En el celular usa la IP del servidor."
  if command -v ip >/dev/null; then
    ip -o -4 addr show up scope global 2>/dev/null | awk -v puerto="$puerto" '
      $2 !~ /^(docker|br-|veth)/ { split($4,ip,"/"); print "  " $2 " · http://" ip[1] ":" puerto "/" }
    ' || true
  fi
else
  echo "Lúmina Integral · $MODO_EN_USO · http://$interfaz:$puerto/"
fi
echo 'Claves iniciales en .env. ADMIN_PASSWORD para admin y DEMO_PASSWORD para rodolfo, sofia, mateo e invitado si habilitaste la demo.'
