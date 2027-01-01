#!/usr/bin/env bash
# Recorre Rover en el teléfono virtual y guarda capturas y errores en ./salida
P=io.github.invisibleting.rover.debug; A=$P/com.junkfood.seal.MainActivity; mkdir -p salida
S=http://10.0.2.2:8000
shot(){ adb exec-out screencap -p > "salida/$1.png"; echo "$1 pid=$(adb shell pidof $P)"; }
t(){ python3 tools/prueba/tocar.py "$1" "${2:-0}"; sleep ${3:-3}; }
back(){ adb shell input keyevent BACK; sleep ${1:-3}; }
compartir(){ adb shell "am start -n $A -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '$1'" >/dev/null; sleep ${2:-5}; }
cola(){ adb shell "run-as $P cat files/rover_queue.json 2>/dev/null || echo []" | python3 -c "import json,sys;[print('  ',i['url'][-60:],'| falló' if i['failed'] else '| pendiente',i['report'][-260:].replace(chr(10),' ')) for i in json.load(sys.stdin)]"; }
ffmpeg -v error -y -f lavfi -i testsrc2=s=720x1280:r=30:d=25 -f lavfi -i sine=d=25 -c:v libx264 -b:v 3M -pix_fmt yuv420p -movflags +faststart video.mp4; ls -l video.mp4
python3 tools/prueba/servidor.py > salida/servidor.txt 2>&1 &
adb wait-for-device; adb root; sleep 3; adb wait-for-device
adb shell setprop ro.hw_timeout_multiplier 20; adb shell setprop persist.sys.locale es-GT; adb shell stop; sleep 3; adb shell start; sleep 5; adb wait-for-device
for i in $(seq 1 60); do [ "$(adb shell getprop init.svc.bootanim | tr -d '\r')" = stopped ] && adb shell pm path android >/dev/null 2>&1 && break; sleep 3; done; sleep 15; adb shell input keyevent 82
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell wm size 720x1600; adb shell wm density 280
adb install -r -g "$(ls app/build/outputs/apk/debug/*x86_64*.apk | head -1)"
adb shell appops set $P MANAGE_EXTERNAL_STORAGE allow
adb logcat -c
adb shell am start -n $A -a android.intent.action.MAIN >/dev/null
if [ "$1" = dia ]; then
  sleep 45; t Cerrar 0 4; t "Modo día" 0 4; for i in 1 2 3; do shot 60-dia-$i; sleep 2; done; t Biblioteca 0 4; shot 61-biblioteca; t Cuentas 0 4; shot 62-cuentas; t Explorar 0 4; t Ajustes 0 4; shot 63-ajustes; back 3
  adb shell settings put global animator_duration_scale 10; adb shell am force-stop $P; adb shell am start -n $A -a android.intent.action.MAIN >/dev/null; sleep 30; for i in 01 02 03 04 05 06 07 08 09 10 11 12; do shot 64-aterriza-$i; done; adb shell settings put global animator_duration_scale 1; sleep 8; t Cerrar 0 3; shot 65-dia; t "Modo noche" 0 4; shot 66-noche; t "Modo día" 0 4; shot 67-dia
  adb shell monkey -p $P --throttle 150 --pct-syskeys 0 --pct-appswitch 0 --pct-rotation 0 --pct-flip 0 --pct-majornav 5 -s 4 600 2>&1 | grep -E "injected|CRASH|crash|NOT RESP" | head
  adb logcat -d | grep -E "FATAL EXCEPTION|ANR in|RoverGlass" -A22 | grep -E "AndroidRuntime|ANR in|RoverGlass" | head -40; echo "== FIN"; exit 0
