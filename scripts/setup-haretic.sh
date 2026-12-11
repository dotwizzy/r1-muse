#!/usr/bin/env bash
# Prepares haretic (LineageOS 24 for the Rabbit R1) for this app: the side button and the scroll wheel.
# Run scripts/install.sh first. Safe to run again. It never reboots: the key map needs one reboot, done by the owner.
#
#   scripts/setup-haretic.sh            set everything up
#   scripts/setup-haretic.sh --remove   give the side button and the wheel back to haretic
#
# The key map needs Settings > System > Developer options > Rooted debugging, on for this script only.
#
# haretic has a key map of its own for the side button, and Android prefers a map in /vendor to one of the same name
# in /data/system/devices. So the map here has another name, and an .idc file, which haretic does not have for these
# devices, points to it.
set -euo pipefail
PKG=dev.cameronpak.muser1
ADB=${ADB:-adb}
DIR=/data/system/devices
HERE=$(cd "$(dirname "$0")/.." && pwd)
KEYPADS="mt6779-keypad mtk-pmic-keys"
say() { printf '\n== %s\n' "$*"; }
die() { printf '\nSTOP: %s\n' "$*" >&2; exit 1; }
sh() { "$ADB" shell "$@" </dev/null | tr -d '\r'; }

command -v "$ADB" >/dev/null || die "adb not found. Install Android platform-tools."
[ "$("$ADB" get-state 2>/dev/null)" = device ] || die "Expected exactly one authorised device. Set ANDROID_SERIAL if there are more."
case "$(sh getprop ro.system.build.fingerprint)" in
  haretic/*) ;;
  *) die "This is not haretic. On the LineageOS GSI follow docs/setup.md, step 4." ;;
esac

# One entry of a "package=value,package=value" list in LineageOS's own settings; the other apps' entries stay.
wheel_setting() {
  local name=$1 value=${2:-} old new
  old=$(sh "content query --uri content://lineagesettings/secure --projection value --where \"name='$name'\"" | sed -n 's/^Row: 0 value=//p')
  [ "$old" = NULL ] && old=
  new=$(printf '%s' "$old" | tr ',' '\n' | grep -v "^$PKG=" | grep . | paste -sd, - || true)
  [ -n "$value" ] && new="${new:+$new,}$PKG=$value"
  # "content" splits a binding at its colons; one in the value needs a backslash.
  sh "content insert --uri content://lineagesettings/secure --bind name:s:$name --bind 'value:s:${new//:/\\:}'"
  echo "$name: ${new:-(empty)}"
}

root() {
  local out
  [ "$(sh id -u)" = 0 ] && return
  out=$("$ADB" root 2>&1) || true
  sleep 3; timeout 60 "$ADB" wait-for-device || die "The R1 did not come back over USB."
  [ "$(sh id -u)" = 0 ] || die "No root over USB: ${out:-no answer}. Turn on Settings > System > Developer options > Rooted debugging."
}

if [ "${1:-}" = --remove ]; then
  root
  for k in $KEYPADS; do sh "rm -f $DIR/idc/$k.idc"; done
  sh "rm -f $DIR/keylayout/r1-muse-side.kl $DIR/keylayout/r1-muse-none.kl"
  wheel_setting wheel_app_modes; wheel_setting wheel_app_tuning
  "$ADB" unroot >/dev/null 2>&1 || true
  say "Removed. Turn Rooted debugging off and restart the R1."
  exit 0
fi
[ $# = 0 ] || die "Unknown option $1."

say "Scroll wheel"
# app: the wheel sends D-pad steps, which this app scrolls with. guard:0: keep the steps made while the side button
# is held, which this app uses for the volume.
wheel_setting wheel_app_modes app
wheel_setting wheel_app_tuning guard:0

say "Side button"
root
seen=$(mktemp); trap 'rm -f "$seen"' EXIT
echo "Press the side button once, briefly, in the next minute."
names=$(sh 'getevent -pl' | awk '/add device/{dev=$4} /name:/{gsub(/.*name: *"|"$/,""); print dev, $0}')
# -tt: without a terminal getevent holds its lines back.
"$ADB" shell -tt 'timeout 60 getevent -l' </dev/null 2>/dev/null > "$seen" &
watcher=$!
while kill -0 "$watcher" 2>/dev/null && ! grep -qE 'KEY_POWER +UP' "$seen"; do sleep 0.3; done
sleep 1; kill "$watcher" 2>/dev/null || true; wait "$watcher" 2>/dev/null || true
source=
for k in $KEYPADS; do
  dev=$(printf '%s\n' "$names" | awk -v k="$k" '$2==k{print $1}')
  # getevent prints KEY_POWER presses as "/dev/input/eventN: EV_KEY KEY_POWER DOWN".
  if [ -n "$dev" ] && grep -E "^$dev: +EV_KEY +KEY_POWER +DOWN" "$seen" >/dev/null; then
    echo "The press came from $k."
    [ -n "$source" ] || source=$k
  fi
done
[ -n "$source" ] || die "No press was seen; nothing was changed for the side button. Run this again and press it."

sh "mkdir -p $DIR/idc $DIR/keylayout"
for f in side none; do "$ADB" push "$HERE/hardware/haretic/r1-muse-$f.kl" "$DIR/keylayout/r1-muse-$f.kl" >/dev/null 2>&1; done
for k in $KEYPADS; do
  if [ "$k" = "$source" ]; then sh "echo 'keyboard.layout = r1-muse-side' > $DIR/idc/$k.idc"
  # A device that reports the same press too would make every press a double one.
  elif grep -E "^$(printf '%s\n' "$names" | awk -v k="$k" '$2==k{print $1}'): +EV_KEY +KEY_POWER +DOWN" "$seen" >/dev/null; then
    sh "echo 'keyboard.layout = r1-muse-none' > $DIR/idc/$k.idc"
  else sh "rm -f $DIR/idc/$k.idc"; fi
done
sh "chown -R system:system $DIR; find $DIR -type d -exec chmod 755 {} +; find $DIR -type f -exec chmod 644 {} +; restorecon -RF $DIR >/dev/null 2>&1"
"$ADB" unroot >/dev/null 2>&1 || true

say "Done. Turn Rooted debugging off, restart the R1, then check with:"
echo "  adb shell dumpsys input | grep r1-muse-side"
