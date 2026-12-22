# Varios descriptores pueden apuntar a un mismo cliente. Se cuenta solo una vez.
function registrar(    k) {
    if (driver=="amdgpu" && cliente!="" && dispositivo!="" && medido) {
        k=dispositivo "/" cliente
        if (!(k in tiempos) || tiempos[k]<suma) tiempos[k]=suma
    }
}
$1=="archivo" {
    registrar()
    driver=cliente=dispositivo=""
    suma=medido=0
}
$1=="drm-driver:" {driver=$2}
$1=="drm-client-id:" {cliente=$2}
$1=="drm-pdev:" {dispositivo=$2}
tolower($1) ~ /^drm-engine-(gfx|compute|render)[0-9]*:$/ && $3=="ns" && $2 ~ /^[0-9]+$/ {
    suma+=$2
    medido=1
}
END {
    registrar()
    for (k in tiempos) printf "%s %.0f\n", k, tiempos[k]
}