fi
if [ "$1" = fondo ]; then
  sleep 45; t Cerrar 0 4; for i in 1 2 3 4; do shot 50-explorar-$i; sleep 2; done
  compartir "$S/lento1.mp4" 6; t Descargar -1 9; t Descargar -1 6; shot 50b-cola; adb shell settings put global animator_duration_scale 10; adb shell am force-stop $P; adb shell am start -n $A -a android.intent.action.MAIN >/dev/null; for i in 1 2 3 4 5 6 7 8 9 10 11 12; do sleep 1; [ $i -ge 8 ] && shot 50c-aterriza-$i; done; shot 50c-aterriza-a; shot 50c-aterriza-b; adb shell settings put global animator_duration_scale 1; sleep 20; t Cerrar 0 3
  t Cuentas 0 4; shot 51-cuentas; t Explorar 0 4; shot 52-vuelta; t Ajustes 0 4; shot 53-ajustes; t Tema 0 4; adb shell input swipe 360 1300 360 900 400; sleep 2; shot 54-tema; t Nebulosa 0 3; back 2; back 3; shot 55-nebulosa
  t Ajustes 0 4; t Tema 0 4; adb shell input swipe 360 1300 360 900 400; sleep 2; t Lluvia 0 3; back 2; back 4; shot 56-lluvia
  adb shell input keyevent HOME; sleep 3; adb shell am start -n $A -a android.intent.action.MAIN >/dev/null; sleep 12; t Cerrar 0 3; shot 57-regreso; t "Modo día" 0 3; shot 58-dia; t "Modo noche" 0 4; shot 59-noche
  for n in 1 2; do adb shell monkey -p $P --throttle 150 --pct-syskeys 0 --pct-appswitch 0 --pct-rotation 0 --pct-flip 0 --pct-majornav 5 -s $n 600 2>&1 | grep -E "injected|CRASH|crash|NOT RESP" | head; done
  adb logcat -d | grep -E "FATAL EXCEPTION|ANR in|RoverGlass" -A22 | grep -E "AndroidRuntime|ANR in|RoverGlass" | head -40; echo "== FIN"; exit 0
fi
if [ "$1" = paleta ]; then
  sleep 45; t Cerrar 0 3; t Ajustes 0 4; t Tema 0 4; adb shell input swipe 600 992 120 992 250; sleep 3; adb shell input tap 129 992; sleep 4; shot 40-tema; back 2; back 2; shot 41-portada
  adb shell settings put global animator_duration_scale 10; adb shell am force-stop $P; adb shell am start -n $A -a android.intent.action.MAIN >/dev/null
  for i in 01 02 03 04 05 06 07 08 09 10 11 12 13 14 15 16 17 18 19 20 21 22 23 24 25 26; do shot 42-entrada-$i; sleep 1; done; sleep 8; t Cerrar 0 3; shot 43-portada
  adb logcat -d | grep -E "FATAL EXCEPTION" -A22 | head -30; echo "== FIN"; exit 0
fi
if [ "$1" = aguante ]; then
  sleep 40; t Cerrar 0 3
  for n in 1 2 3 4 5 6 7 8 9 10; do
    [ $n = 6 ] && { t "Modo día" 0 3; }
    e=1; [ $((n % 3)) = 0 ] && e=8; adb shell settings put global animator_duration_scale $e
    adb shell am force-stop $P; adb shell am start -n $A -a android.intent.action.MAIN >/dev/null; sleep $((14 + e * 6)); shot 30-vuelta-$n; adb shell input keyevent BACK; sleep 1; adb shell am start -n $A -a android.intent.action.MAIN >/dev/null; sleep 3
  done
  t Cerrar 0 2; adb shell settings put global animator_duration_scale 1
  for n in 1 2 3; do adb shell monkey -p $P --throttle 150 --pct-syskeys 0 --pct-appswitch 0 --pct-rotation 0 --pct-flip 0 --pct-majornav 5 -s $n 700 2>&1 | grep -E "injected|CRASH|crash|NOT RESP" | head; done
  adb shell dumpsys gfxinfo $P | grep -E "Total frames|Janky|percentile" | head -8
  adb logcat -d | grep -E "FATAL EXCEPTION|ANR in|RoverGlass" -A22 | grep -E "AndroidRuntime|ANR in|RoverGlass" | head -40; echo "== FIN"; exit 0
