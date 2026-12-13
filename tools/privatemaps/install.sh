#!/usr/bin/env bash
# Install the newest built APK with Google Play as installer, so Android Auto in real cars lists it.
# Usage: tools/privatemaps/install.sh [release|debug] [adb serial]
set -euo pipefail
kind=${1:-release}
cd "$(dirname "$0")/../../android/app/build/outputs/apk/fdroid/$kind"
apk=$(ls -t PrivateMaps-*.apk | head -1)
adb=${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools/adb
serial=${2:+-s $2}
pkg=app.privatemaps.fdroid
[ "$kind" = debug ] && pkg=app.privatemaps.fdroid.debug
$adb $serial install -r -i com.android.vending "$apk"
# Fail loudly if the system ignored the installer label.
$adb $serial shell pm list packages -i "$pkg" | grep -q "installer=com.android.vending" \
  || { echo "installer label NOT set for $pkg" >&2; exit 1; }
echo "installed $apk as a Play Store install"
