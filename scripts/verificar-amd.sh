# Requiere el arreglo dc de Docker Compose. No usa el socket de Docker desde la web.
leer_contadores() {
  "${dc[@]}" exec -T ollama sh -s < scripts/actividad-amd.sh 2>/dev/null | awk -f scripts/contadores.awk
}
comprobar_amd() {
  local etapa=$1 nodos nodo fabricante dispositivo driver pci nombre anterior posterior diferencia
  local -a prueba
  nodos=$("${dc[@]}" exec -T ollama sh -c 'for n in /dev/dri/renderD*; do [ ! -c "$n" ] || printf "%s\n" "$n"; done') || return 1
  if [[ ! $nodos =~ ^/dev/dri/renderD[0-9]+$ ]]; then
    echo 'Ollama debe tener acceso a un único nodo de render de la Radeon.' >&2; return 1
  fi
  nodo=$nodos
  dispositivo="/sys/class/drm/${nodo##*/}/device"
  [[ -r "$dispositivo/vendor" ]] || { echo 'No se pudo identificar la GPU local.' >&2; return 1; }
  fabricante=$(<"$dispositivo/vendor")
  driver=$(basename "$(readlink -f "$dispositivo/driver")")
  pci=$(basename "$(readlink -f "$dispositivo")")
  if [[ $fabricante != 0x1002 || $driver != amdgpu ]]; then
    echo "Controlador o fabricante incorrecto para $nodo." >&2; return 1
  fi
  echo "AMD · $nodo · PCI $pci · controlador $driver"
  if command -v lspci >/dev/null 2>&1; then lspci -s "$pci" -nn || true; fi
  if [[ $etapa == arranque ]]; then
    prueba=("${dc[@]}" run --rm --no-deps -T servidor probar-ia)
  else
    prueba=("${dc[@]}" exec -T servidor java -Xmx192m -jar /app/app.jar probar-ia)
  fi
  # La primera llamada evita confundir la carga inicial del modelo con la inferencia.
  if ! "${prueba[@]}"; then
    if [[ $etapa == arranque ]]; then
      # El siguiente perfil sustituye al contenedor. Mostrar solo el diagnostico de GPU.
      "${dc[@]}" logs --no-color --tail=120 ollama 2>&1 |
        grep -Ei 'inference compute|ignoring.*(GPU|integrated)|no compatible GPUs|unable to load.*(rocm|vulkan)|offloaded .+ layers|skipping.*(GPU|integrated)' |
        grep -Eiv 'server config|environment|env=|password|authorization|token' | tail -8 >&2 || true
    fi
    return 1
  fi
  anterior=$(leer_contadores || true)
  "${prueba[@]}" || return 1
  posterior=$(leer_contadores || true)
  "${dc[@]}" exec -T -e OLLAMA_HOST=127.0.0.1:11434 ollama ollama ps || return 1
  diferencia=$(printf '%s\n---\n%s\n' "$anterior" "$posterior" | awk -v pci="$pci" '
    $1=="---" {despues=1; next}
    index($1,pci "/")!=1 {next}
    !despues {ini[$1]=$2; next}
    ($1 in ini) && $2>=ini[$1] {delta+=$2-ini[$1]; medido=1}
    END{if (medido) printf "%.0f",delta}')
  if [[ -n $diferencia && $diferencia != 0 ]]; then
    echo "Actividad AMD medida en Ollama durante la segunda prueba · $diferencia ns de motor gráfico o cómputo."
  else
    echo 'Ollama informa memoria de GPU para el modelo. El controlador no permitió medir un incremento del contador de cómputo por proceso.'
  fi
}
