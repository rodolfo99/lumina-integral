#!/usr/bin/env bash
# Comprobar que no se cuenten dos veces los descriptores del mismo cliente DRM.
set -euo pipefail
cd -- "$(dirname -- "$0")/.."
datos=$(awk -f scripts/contadores.awk <<'MUESTRA'
archivo /proc/1/fdinfo/4
drm-driver: amdgpu
drm-pdev: 0000:03:00.0
drm-client-id: 24
drm-engine-gfx: 90 ns
drm-engine-compute: 180 ns
drm-engine-capacity-compute: 3
archivo /proc/1/fdinfo/5
drm-driver: amdgpu
drm-pdev: 0000:03:00.0
drm-client-id: 24
drm-engine-gfx: 90 ns
drm-engine-compute: 180 ns
archivo /proc/2/fdinfo/6
drm-driver: i915
drm-pdev: 0000:01:00.0
drm-client-id: 7
drm-engine-render: 875 ns
MUESTRA
)
[[ "$datos" == '0000:03:00.0/24 270' ]]
echo 'OK · El contador DRM suma cómputo y gráficos de AMD sin contar dos veces el cliente.'
