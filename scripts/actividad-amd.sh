#!/bin/sh
# Ejecutar dentro del contenedor de Ollama. Solo devuelve contadores DRM y sus identificadores.
for p in /proc/[0-9]*; do
  [ -r "$p/comm" ] || continue
  read -r nombre < "$p/comm" || continue
  case "$nombre" in ollama*|runner*|llama*) ;; *) continue ;; esac
  for fd in "$p"/fd/*; do
    # Solo los descriptores de dispositivo dentro del contenedor.
    [ -c "$fd" ] || continue
    f="$p/fdinfo/${fd##*/}"
    [ -r "$f" ] || continue
    printf 'archivo %s\n' "$f"
    while read -r tipo valor unidad resto; do
      case "$tipo" in
        drm-driver:|drm-pdev:|drm-client-id:|drm-engine-compute*:|drm-engine-gfx*:|drm-engine-render*:|drm-engine-Compute*:|drm-engine-GFX*:)
          printf '%s %s %s\n' "$tipo" "$valor" "$unidad" ;;
      esac
    done < "$f" 2>/dev/null || :
  done
done
