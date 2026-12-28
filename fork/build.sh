#!/bin/bash
# Builds the fork's APK, under its own app id so it installs beside Vela. The signing key stays outside the project.
set -e
cd "$(dirname "$0")/.."
export JAVA_HOME=${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}
export VELA_KEYSTORE_PATH="$HOME/.android/vela-fork.jks" VELA_KEYSTORE_PASSWORD="$(cat "$HOME/.android/vela-fork.pass")" VELA_KEY_ALIAS=vela
exec ./gradlew --no-daemon --max-workers=4 -PappId=dev.wayfinder.vela "${@:-:app:assembleRelease}"
