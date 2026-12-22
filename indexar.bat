@echo off
setlocal EnableExtensions DisableDelayedExpansion
if not "%~2"=="" goto argumentos
if /i "%~1"=="--help" goto ayuda
if /i "%~1"=="-h" goto ayuda
if "%~1"=="/?" goto ayuda
set "archivo=indexar.sql"
set "accion="
if "%~1"=="" set "accion=reanudar"
for %%A in (reanudar estado pausar evaluar exacto) do if /i "%~1"=="%%A" set "accion=%%A"
if not defined accion goto argumentos
if "%accion%"=="evaluar" set "archivo=pruebas\precision.sql"
pushd "%~dp0" || exit /b 1
set "comando=docker compose"
docker compose version >nul 2>&1
if not errorlevel 1 goto ejecutar
set "comando=docker-compose"
docker-compose version >nul 2>&1
if not errorlevel 1 goto ejecutar
echo Instala Docker con Compose v2 para ejecutar Lumina. 1>&2
popd
exit /b 1

:ejecutar
%comando% -f compose.yaml exec -T db psql -X -U lumina -d lumina -v ON_ERROR_STOP=1 -v accion=%accion% -P pager=off -f - < "%archivo%"
set "resultado=%errorlevel%"
popd
exit /b %resultado%

:argumentos
echo Argumentos incorrectos. Ejecuta indexar.bat --help para ver las opciones. 1>&2
exit /b 2

:ayuda
echo Uso: indexar.bat [reanudar^|estado^|pausar^|evaluar^|exacto]
echo Sin argumentos activa la indexacion en segundo plano. Requiere Lumina iniciada.
exit /b 0
