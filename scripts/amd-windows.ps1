# Instancia privada de Ollama para los controladores AMD de Windows.
$carpeta = Join-Path $env:LOCALAPPDATA 'LuminaIntegral'
$estado = Join-Path $carpeta 'ollama-amd.json'
$registro = Join-Path $carpeta 'ollama-amd.log'


function Stop-LuminaOllama {
    if (-not (Test-Path -LiteralPath $estado)) { return }
    $datos = Get-Content -LiteralPath $estado -Raw | ConvertFrom-Json
    $anterior = Get-Process -Id $datos.id -ErrorAction SilentlyContinue
    # El PID puede haber sido reutilizado. Nunca detener Ollama por nombre.
    if ($anterior -and $anterior.ProcessName -eq 'ollama' -and
        $anterior.Path -eq $datos.ruta -and
        $anterior.StartTime.ToUniversalTime().Ticks.ToString() -eq $datos.inicio) {
        Stop-Process -InputObject $anterior
        if (-not $anterior.WaitForExit(10000)) { throw 'No se pudo detener Ollama de Lumina.' }
        Write-Host 'Ollama de Lumina detenido.'
    }
    Remove-Item -LiteralPath $estado
}

function Test-LuminaRadeon {
    param([string[]]$Lineas)
    # Ante una mezcla de fabricantes, /api/ps por si solo no identifica la GPU.
    $gpu = @($Lineas | Where-Object { $_ -match 'inference compute' -and $_ -match 'library="?(Vulkan|ROCm|HIP)' })
    if (-not $gpu.Count) { return $false }
    foreach ($linea in $gpu) {
        if ($linea -notmatch 'library="?(ROCm|HIP)|Radeon|\bAMD\b') { return $false }
        if ($linea -match 'llvmpipe|swiftshader|lavapipe') { return $false }
    }
    return $true
}

function Start-LuminaRadeon {
$archivos = @('-f','compose.yaml','-f','compose.windows-amd.yaml')
$exe = (Get-Command ollama.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1).Source
if (-not $exe) { throw 'Falta Ollama para Windows. Instala https://ollama.com/download/windows y abre otra terminal.' }
$cfg = (Invoke-LuminaCompose @archivos config --format json | Out-String) | ConvertFrom-Json
$config = $cfg.services.servidor.environment
$puerto = ([uri]$config.OLLAMA_URL).Port
if ($puerto -eq 11434 -or $puerto -lt 1024) { throw 'Indica un PUERTO_OLLAMA_AMD distinto de 11434, por ejemplo 11436.' }
$modelo = $config.MODELO
$base = "http://127.0.0.1:$puerto"
$env:OLLAMA_HOST = "127.0.0.1:$puerto"
$env:OLLAMA_MODELS = Join-Path $carpeta 'modelos'
$env:OLLAMA_KEEP_ALIVE = '10m'
$env:OLLAMA_VULKAN = '1'
$env:CUDA_VISIBLE_DEVICES = '-1'
New-Item -ItemType Directory -Force -Path $env:OLLAMA_MODELS | Out-Null

# Preparar el servidor antes de liberar el puerto de la modalidad anterior.
Invoke-LuminaCompose @archivos build servidor
Stop-LuminaOllama
Invoke-LuminaCompose -f compose.yaml --profile ia stop ollama
if ([Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners().Port -contains $puerto) {
    throw "El puerto $puerto esta ocupado por otro servicio. Revisa PUERTO_OLLAMA_AMD."
}
$proceso = $null
try {
    $proceso = Start-Process -FilePath $exe -ArgumentList 'serve' -PassThru -WindowStyle Hidden -RedirectStandardError $registro -RedirectStandardOutput (Join-Path $carpeta 'ollama-salida.log')
    @{ id = $proceso.Id; inicio = $proceso.StartTime.ToUniversalTime().Ticks.ToString(); ruta = $exe } |
        ConvertTo-Json | Set-Content -LiteralPath $estado -Encoding UTF8
    $tags = $null
    for ($i=0; $i -lt 60; $i++) {
        if ($proceso.HasExited) { throw "Ollama no pudo abrir el puerto $puerto. Revisa $registro" }
        try { $tags = Invoke-RestMethod -Uri "$base/api/tags" -TimeoutSec 2; break }
        catch { Start-Sleep -Milliseconds 500 }
    }
    if (-not $tags -or $proceso.HasExited) { throw "Ollama no responde en $base." }
    $nombres = @($modelo, "${modelo}:latest")
    if (-not ($tags.models | Where-Object { $_.name -in $nombres })) {
        if ($config.AUTO_DESCARGA -ne 'true') { throw "Falta $modelo y AUTO_DESCARGA esta desactivada." }
        & $exe pull $modelo
        if ($LASTEXITCODE -ne 0) { throw "No se pudo descargar $modelo." }
    }
    $prueba = @{model=$modelo; input='Prueba de GPU de Lumina'} | ConvertTo-Json
    $vector = Invoke-RestMethod -Method Post -Uri "$base/api/embed" -ContentType 'application/json' -Body $prueba -TimeoutSec 120
    if (-not $vector.embeddings) { throw 'Ollama no devolvio un vector.' }
    $actual = (Invoke-RestMethod -Uri "$base/api/ps" -TimeoutSec 10).models |
        Where-Object { $_.name -in $nombres -and $_.size_vram -gt 0 } | Select-Object -First 1
    if ($proceso.HasExited -or -not $actual -or -not (Test-LuminaRadeon (Get-Content -LiteralPath $registro))) {
        throw "No se confirmo el uso de una GPU AMD. Revisa el controlador, GGML_VK_VISIBLE_DEVICES y $registro"
    }
    # Confirmar desde la red de Spring que se ve el mismo modelo en GPU.
    $url = $config.OLLAMA_URL + '/api/ps'
    $vista = (Invoke-LuminaCompose @archivos run --rm --no-deps -T --entrypoint curl servidor -fsS --max-time 10 $url | Out-String) | ConvertFrom-Json
    if (-not ($vista.models | Where-Object { $_.digest -eq $actual.digest -and $_.size_vram -gt 0 })) {
        throw "Spring no puede ver el modelo en GPU a traves de $url."
    }
    Invoke-LuminaCompose @archivos run --rm --no-deps -T servidor probar-ia
    Write-Host "GPU AMD detectada. $modelo usa $($actual.size_vram) bytes de memoria de GPU."
    Invoke-LuminaCompose @archivos up -d --wait db servidor
    Write-Host "Ollama de Lumina en $base"
} catch {
    if ($proceso -and -not $proceso.HasExited) { Stop-Process -InputObject $proceso -ErrorAction SilentlyContinue }
    if ($proceso) { Remove-Item -LiteralPath $estado -ErrorAction SilentlyContinue }
    throw
}
}
