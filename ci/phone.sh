#!/bin/bash
# Puts Shade into the system of an Android 17 emulator and uses it. Never runs on a real phone.
# SPDX-License-Identifier: Apache-2.0
set -u
APK="$1"; RELEASE="${2:-}"; OUT=screens; mkdir -p "$OUT"; exec > >(tee "$OUT/log.txt") 2>&1
K=com.goreecloud.shade; BAD=0
export ANDROID_AVD_HOME="$PWD/avd"; mkdir -p "$ANDROID_AVD_HOME"
S="$ANDROID_HOME/cmdline-tools/latest/bin"; I="system-images;android-37.0;default;x86_64"
yes | "$S/sdkmanager" --licenses >/dev/null 2>&1
"$S/sdkmanager" "$I" emulator platform-tools >/dev/null || exit 1
echo no | "$S/avdmanager" create avd -n t -k "$I" -d pixel_6 || exit 1
A=("$ANDROID_HOME/platform-tools/adb" -s emulator-5554)
"$ANDROID_HOME/emulator/emulator" -avd t -port 5554 -no-window -no-audio -no-boot-anim -no-snapshot -writable-system -gpu swiftshader_indirect -memory 4096 > "$OUT/emulator.txt" 2>&1 &
sh() { timeout 60 "${A[@]}" shell "$@" </dev/null; }
up() {
  timeout 240 "${A[@]}" wait-for-device || { echo "the emulator did not start"; exit 1; }
  for _ in $(seq 1 100); do [ "$(sh getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done
  timeout 30 "${A[@]}" root; sleep 4; timeout 60 "${A[@]}" wait-for-device || exit 1; sleep "$1"
}
up 30
[ "$(sh getprop ro.kernel.qemu | tr -d '\r')$(sh getprop ro.boot.qemu | tr -d '\r')" ] || { echo "this is not an emulator"; exit 1; }
timeout 60 "${A[@]}" remount; timeout 30 "${A[@]}" reboot; sleep 25; up 5; timeout 60 "${A[@]}" remount
sh "mkdir -p /product/priv-app/Shade /product/etc/permissions"
timeout 60 "${A[@]}" push "$APK" /product/priv-app/Shade/Shade.apk
timeout 60 "${A[@]}" push "system/privapp-permissions-$K.xml" "/product/etc/permissions/privapp-permissions-$K.xml"
sh "chmod 755 /product/priv-app/Shade; chmod 644 /product/priv-app/Shade/Shade.apk /product/etc/permissions/privapp-permissions-$K.xml"
timeout 30 "${A[@]}" reboot; sleep 25; up 45
ok() { if [ "$2" = "$3" ]; then echo "PASS $1"; else echo "FAIL $1: $2, expected $3"; BAD=$((BAD + 1)); fi; }
cap() { sleep "${2:-1.5}"; timeout 60 "${A[@]}" exec-out screencap -p > "$OUT/$1.png"; }
windows() { sh "dumpsys window windows" | grep -cE 'Window #[0-9]+.* Shade}' ; }
android_off() { sh dumpsys statusbar | grep -c "pkg=$K" ; }
pull() { sh input swipe 540 12 540 1100 350; }
alive() { sh pidof $K | tr -d '\r'; }
sh 'wm size 1080x2400; wm density 450; svc power stayon true; input keyevent WAKEUP; wm dismiss-keyguard; settings put global hide_error_dialogs 1; settings put system screen_brightness 120; settings put secure show_ime_with_hard_keyboard 1'
sh pm path $K | grep -q /product/priv-app/ || { echo "Shade is not part of the system"; exit 1; }
missing=$(sh dumpsys package $K | sed -n '/install permissions:/,/User 0/p' | grep -c 'granted=false'); ok "every system permission is given" "$missing" 0
sh "pm grant $K android.permission.BLUETOOTH_CONNECT; pm grant $K android.permission.POST_NOTIFICATIONS; appops set $K WRITE_SETTINGS allow"
sh "settings put secure enabled_accessibility_services $K/$K.ShadeService; settings put secure accessibility_enabled 1"; sleep 12
ok "Android's own shade is switched off" "$([ "$(android_off)" -gt 0 ] && echo yes)" yes
hidden() { sh dumpsys statusbar | grep "pkg=$K" | grep -oE 'what1=0x[0-9A-Fa-f]+' | head -1 | tr 'A-F' 'a-f' | sed 's/=0x0*/=0x/; s/^what1=0x$//'; }
ok "and Android's own bar too" "$(hidden)" what1=0x4930000
pull; cap 01-no-access 3; sh input keyevent BACK; sleep 1
sh "cmd notification allow_listener $K/$K.NotificationReader"; sleep 3
pull; cap 02-empty 3; ok "one pull opens the shade" "$(windows)" 1
sh input keyevent BACK; sleep 2; ok "the back gesture closes it" "$(windows)" 0
sh "am broadcast -n $K/.Samples" >/dev/null; sh "su shell cmd notification post -S bigtext -t 'Made-up shop' a 'Your order is on its way and arrives tomorrow.'" >/dev/null; sleep 4
echo "Android's own list:"; sh dumpsys notification | grep -oE 'NotificationRecord\(0x[0-9a-f]+: pkg=[^ ]+|importance=[0-9]' | grep -A1 pkg= | grep -v -- -- | paste - - | sort | uniq | head -20
pull; cap 03-notifications 3
sh input swipe 540 1500 540 700 300; cap 04-further-down
sh input keyevent BACK; sleep 1; sh "cmd uimode night yes" >/dev/null; sleep 3; pull; cap 05-night 3
sh input keyevent BACK; sleep 1; sh "cmd uimode night no" >/dev/null; sleep 3; pull; sleep 2
sh input tap 420 960; cap 06-later 2; sh input keyevent BACK; sleep 1
# The message of Robin
sh input tap 360 1284; cap 07-reply 3; sh input tap 400 2215; sleep 2; sh input text "Apple%spie"; cap 08-typed 2
for _ in 1 2 3; do [ "$(windows)" = 0 ] && break; sh input keyevent BACK; sleep 2; done; pull; sleep 2
said() { timeout 60 "${A[@]}" logcat -d -s ShadeTest | grep -c "$1"; }
sh input tap 831 1498; sleep 2; ok "pause stops the music" "$(said 'music paused')" 1
sh input tap 360 1284; sleep 3; sh input tap 134 2096; sleep 3; ok "the app receives the answer" "$(said 'answer received: Yes')" 1; cap 08-answered
sh input tap 540 2020; cap 09-buttons 2
wifi() { sh settings get global wifi_on | tr -d '\r'; }; dark() { sh cmd uimode night | tr -d '\r' | sed 's/.*: //'; }
sh input tap 789 506; sleep 5; ok "the Wi-Fi button switches it off" "$(wifi)" 0; cap 09-wifi-off; sh input tap 789 506; sleep 6; ok "and on again" "$([ "$(wifi)" != 0 ] && echo yes)" yes
sh input tap 661 1184; sleep 4; ok "the dark button works" "$(dark)" yes; cap 09-dark; sh input tap 661 1184; sleep 4; ok "and back" "$(dark)" no
sh input keyevent BACK; sleep 1; sh input keyevent BACK; sleep 2
sh "input keyevent HOME"; ok "it is closed at home" "$(windows)" 0
sh "settings put system font_scale 2.0"; sleep 4; pull; cap 10-large-letters 3; sh input tap 540 2020; cap 11-large-buttons 2; sh input keyevent HOME; sleep 2; sh "settings put system font_scale 1.0"; sleep 3
# ---- The status bar ----
page() { sh am start -n "$K/.SamplePage" --activity-clear-task --es kind "$1" >/dev/null; sleep 4; }
live() { sh "am broadcast -n $K/.Samples --es live $1" >/dev/null; sleep 2; }
light() { sh settings get system screen_brightness | tr -d '\r'; }
top() { timeout 60 "${A[@]}" exec-out screencap -p > "$OUT/$1.png"; python3 - "$OUT/$1.png" <<'P'
import struct, sys, zlib
d = open(sys.argv[1], "rb").read(); w, h = struct.unpack(">II", d[16:24]); i, z = 8, b""
while i < len(d):
    n = struct.unpack(">I", d[i:i+4])[0]; z += d[i+8:i+8+n] if d[i+4:i+8] == b"IDAT" else b""; i += n + 12
r = zlib.decompress(z); s = w * 4 + 1; b = bytearray(s - 1); sums = []
for y in range(110):
    f, q = r[y*s], bytearray(r[y*s+1:(y+1)*s])
    for x in range(s - 1):
        a = q[x-4] if x > 3 else 0; u = b[x]; c = b[x-4] if x > 3 else 0
        if f == 4: p = a + u - c; e = min((abs(p-a), 0, a), (abs(p-u), 1, u), (abs(p-c), 2, c))[2]
        else: e = (0, a, u, (a + u) // 2)[f]
        q[x] = (q[x] + e) & 255
    b = q; sums += [sum(q[x*4:x*4+3]) // 3 for x in range(0, w)]
print("dark letters" if min(sums) < 60 and max(sums) > 220 and sorted(sums)[len(sums)//2] > 200 else "light letters" if max(sums) > 220 and sorted(sums)[len(sums)//2] < 60 else "nothing")
P
}
cap 19-hole-in-the-middle 1; live call; cap 19-call-beside-the-hole 1; live none
sh "cmd overlay enable-exclusive --category com.android.internal.display.cutout.emulation.corner"; sleep 6
page light; ok "dark letters on a light page" "$(top 20-light)" "dark letters"
page dark; ok "light letters on a dark page" "$(top 21-dark)" "light letters"
page full; ok "the bar is away when an app fills the screen" "$(top 22-full)" nothing
pull; sleep 2; ok "the shade still opens there" "$(windows)" 1; sh input keyevent BACK; sleep 2
page dark; for l in call trouble timer; do live $l; cap 23-$l 1; done; live none; live music; cap 24-music 1
sh "am broadcast -n $K/.Samples --ez clear true" >/dev/null; sleep 3
sh "dumpsys battery set status 2; dumpsys battery set level 72"; sleep 4; cap 25-charging 1; page light
sh "dumpsys battery unplug; dumpsys battery set status 3; dumpsys battery set level 18"; sleep 4; cap 26-low 1; sh dumpsys battery reset
sh "cmd notification set_dnd priority"; sleep 3; cap 27-quiet 1; sh "cmd notification set_dnd all"; sleep 1
was=$(light); sh input swipe 420 40 900 44 500; sleep 1; ok "a slide makes the screen brighter" "$([ "$(light)" -gt "$was" ] && echo yes)" yes; ok "and does not open the shade" "$(windows)" 0
sh "input swipe 420 40 900 44 3000 & sleep 2; screencap -p /data/local/tmp/s.png; wait"; timeout 30 "${A[@]}" pull /data/local/tmp/s.png "$OUT/28-slide.png" >/dev/null
sh "settings put system screen_brightness 120; svc power stayon false; input tap 700 40 & sleep 0.15; input tap 700 40"; sleep 3
ok "two taps lock the phone" "$(sh dumpsys power | grep -m1 -oE 'mWakefulness=[A-Za-z]+' | tr -d '\r' | grep -cE 'Asleep|Dozing')" 1
# ---- The lock page ----
paged() { sh "dumpsys window windows" | grep -cE 'Window #[0-9]+.* Shade lock page}'; }
shut() { sh dumpsys trust | grep -m1 -oE 'deviceLocked=[0-9]' | tr -d '\r'; }
lock() { sh "svc power stayon false; input keyevent WAKEUP; sleep 1; input keyevent SLEEP"; sleep 6; }
sh "locksettings set-pin 1234"; sh "am broadcast -n $K/.Samples" >/dev/null; sleep 2; lock
ok "the page waits before the screen is on" "$(paged)" 1
# Android switches a locked screen off after ten seconds, so it has to stay on for the test.
wake() { sh "svc power stayon true; input keyevent WAKEUP"; sleep 3; }
wake; cap 29-lock-page 1; ok "the lock page is there" "$(paged)" 1; ok "Android's bar is behind it" "$(hidden)" ""
sh "cmd uimode night yes" >/dev/null; cap 29-lock-night 4; sh "cmd uimode night no" >/dev/null; sleep 2
sh "am start -n $K/.SamplePage --activity-clear-task --es kind over-lock" >/dev/null; sleep 3; ok "a call may lie in front of it" "$(paged)" 0; cap 29-over-lock; sh input keyevent BACK; sleep 4; ok "then the page is back" "$(paged)" 1
sh "settings put global power_button_long_press 1; input keyevent --longpress POWER"; sleep 3; cap 29-power-menu; ok "the power menu may too" "$(paged)" 0; sh input keyevent BACK; sleep 4; ok "and the page comes back again" "$(paged)" 1
sh input swipe 540 1900 540 1000 250; sleep 4; cap 29-pin; echo "Normal swipe proof:"; sh logcat -d -s ShadeLockProof:I | tail -80; ok "a swipe up asks for the PIN" "$(paged)" 0; ok "the PIN page is there" "$(sh dumpsys window policy | grep -cE "^ +occluded=true")" 1; ok "and opens nothing" "$(shut)" deviceLocked=1
sh "input text 9999; input keyevent ENTER"; sleep 3; ok "a wrong PIN stays out" "$(shut)" deviceLocked=1
sh input keyevent BACK; sleep 1; sh input keyevent BACK; sleep 4; cap 29-again; ok "back leads to the page" "$(paged)" 1
sh "settings put system font_scale 2.0"; sleep 4; cap 29-large-letters 2; sh input swipe 540 1700 540 500 250; sleep 1; sh input swipe 540 1700 540 500 250; sleep 4; echo "Large-text swipe proof:"; sh logcat -d -s ShadeLockProof:I | tail -80; ok "a swipe up works with large letters too" "$(paged)" 0; ok "large letters still show Android’s PIN page" "$(sh dumpsys window policy | grep -cE "^ +occluded=true")" 1; ok "large letters do not unlock the phone" "$(shut)" deviceLocked=1; sh input keyevent BACK; sh "settings put system font_scale 1.0"; sleep 5
sh input tap 160 2210; sleep 3; echo "flashlight and corner: $(paged)"; sh input tap 920 2210; sleep 6; cap 29-camera; ok "the camera opens in front" "$(paged)" 0; ok "without unlocking" "$(shut)" deviceLocked=1
sh input keyevent HOME; sleep 1; lock; wake
sh input swipe 540 1900 540 1000 250; sleep 4; sh "input text 1234; input keyevent ENTER"; sleep 5; ok "the right PIN opens" "$(shut)" deviceLocked=0; ok "the page is away" "$(paged)" 0; ok "after unlocking the bar is back" "$(hidden)" what1=0x4930000
# A finger, when this emulator can learn one. The page must not keep Android from listening.
sh "am start -a android.settings.FINGERPRINT_ENROLL" >/dev/null; sleep 5; sh "input text 1234; input keyevent ENTER"; sleep 4
for _ in $(seq 1 14); do
  sh "uiautomator dump /data/local/tmp/u.xml" >/dev/null; at=$(sh cat /data/local/tmp/u.xml | tr '>' '\n' | grep -iE 'text="(I agree|Agree|More|Next|Start|Continue|Done)"' | head -1 | grep -oE 'bounds="[^"]*"' | grep -oE '[0-9]+' | tr '\n' ' ')
  if [ -n "$at" ]; then set -- $at; sh input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 2; fi
  for _ in 1 2 3; do timeout 10 "${A[@]}" emu finger touch 1 >/dev/null 2>&1; sleep 1; timeout 10 "${A[@]}" emu finger remove >/dev/null 2>&1; sleep 1; done
done
cap 29-finger-learned; fingers=$(sh dumpsys fingerprint | grep -oE '"count":[0-9]+' | head -1 | tr -dc 0-9); echo "fingers learned: ${fingers:-none}"
sh "settings put secure enabled_accessibility_services $K/$K.ShadeService"; sh input keyevent HOME; sleep 3
if [ "${fingers:-0}" -gt 0 ]; then
  lock; wake; ok "the page is there for the finger" "$(paged)" 1; echo "listening: $(sh dumpsys fingerprint | grep -i 'current operation' | head -1)"
  timeout 10 "${A[@]}" emu finger touch 1 >/dev/null; sleep 4; timeout 10 "${A[@]}" emu finger remove >/dev/null; ok "a finger opens the phone" "$(shut)" deviceLocked=0; ok "and the page goes" "$(paged)" 0
  sh "wm dismiss-keyguard"; sleep 2; sh "input text 1234; input keyevent ENTER"; sleep 3
fi
sh "locksettings clear --old 1234; svc power stayon true; am broadcast -n $K/.Samples --ez clear true" >/dev/null; sleep 2
sh input keyevent HOME; cap 30-home 3
sh "cmd overlay disable com.android.internal.display.cutout.emulation.corner"; sleep 4
before=$(alive); sh kill -9 "$before"; sleep 15; after=$(alive)
ok "after a crash it starts again" "$([ -n "$after" ] && [ "$after" != "$before" ] && echo yes)" yes; pull; sleep 3; ok "and opens again" "$(windows)" 1; sh input keyevent BACK; sleep 1
sh "settings put secure enabled_accessibility_services ''"; sleep 5
ok "switched off, Android's shade is back" "$(android_off)" 0; cap 31-android-bar 2; sh cmd statusbar expand-notifications; cap 12-switched-off 3
if [ -n "$RELEASE" ]; then
  # The small release version, signed with a key that is thrown away. Code that was left out by mistake shows here.
  B="$ANDROID_HOME/build-tools/36.0.0"; T=$(mktemp -d)
  keytool -genkeypair -keystore "$T/k.p12" -storetype PKCS12 -storepass throwaway -alias k -keyalg RSA -keysize 2048 -dname CN=Throwaway -validity 2 2>/dev/null
  "$B/apksigner" sign --ks "$T/k.p12" --ks-pass pass:throwaway --out "$T/release.apk" "$RELEASE" || BAD=$((BAD + 1))
  # After a restart the system is read-only again.
  timeout 30 "${A[@]}" root; sleep 3; timeout 60 "${A[@]}" remount
  timeout 60 "${A[@]}" push "$T/release.apk" /product/priv-app/Shade/Shade.apk; rm -rf "$T"
  sh "chmod 644 /product/priv-app/Shade/Shade.apk; touch -d @2055000000 /product/priv-app/Shade; rm -rf /data/system/package_cache"
  timeout 30 "${A[@]}" reboot; sleep 25; up 45
  echo "permission lists are enforced: $(sh getprop ro.control_privapp_permissions)"
  sh "input keyevent WAKEUP; wm dismiss-keyguard; settings put global hide_error_dialogs 1"
  ok "the release version is installed" "$(sh dumpsys package $K | grep -c DEBUGGABLE)" 0
  ok "with every system permission" "$(sh dumpsys package $K | sed -n '/install permissions:/,/User 0/p' | grep -c 'granted=false')" 0
  sh "settings put secure enabled_accessibility_services $K/$K.ShadeService; settings put secure accessibility_enabled 1; cmd notification allow_listener $K/$K.NotificationReader"; sleep 12
  sh "su shell cmd notification post -S bigtext -t 'Made-up shop' b 'Your order is on its way.'" >/dev/null; sleep 3
  pull; ok "the release version opens" "$(sleep 3; windows)" 1; cap 13-release 1; sh input tap 540 2020; cap 14-release-buttons 2; sh input keyevent BACK; sleep 1; sh input keyevent BACK; sleep 2; ok "and closes" "$(windows)" 0
fi
timeout 60 "${A[@]}" logcat -d | grep -iE 'hiddenapi.*InputMethodManager' | head -3 | cut -c1-200
timeout 60 "${A[@]}" logcat -d -s Shade ShadeTest AndroidRuntime | tail -60 | cut -c1-220
ok "no crash of its own" "$(timeout 60 "${A[@]}" logcat -d -b crash | grep -c "Process: $K")" 0
timeout 60 "${A[@]}" logcat -d -b events | grep am_anr | cut -c1-140
timeout 20 "${A[@]}" emu kill; rm -rf avd
echo "problems: $BAD"; [ "$BAD" = 0 ]