fi
if [ "$1" = interfaz ]; then
  sleep 45; shot 02-inicio; t Cerrar 0 3; adb shell settings put global animator_duration_scale 0; adb shell am force-stop $P; adb shell am start -n $A -a android.intent.action.MAIN >/dev/null; sleep 12; t Cerrar 0 3; shot 03-explorar; compartir "$S/lento1.mp4" 6; shot 04-hoja; t "Más opciones" 0 3; shot 05-hoja-mas; t Descargar -1 9; t Descargar -1 6; shot 06-explorar-cola
  adb shell uiautomator dump /sdcard/v.xml >/dev/null; T=$(adb shell cat /sdcard/v.xml | grep -o 'Ver todas ([0-9]*)' | head -1); t "$T" 0 4; shot 07-descargas; back
  t Biblioteca 0 5; shot 08-biblioteca-vacia; for n in 1 2 3 4; do compartir "$S/rapido$n.mp4" 5; t Descargar -1 9; t Descargar -1 3; done; sleep 40; t Biblioteca 0 8; shot 09-biblioteca
  adb shell input swipe 360 1200 360 700 300; sleep 2; shot 09b-biblioteca-abajo; t "Mostrar más acciones" 0 4; shot 10-detalle; back; t Cuentas 0 5; shot 11-cuentas; t Explorar 0 3; t Ajustes 0 4; shot 12-ajustes; t Tema 0 4; shot 13-tema; back 2; t General 0 4; shot 14-general; back 2; back 2
  t "Modo día" 0 4; shot 15-dia; t Biblioteca 0 4; shot 16-dia-biblioteca; t Cuentas 0 4; shot 17-dia-cuentas
  t Explorar 0 3; adb shell settings put global animator_duration_scale 10; adb shell am force-stop $P; adb shell am start -n $A -a android.intent.action.MAIN >/dev/null; sleep 40; shot 20-intro; sleep 5; shot 21-intro; sleep 20
  adb shell settings put global animator_duration_scale 1; adb shell monkey -p $P --throttle 150 --pct-syskeys 0 --pct-appswitch 0 --pct-rotation 0 --pct-flip 0 --pct-majornav 5 -s 7 700 2>&1 | grep -E "injected|CRASH|crash|NOT RESP" | head
  adb logcat -d | grep -E "FATAL EXCEPTION|ANR in" -A22 | grep -E "AndroidRuntime|ANR in" | head -40; echo "== FIN"; exit 0
fi
sleep 45; shot 02-inicio; t Cerrar 0 3; adb shell settings put global animator_duration_scale 10; adb shell am force-stop $P; adb shell am start -n $A -a android.intent.action.MAIN >/dev/null; for i in 01 02 03 04 05 06 07 08 09 10 11 12 13 14 15 16; do shot 02b-intro-$i; sleep 2; done; sleep 20; adb shell settings put global animator_duration_scale 1; t Cerrar 0 3; shot 03-explorar
[ "$1" = intro ] && { echo "== FIN"; exit 0; }
if [ "$1" = audio ]; then
  sleep 45; t Cerrar 0 4
  for u in "https://www.tiktok.com/@lokunin0089b/video/7725519875988376884" "https://vt.tiktok.com/ZStekNV2q/"; do
    compartir "$u" 8; t Descargar -1 30; adb shell uiautomator dump /sdcard/v.xml >/dev/null; adb shell cat /sdcard/v.xml | grep -o 'text="[^"]*"' | cut -c7-90 | tr '\n' ' ' | cut -c1-900; echo; t Descargar -1 60; shot 70-cola
  done
  adb shell ls -la /sdcard/Download/Rover; adb pull /sdcard/Download/Rover /tmp/bajados >/dev/null
  find /tmp/bajados -type f -name "*.m*" | while read f; do echo "ARCHIVO $(basename "$f")"; python3 tools/prueba/pistas.py "$f"; done
  adb logcat -d | grep -E "RoverQueue|RoverTikTok|FATAL" | cut -c1-260 | head -20; echo "== FIN"; exit 0
