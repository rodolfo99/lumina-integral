@echo off
setlocal EnableExtensions DisableDelayedExpansion
if /i "%~1"=="--help" goto ayuda
if /i "%~1"=="-h" goto ayuda
if "%~1"=="/?" goto ayuda
if not "%~3"=="" goto argumentos
if /i "%~1"=="ficha" goto ficha
if not "%~2"=="" goto argumentos
set "accion=todas"
if "%~1"=="" goto iniciar
for %%A in (todas estado pausar) do if /i "%~1"=="%%A" set "accion=%%A"
if /i "%~1"=="%accion%" goto iniciar
echo(%~1| findstr /R /X "[1-9][0-9]*" >nul || goto argumentos
set "accion=%~1"
goto iniciar

:ficha
echo(%~2| findstr /R /X "[0-9][0-9]* -[0-9][0-9]*" >nul || goto argumentos
set "accion=ficha %~2"

:iniciar
pushd "%~dp0" || exit /b 1
set "comando=docker compose"
docker compose version >nul 2>&1
if not errorlevel 1 goto ejecutar
set "comando=docker-compose"
docker-compose version >nul 2>&1
if not errorlevel 1 goto ejecutar
echo Se requiere Docker con Compose v2. 1>&2
popd
exit /b 1

:ejecutar
%comando% -f compose.yaml exec -T servidor java -Djava.awt.headless=true -Xmx256m -jar /app/app.jar portadas %accion%
set "resultado=%errorlevel%"
popd
exit /b %resultado%

:argumentos
echo Argumentos incorrectos. Ejecuta portadas.bat --help. 1>&2
exit /b 2

:ayuda
echo Uso: portadas.bat [todas^|cantidad^|ficha ID^|estado^|pausar]
echo Sin argumentos crea las portadas pendientes, excepto las 32 de demostracion.
exit /b 0
