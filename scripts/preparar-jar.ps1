$ErrorActionPreference='Stop'
Set-Location -LiteralPath (Split-Path -Parent $PSScriptRoot)
$destino=Join-Path (Get-Location) 'dist/lumina-integral.jar'
$marca=Join-Path (Get-Location) 'dist/.distribucion'
# Solo actualizar un JAR sin marca si pertenece a una distribucion anterior.
if ((Test-Path $destino) -and (Get-Item $destino).Length -gt 0 -and !(Test-Path $marca)) {
    if (!(Test-Path 'distribucion/anteriores.sha256')) { return }
    $actual=(Get-FileHash -Algorithm SHA256 $destino).Hash
    if ($actual -notin @(Get-Content 'distribucion/anteriores.sha256')) { return }
}
$suma=((Get-Content 'distribucion/servidor.sha256' -TotalCount 1) -split '\s+')[0]
if ($suma -notmatch '^[0-9a-f]{64}$') {throw 'Falta la suma del servidor.'}
if ((Test-Path $destino) -and (Get-FileHash -Algorithm SHA256 $destino).Hash -eq $suma) {return}
New-Item -ItemType Directory -Force -Path 'dist' | Out-Null
$temp=Join-Path (Get-Location) ('dist/servidor-'+[guid]::NewGuid().ToString('N'))
try {
    $salida=[IO.File]::Open($temp, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write)
    try {
        $partes=Get-ChildItem -LiteralPath 'distribucion' -File | Where-Object { $_.Name -match '^lumina-integral\.jar\.\d{3}$' } | Sort-Object Name
        foreach ($parte in $partes) {
            $entrada=[IO.File]::OpenRead($parte.FullName)
            try { $entrada.CopyTo($salida) } finally { $entrada.Dispose() }
        }
    } finally { $salida.Dispose() }
    if ((Get-FileHash -Algorithm SHA256 $temp).Hash -ne $suma) {
        throw 'Distribucion incompleta. Descarga todas las partes o ejecuta compilar.bat.'
    }
    [IO.File]::WriteAllText($marca, $suma)
    Move-Item -LiteralPath $temp -Destination $destino -Force
    Write-Host 'Servidor de Lumina Integral preparado y verificado.'
} finally {
    if (Test-Path $temp) {Remove-Item -LiteralPath $temp}
}
