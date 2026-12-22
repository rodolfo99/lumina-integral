@echo off
setlocal
pushd "%~dp0" || exit /b 1
node scripts\compilar.mjs
set "salida=%errorlevel%"
popd
exit /b %salida%
