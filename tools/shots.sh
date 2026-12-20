#!/usr/bin/env bash
# Screenshots of every screen of the debug app on a running emulator. Usage: tools/shots.sh <out dir> [variant...]
# Variants: light dark indo large narrow setup   (seed the data first: node tools/seed.mjs)
export MSYS_NO_PATHCONV=1
ADB=${ADB:-adb}; out=$1; shift; mkdir -p "$out"; APP=id.trackit; L=$APP/$APP.capture.TransactionListenerService
sh() { "$ADB" shell "$@"; }
shot() { sleep "${2:-1}"; "$ADB" exec-out screencap -p > "$out/$1.png"; }
# Taps the centre of the first element whose text or description matches.
tap() {
  local b; b=$(sh "uiautomator dump /sdcard/u.xml >/dev/null 2>&1; cat /sdcard/u.xml" | tr '>' '\n' | grep -E "(text|content-desc)=\"($1)\"" | head -1 | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]')
  [ -z "$b" ] && { echo "not found: $1"; return 1; }
  local n=($(echo "$b" | tr -c '0-9' ' ')); sh input tap $(((n[0] + n[2]) / 2)) $(((n[1] + n[3]) / 2))
}
open() { sh am force-stop $APP; sh am start -W -n $APP/.ui.MainActivity >/dev/null; }
reset() { sh cmd uimode night no >/dev/null; sh settings put system font_scale 1.0; sh wm size reset; sh wm density reset; sh cmd locale set-app-locales $APP --locales en-US; }
tour() {
  open; shot "$1-1-transactions" 2.5
  sh input swipe 540 1700 540 700 250; shot "$1-2-list" 1.2
  tap 'Review|Tinjau' && shot "$1-3-review"; tap '.*Rp50\.000 tercatat.*' && shot "$1-4-review-edit" 1.5 && sh input keyevent BACK
  tap 'Settings|Setelan' && shot "$1-5-settings"
  tap 'Transactions|Transaksi' && sleep 1; tap 'Kopi Kenangan|Indomaret|Sate Senayan' && shot "$1-6-edit" 1.5
}
sh cmd notification allow_listener $L; sh settings put secure show_ime_with_hard_keyboard 0
for v in "$@"; do
  reset
  case $v in
    light) ;;
    dark) sh cmd uimode night yes >/dev/null ;;
    indo) sh cmd locale set-app-locales $APP --locales id-ID ;;
    large) sh settings put system font_scale 2.0 ;;
    narrow) sh wm size 720x1440; sh wm density 360 ;;
    setup) sh cmd notification disallow_listener $L; open; shot setup-light 2; sh cmd uimode night yes >/dev/null; open; shot setup-dark 2; sh cmd notification allow_listener $L; continue ;;
  esac
  tour "$v"
done
reset; ls "$out"
