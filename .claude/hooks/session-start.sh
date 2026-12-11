#!/bin/bash
# SessionStart hook: make Gradle builds, lint and unit tests work on a fresh
# Claude Code cloud container. Idempotent and safe to run on every session start.
set -euo pipefail

# Async: the session starts immediately while this prepares the toolchain in the
# background (first container ~1 min). A build/lint/test started before it
# finishes may briefly miss the SDK platform or the pre-fetched dependencies.
echo '{"async": true, "asyncTimeout": 600000}'

cd "${CLAUDE_PROJECT_DIR:-.}"

# --- Locate the Android SDK and make it discoverable to Gradle ---------------
# Gradle reads the SDK path from local.properties (git-ignored, so absent on a
# fresh checkout) or from ANDROID_HOME / ANDROID_SDK_ROOT.
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}"
if [ -d "$SDK" ]; then
  if [ -n "${CLAUDE_ENV_FILE:-}" ]; then
    {
      echo "export ANDROID_HOME=\"$SDK\""
      echo "export ANDROID_SDK_ROOT=\"$SDK\""
    } >> "$CLAUDE_ENV_FILE"
  fi
  grep -qs '^sdk.dir=' local.properties 2>/dev/null || echo "sdk.dir=$SDK" >> local.properties

  # Platform the project compiles against (compileSdk 37). A fresh container may
  # ship only android-36; install 37 if no android-37* platform is present.
  if ! ls -d "$SDK"/platforms/android-37* >/dev/null 2>&1; then
    sdkmanager="$SDK/cmdline-tools/latest/bin/sdkmanager"
    if [ -x "$sdkmanager" ]; then
      yes | "$sdkmanager" --licenses >/dev/null 2>&1 || true
      "$sdkmanager" "platforms;android-37" "build-tools;36.0.0"
    fi
  fi
fi

# --- Pre-fetch Gradle dependencies so the first build/lint/test is fast ------
# The hash file lives in the Gradle home (outside the repo), so it disappears
# together with the cached dependencies when a fresh container starts. The
# fetch then runs once per container, and is skipped on resume/clear/compact
# and whenever none of the listed files changed.
hashes="${GRADLE_USER_HOME:-$HOME/.gradle}/.session-start.sha256"
if ! sha256sum --check --status "$hashes" 2>/dev/null; then
  rm -f "$hashes"
  ./gradlew --no-daemon :app:dependencies --configuration debugRuntimeClasspath >/dev/null
  mkdir -p "$(dirname "$hashes")"
  sha256sum \
    .claude/hooks/session-start.sh \
    gradle/libs.versions.toml \
    app/build.gradle.kts \
    gradle/wrapper/gradle-wrapper.properties \
    2>/dev/null > "$hashes" || rm -f "$hashes"
fi
