$ErrorActionPreference='Stop'
Set-Location -LiteralPath (Split-Path -Parent $PSScriptRoot)
$validar = $false
$accionDb = 'comprobar'
$modo = 'guardado'
foreach ($valor in $args) {
    if ($valor -eq '--sincronizar-db' -and !$validar -and $accionDb -eq 'comprobar') {$accionDb='sincronizar'; continue}
    if ($valor -eq '--validar' -and -not $validar -and $accionDb -eq 'comprobar') {$validar=$true; continue}
    if ($valor -in @('--help','-h','/?')) {
        Write-Host 'Uso: iniciar.bat [auto|cpu|amd|nvidia|base|ia] [--validar|--sincronizar-db]'
        exit 0
    }
    if ($modo -ne 'guardado' -or $valor -notin @('auto','base','cpu','ia','amd','nvidia','detener')) {
        throw 'Uso: iniciar.bat [auto|cpu|amd|nvidia|base|ia] [--validar|--sincronizar-db]'
    }
    $modo=$valor.ToLowerInvariant()
}
if ($accionDb -eq 'sincronizar' -and ($modo -eq 'detener' -or !(Test-Path .env -PathType Leaf) -or !(Get-Item -Force .env).Length -or (Test-Path Env:DB_PASSWORD))) {
    throw 'Para sincronizar se requiere el .env local y que DB_PASSWORD no este definida en la terminal.'
}
if ($modo -eq 'ia') { $modo='cpu' }
function Invoke-LuminaCompose {
    & docker compose @args
    if ($LASTEXITCODE -ne 0) {throw "Docker Compose devolvio el codigo $LASTEXITCODE."}
}
Invoke-LuminaCompose version | Out-Null
if ($modo -eq 'detener') {
    . "$PSScriptRoot/amd-windows.ps1"
    Stop-LuminaOllama
    Invoke-LuminaCompose -f compose.yaml --profile ia stop
    exit 0
}
& "$PSScriptRoot/preparar-jar.ps1"
function Get-ComposeArgs([string]$opcion) {
    $env:MODO_EN_USO=$opcion
    $lista=@('-f','compose.yaml')
    if ($opcion -in @('cpu','nvidia')) {
        $env:OLLAMA_URL='http://ollama:11434'
        $env:AUTO_DESCARGA='true'
        $lista+=@('--profile','ia','-f')
        if ($opcion -eq 'cpu') {$lista+='compose.cpu.yaml'} else {$lista+='compose.gpu.yaml'}
    } elseif ($opcion -eq 'amd') {
        $lista+=@('-f','compose.windows-amd.yaml')
    } elseif ($opcion -ne 'base') {throw 'Modo no valido. Prueba iniciar.bat base.'}
    return $lista
}
if ($validar) {
    if (!(Test-Path '.env')) {
        $env:DB_PASSWORD='solo-validacion'
        $env:ADMIN_PASSWORD='solo-validacion'
    }
    $modos=@($modo)
    if ($modo -in @('guardado','auto')) {$modos=@('base','cpu','amd','nvidia')}
    foreach($m in $modos) {
        $archivos=Get-ComposeArgs $m
        Invoke-LuminaCompose @archivos config --quiet
        Write-Host "Compose valido para $m. Hardware sin comprobar."
    }
    exit 0
}
if (!(Test-Path '.env')) {
    $lineas=Get-Content -Encoding UTF8 .env.example
    $generador=[Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $contenido=foreach ($linea in $lineas) {
            if ($linea -match '^(ADMIN|DB|DEMO)_PASSWORD=$') {
                $bytes=New-Object byte[] 18
                $generador.GetBytes($bytes)
                $linea + [BitConverter]::ToString($bytes).Replace('-','').ToLowerInvariant()
            } else {$linea}
        }
        [IO.File]::WriteAllLines((Join-Path (Get-Location) '.env'),[string[]]$contenido,[Text.UTF8Encoding]::new($false))
    } finally {$generador.Dispose()}
}
Invoke-LuminaCompose -f compose.yaml up -d --wait db
$pruebaDb=(Get-Content -Raw -Encoding UTF8 'scripts/conexion-db.sh').Replace("`r", "")
$pruebaDb | docker compose -f compose.yaml exec -T db sh -s -- $accionDb
if ($LASTEXITCODE -ne 0) {throw 'No se pudo verificar la conexion con PostgreSQL. Revisa el mensaje anterior.'}
if ($modo -eq 'guardado') {
    $modo=(Get-Content 'scripts/modo.sql' | docker compose -f compose.yaml exec -T db psql -XqAt -U lumina -d lumina -v ON_ERROR_STOP=1 -f - | Out-String).Trim()
    if ($LASTEXITCODE -ne 0) {throw 'No se pudo consultar el modo de procesamiento.'}
}
. "$PSScriptRoot/amd-windows.ps1"
$env:MODO_SOLICITADO=$modo
if ($modo -in @('auto','amd','nvidia')) {
    try {
        $tarjetas=@(Get-CimInstance -ClassName Win32_VideoController -ErrorAction Stop)
    } catch {
        $tarjetas=@()
        Write-Host 'No se pudo consultar el hardware de video.'
    }
    $hayRadeon=@($tarjetas | Where-Object { $_.PNPDeviceID -match 'VEN_1002' -or $_.Name -match 'Radeon' }).Count -gt 0
    $hayNvidia=@($tarjetas | Where-Object { $_.PNPDeviceID -match 'VEN_10DE' -or $_.Name -match 'NVIDIA' }).Count -gt 0
    $intentos=@('amd','nvidia')
    if ($modo -eq 'nvidia') {$intentos=@('nvidia','amd')}
    $modo='cpu'
    foreach ($opcion in $intentos) {
        if ($opcion -eq 'amd' -and !$hayRadeon) {continue}
        if ($opcion -eq 'nvidia' -and !$hayNvidia) {continue}
        try {
            $archivos=Get-ComposeArgs $opcion
            if ($opcion -eq 'amd') {
                Start-LuminaRadeon
            } else {
                Invoke-LuminaCompose @archivos build servidor
                Invoke-LuminaCompose @archivos up -d --wait --wait-timeout 150 ollama
                Invoke-LuminaCompose @archivos run --rm --no-deps -T servidor probar-ia
                Invoke-LuminaCompose @archivos up -d --wait
                Stop-LuminaOllama
            }
            $modo=$opcion
            break
        } catch {
            Write-Warning "No se pudo verificar la GPU $opcion. $($_.Exception.Message)"
        }
    }
    if ($modo -eq 'cpu') {
        Write-Host 'Ninguna GPU paso la prueba. Se usara la CPU automaticamente.'
    }
}
if ($modo -in @('base','cpu')) {
    $archivos=Get-ComposeArgs $modo
    if ($modo -eq 'base') {Invoke-LuminaCompose -f compose.yaml --profile ia stop ollama}
    Invoke-LuminaCompose @archivos up --build -d --wait
    Stop-LuminaOllama
} elseif ($modo -notin @('amd','nvidia')) {
    throw 'Modo de procesamiento desconocido.'
}
$puerto='8091'
$interfaz=''
foreach ($linea in Get-Content .env) {
    if ($linea -match '^PUERTO_WEB=(\d+)$') {$puerto=$Matches[1]}
    if ($linea -match '^IP_WEB=(.*)$') {$interfaz=$Matches[1].Trim()}
}
if ($env:PUERTO_WEB) {$puerto=$env:PUERTO_WEB}
if ($env:IP_WEB) {$interfaz=$env:IP_WEB}
if (!$interfaz -or $interfaz -eq '0.0.0.0') {
    Write-Host "Lumina Integral - $modo - http://localhost:$puerto/"
    Write-Host "Acceso por red activo en el puerto $puerto. En el celular usa la IP del servidor."
    if (Get-Command Get-NetIPConfiguration -ErrorAction SilentlyContinue) {
        try {
            foreach ($red in Get-NetIPConfiguration -ErrorAction Stop) {
                foreach ($ip in $red.IPv4Address) {
                    Write-Host "  $($red.InterfaceAlias) - http://$($ip.IPAddress):$puerto/"
                }
            }
        } catch {Write-Host 'Consulta la direccion IPv4 con ipconfig.'}
    }
} else {
    Write-Host "Lumina Integral - $modo - http://${interfaz}:$puerto/"
}
Write-Host 'Claves iniciales en .env. ADMIN_PASSWORD para admin y DEMO_PASSWORD para los perfiles de muestra.'