fi
if [ "$1" = tiktok ]; then
  echo "== TikTok con cookies guardadas"
  t Cuentas 0 4; t "Usar mis cuentas al descargar" 0 3; t TikTok 0 30; shot 03b-tiktok-web; back 4; back 2; shot 03c-cuentas; t Explorar 0 3
  for u in ZStekNV2q ZSGsEvM5c; do
    compartir "https://vt.tiktok.com/$u/" 6; t Descargar -1 45; t Descargar -1 45; shot 04-$u; adb shell ls -la /sdcard/Download/Rover; cola
  done
  adb shell "run-as $P ls -la cache/cookies.txt cache/rover_cookies"; adb shell "run-as $P cat cache/cookies.txt" | cut -f1,6 | sort -u | head -20
  adb logcat -d | grep -E "RoverQueue|RoverTikTok|FATAL" | cut -c1-260 | head -30; echo "== FIN"; exit 0
fi
echo "== varios enlaces de una vez"; compartir "mira $S/lento1.mp4 y $S/lento2.mp4 $S/lento3.mp4 $S/inestable.mp4 $S/bloqueado.mp4" 6; shot 04-compartir
t Descargar -1 14; shot 06-cola-explorar
adb shell cmd statusbar expand-notifications; sleep 3; shot 07-notificaciones; adb shell cmd statusbar collapse; sleep 2
adb shell uiautomator dump /sdcard/v.xml >/dev/null; T=$(adb shell cat /sdcard/v.xml | grep -o 'Ver todas ([0-9]*)' | head -1); t "$T" 0 4; shot 08-descargas
echo "== pausar y reanudar"; t "Pausar todo" 0 5; shot 09-pausadas; echo "procesos: $(adb shell ps -A | grep -c libpython)"; cola
t "Reanudar todo" 0 12; shot 10-reanudadas
echo "== cerrar a la fuerza a mitad"; adb shell am force-stop $P; sleep 2; cola; adb shell am start -n $A -a android.intent.action.MAIN >/dev/null; sleep 22; python3 tools/prueba/tocar.py Cerrar 0 | cut -c1-40; sleep 2; shot 11-tras-cierre
adb shell uiautomator dump /sdcard/v.xml >/dev/null; T=$(adb shell cat /sdcard/v.xml | grep -o 'Ver todas ([0-9]*)' | head -1); t "$T" 0 4; t "Reanudar todo" 0 90; shot 12-casi
adb shell input swipe 360 1200 360 500 300; sleep 60; shot 13-final; adb shell ls -la /sdcard/Download/Rover /sdcard/Download/Rover/tmp; cola
back; t Biblioteca 0 8; shot 14-biblioteca; t Cuentas 0 5; shot 15-cuentas; t Explorar 0 4
echo "== enlace de TikTok"; compartir "https://vt.tiktok.com/ZSGsEvM5c/" 5; t Descargar -1 60; shot 16-tiktok-formatos; t Descargar -1 40; shot 16-tiktok; cola
adb shell ls -la /sdcard/Download/Rover
echo "== día y ajustes"; t "Modo día" 0 4; shot 17-dia; adb shell input swipe 360 1200 360 500 300; sleep 2; shot 18-dia-abajo
echo "== bóveda"; t Biblioteca 0 4; t "Bóveda" 0 5; shot 19-boveda; back
echo "== toques al azar"; adb shell settings put system accelerometer_rotation 0
adb shell monkey -p $P --throttle 150 --pct-syskeys 0 --pct-appswitch 0 --pct-rotation 0 --pct-flip 0 --pct-majornav 5 -s 7 1500 2>&1 | grep -E "injected|CRASH|crash|NOT RESP" | head
adb logcat -d > salida/logcat.txt; grep -E "FATAL EXCEPTION|ANR in|Fatal signal" -A22 salida/logcat.txt | grep -E "AndroidRuntime|ANR in|Fatal signal|DEBUG" > salida/fallos.txt
echo "== FALLOS"; head -60 salida/fallos.txt; echo "== AVISOS"; grep -E "RoverQueue|RoverTikTok|RoverWebTikTok|DownloadService" salida/logcat.txt | cut -c1-260 | head -40; echo "== SERVIDOR"; tail -40 salida/servidor.txt; echo "== FIN"
exit 0
