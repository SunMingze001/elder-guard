@echo off
setlocal
cd /d "%~dp0"
if exist "%ProgramFiles%\Docker\Docker\resources\bin\docker.exe" set "PATH=%ProgramFiles%\Docker\Docker\resources\bin;%PATH%"
set "DC=docker compose"
if "%~1"=="test" set "DC=docker compose -p guardtest --env-file .env.test"
if not defined RESTORE_PROJECT set "RESTORE_PROJECT=guardrestore"
if "%~1"=="restore" set "DC=docker compose -p %RESTORE_PROJECT% --env-file .env -f docker-compose.yml -f deploy/restore.yml"
if "%~1"=="start" goto start
if "%~1"=="issue" goto issue
if "%~1"=="reissue" goto issue
if "%~1"=="accounts" goto accounts
if "%~1"=="stop" goto stop
if "%~1"=="preview" goto preview
if "%~1"=="preview-stop" goto preview-stop
if "%~1"=="health" goto health
if "%~1"=="logs" goto logs
if "%~1"=="shell" goto shell
if "%~1"=="init" goto init
if "%~1"=="migrate" goto migrate
if "%~1"=="test" goto test
if "%~1"=="backup" goto backup
if "%~1"=="restore" goto restore
if "%~1"=="rebuild" goto rebuild
echo start stop health logs shell init migrate test backup restore rebuild preview preview-stop accounts issue reissue
exit /b 2
:issue
%DC% run --rm --no-deps credentials "%~1" "%~2" || exit /b 1
exit /b 0
:accounts
%DC% run --rm --no-deps credentials status || exit /b 1
exit /b 0
:start
docker compose -f deploy/env.yml run --rm envgen || exit /b 1
%DC% config --quiet || exit /b 1
%DC% build api || exit /b 1
%DC% stop api || exit /b 1
%DC% up -d --wait mysql redis || exit /b 1
%DC% run --rm migrate || exit /b 1
%DC% run --rm --no-deps credentials setup || exit /b 1
%DC% up -d --wait || exit /b 1
%DC% ps || exit /b 1
exit /b 0
:stop
%DC% --profile mobile down || exit /b 1
exit /b 0
:preview
if not "%~2"=="" set "PREVIEW_IP=%~2"
%DC% exec -T api java Probe || exit /b 1
%DC% up --no-deps -d --force-recreate --wait preview || exit /b 1
exit /b 0
:preview-stop
%DC% --profile mobile rm -s -f preview || exit /b 1
%DC% run --rm --no-deps preview node /preview.cjs --clear || exit /b 1
exit /b 0
:health
%DC% ps || exit /b 1
%DC% exec -T api java Probe || exit /b 1
exit /b 0
:logs
%DC% logs --tail 120 || exit /b 1
exit /b 0
:shell
%DC% exec api sh || exit /b 1
exit /b 0
:init
%DC% up -d --wait mysql redis || exit /b 1
exit /b 0
:migrate
%DC% stop api || exit /b 1
%DC% run --rm migrate || exit /b 1
%DC% up -d --wait || exit /b 1
exit /b 0
:test
docker compose -f deploy/env.yml run --rm envgen || exit /b 1
%DC% build api || exit /b 1
%DC% stop api || exit /b 1
%DC% up -d --wait mysql redis || exit /b 1
%DC% run --rm migrate || exit /b 1
%DC% run --rm --no-deps credentials fixtures || exit /b 1
%DC% up -d --wait || exit /b 1
%DC% run --rm test || exit /b 1
%DC% run --rm smoke || exit /b 1
%DC% run --rm ui-test || exit /b 1
exit /b 0
:backup
%DC% stop api || exit /b 1
%DC% run --rm db-backup || goto recover
%DC% run --rm redis-backup || goto recover
%DC% run --rm media-backup || goto recover
%DC% up -d --wait || exit /b 1
exit /b 0
:recover
%DC% up -d --wait
exit /b 1
:restore
if not defined RESTORE_PORT set RESTORE_PORT=18082
set API_PORT=%RESTORE_PORT%
%DC% up -d --wait mysql || exit /b 1
%DC% run --rm db-restore || exit /b 1
%DC% run --rm --no-deps migrate || exit /b 1
%DC% run --rm --no-deps redis-restore || exit /b 1
%DC% run --rm media-restore || exit /b 1
%DC% up -d --wait || exit /b 1
%DC% ps || exit /b 1
exit /b 0
:rebuild
%DC% up -d --build --force-recreate --wait || exit /b 1
exit /b 0
