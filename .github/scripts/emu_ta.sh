#!/usr/bin/env bash
# Prueba el Prius (diseño Tesla + Apple, opción A) en el emulador. Uso: emu_ta.sh <ancho>x<alto>
# Capturas: día, noche, noche manejando (rines), Sport parado y manejando (carretera + rines), menú de apps y Ajustes.
# El tema se pone escribiendo las preferencias de la app (adb root), sin tocar nada de la pantalla.
set +e
size="$1"; W=${size%x*}; H=${size#*x}
pkg=${PKG:-com.juandiego.priuslauncher}
act=com.juandiego.priuslauncher.v4.V4Activity
adb root; sleep 3; adb wait-for-device
adb shell wm density 160
sleep 3
adb shell wm size; adb shell getprop ro.build.version.sdk
apk=$(ls app/build/outputs/apk/${FLAVOR:-prius}/release/*.apk | head -1)
echo "===== $size: $apk"
adb install -r -g "$apk"
adb shell cmd notification allow_listener $pkg/com.juandiego.priuslauncher.MediaListenerService
adb logcat -c
shot() { adb exec-out screencap -p > "shot_$1.png"; echo "===== $size: SHOT $1 BEGIN"; base64 -w 3000 "shot_$1.png" | sed "s/^/B64:/"; echo "===== $size: SHOT $1 END"; }
park() { for i in 1 2 3; do adb emu geo fix -117.8265 33.6846 20 8 0; sleep 1; done; }
drive() {  # hacia el noreste, ~29 m/s (unas 65 mph)
  for i in $(seq 0 11); do
    lat=$(awk "BEGIN{printf \"%.6f\", 33.6846 + $i*0.00020}"); lon=$(awk "BEGIN{printf \"%.6f\", -117.8265 + $i*0.00020}")
    adb emu geo fix $lon $lat 20 8 56; sleep 1
  done
}
theme() {  # $1 = light | dark | sport · $2 = luces off | always
  adb shell am force-stop $pkg; sleep 1
  uid=$(adb shell stat -c %u /data/data/$pkg | tr -d '\r')
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="theme">'"$1"'</string><string name="lights">'"$2"'</string></map>' > v4.xml
  adb push v4.xml /data/local/tmp/v4.xml >/dev/null
  adb shell "mkdir -p /data/data/$pkg/shared_prefs && cp /data/local/tmp/v4.xml /data/data/$pkg/shared_prefs/v4.xml && chown -R $uid:$uid /data/data/$pkg/shared_prefs && chmod 660 /data/data/$pkg/shared_prefs/v4.xml && restorecon -R /data/data/$pkg/shared_prefs"
  echo "DIAG theme=$1 uid=[$uid] $(adb shell ls -lZ /data/data/$pkg/shared_prefs/ | tr -d '\r' | tr '\n' ' ') dir: $(adb shell ls -dZ /data/data/$pkg | tr -d '\r')"
  adb shell cat /data/data/$pkg/shared_prefs/v4.xml | tr -d '\r' | sed "s/^/DIAG xml: /"
  adb shell am start -n "$pkg/$act"; sleep 4
  park; sleep 8
}
adb shell am start -n "$pkg/$act"
park; sleep 12
echo "===== $size: proceso"; adb shell pidof "$pkg" || echo "PROCESO MUERTO"
adb shell dumpsys package $pkg | grep -m2 -i "userId\|dataDir" | sed "s/^/DIAG pkg: /"
theme light off;    shot dia
theme dark always;  shot noche
drive;              shot noche_manejando
s=$(awk "BEGIN{print $H/600}"); dw=$(awk "BEGIN{print $W/$s}")
P() { awk "BEGIN{printf \"%d %d\", ($1)*$s, ($2)*$s}"; }
park; sleep 3
adb shell input tap $(P 39 39); sleep 3; shot menu_apps
adb shell input tap $(P 39 39); sleep 2
adb shell input tap $(P "10+($dw-20-125)+16" 39); sleep 3; shot ajustes
# Ecualizador: abrir, elegir Premium (lo prende), guardar y ver la fila en Ajustes
EQX="($dw-820)/2"
adb shell input tap $(P "$EQX+612" 342); sleep 3; shot ecualizador_apagado
adb shell input tap $(P "$EQX+218" 110); sleep 3; shot ecualizador
adb shell input tap $(P "$EQX+706" 533); sleep 3; shot ajustes_eq
echo "===== $size: EQ log"; adb logcat -d -v brief -s CarGO-EQ | tail -n 25
adb shell input keyevent 4; sleep 2
theme sport always; shot sport
drive;              shot sport_manejando
echo "===== $size: proceso final"; adb shell pidof "$pkg" || echo "PROCESO MUERTO"
echo "===== $size: logcat (errores)"
adb logcat -d -v brief AndroidRuntime:E '*:S' | tail -n 80
echo "===== $size: APK_SHA256 $(sha256sum "$apk" | cut -d' ' -f1)"
echo "===== $size: APK_BEGIN"; base64 -w 3000 "$apk" | sed "s/^/APK:/"; echo "===== $size: APK_END"
exit 0
