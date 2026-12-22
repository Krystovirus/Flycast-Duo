#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-2.0-or-later
set -euo pipefail
bt="$ANDROID_HOME/build-tools/36.0.0"
jar="$ANDROID_HOME/platforms/android-36/android.jar"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$PATH"
# This disposable smoke-test runner needs no preinstalled NDKs.
for d in "$ANDROID_HOME"/ndk/*; do
  [[ -d "$d" ]] || continue
  sdkmanager --uninstall "ndk;${d##*/}" >/dev/null || true
done
df -h "$HOME"
sdkmanager 'platforms;android-36' 'build-tools;36.0.0' 'emulator' >install.log || { tail -c 900 install.log; exit 1; }
for image in 36:google_apis_playstore 36:google_apis 36.1:google_apis_playstore 36.1:google_apis; do
  api=${image%%:*}; provider=${image#*:}
  sys="system-images;android-$api;$provider;x86_64"
  sdkmanager "$sys" >install.log || { tail -c 450 install.log; continue; }
  props="$ANDROID_HOME/system-images/android-$api/$provider/x86_64/build.prop"
  [[ -f "$props" ]] || continue
  grep -E 'ro.system.product.cpu.abilist=|native.bridge=' "$props" || true
  if grep -Eq '^ro.(system.)?product.cpu.abilist(64)?=.*arm64-v8a' "$props"; then break; fi
  sdkmanager --uninstall "$sys" >/dev/null
done
grep -Eq '^ro.(system.)?product.cpu.abilist(64)?=.*arm64-v8a' "$props"
mkdir test-classes dex
javac -encoding UTF-8 --release 8 -cp "$jar" -d test-classes tests/Probe.java
"$bt/d8" --min-api 26 --lib "$jar" --output dex $(find test-classes -name '*.class')
"$bt/aapt2" link -I "$jar" -o tests/qa.apk --manifest tests/AndroidManifest.xml
zip -j tests/qa.apk dex/classes.dex
"$bt/zipalign" -f 4 tests/qa.apk harness.apk
# Disposable debug signature shared by the test and app. Never publish these files.
keytool -genkeypair -alias probe -keyalg RSA -keysize 2048 -validity 1 -keystore "$RUNNER_TEMP/qa.p12" -storepass android -dname 'CN=Android Test'
for apk in Flycast-Duo-unsigned.apk harness.apk; do
  "$bt/apksigner" sign --ks "$RUNNER_TEMP/qa.p12" --ks-pass pass:android --key-pass pass:android "$apk"
done
test -c /dev/kvm
sudo setfacl -m "u:$(id -un):rw" /dev/kvm || sudo chown "$(id -u)" /dev/kvm
export ANDROID_USER_HOME="$HOME/.android"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd -n test -k "$sys" --device pixel_4 --force --path "$ANDROID_AVD_HOME/test.avd"
test -s "$ANDROID_AVD_HOME/test.avd/config.ini"
if [[ ! -s "$ANDROID_AVD_HOME/test.ini" ]]; then
  printf 'avd.ini.encoding=UTF-8\npath=%s/test.avd\ntarget=android-%s\n' "$ANDROID_AVD_HOME" "$api" > "$ANDROID_AVD_HOME/test.ini"
fi
sed -i '/^disk.dataPartition.size/d' "$ANDROID_AVD_HOME/test.avd/config.ini"
echo 'disk.dataPartition.size=2048M' >>"$ANDROID_AVD_HOME/test.avd/config.ini"
emulator -list-avds | grep -Fx test
adb start-server
emulator -avd test -partition-size 2048 -memory 2048 -no-window -no-snapshot -no-boot-anim -no-audio -gpu swiftshader -camera-front none -camera-back none -no-metrics >boot.log 2>&1 &
pid=$!
trap 'tail -n 28 boot.log; adb emu kill || true' EXIT
for n in {1..100}; do
  kill -0 "$pid"
  if [[ $(adb shell getprop sys.boot_completed 2>/dev/null | tr -d "\r") == 1 ]]; then break; fi
  sleep 2
done
adb shell getprop ro.build.version.release
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 36
adb shell getprop ro.dalvik.vm.native.bridge
adb shell getprop ro.product.cpu.abilist
adb shell input keyevent 82
adb install -g --abi arm64-v8a Flycast-Duo-unsigned.apk
adb install harness.apk
adb logcat -c
timeout 110 adb shell am instrument -w io.github.krystovirus.flycastduo.qa/.Probe | tee result.log || true
adb logcat -d -v brief 'DuoQA:I' 'AndroidRuntime:E' 'DEBUG:F' 'libc:F' 'flycast:I' '*:S' | tail -n 120
grep -q DUO_PROBE_OK result.log
