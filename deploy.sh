#!/usr/bin/env bash
# Compila, instala en la tele, precompila (AOT) y vuelve a Inicio.
set -e
cd "$(dirname "$0")"
TV=${TV:-192.168.1.128:5555}
./build.sh
adb connect "$TV" >/dev/null 2>&1 || true
# sin instalación incremental: con ella el sistema no llega a precompilar la app
adb -s "$TV" install --no-incremental -r out/inicio.apk | tail -1
adb -s "$TV" shell cmd package compile -m speed -f dev.larry.inicio | tail -1
adb -s "$TV" shell am start -n dev.larry.inicio/.Home >/dev/null
