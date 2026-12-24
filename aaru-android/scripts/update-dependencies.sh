#!/usr/bin/env bash
# After changing a version in gradle/libs.versions.toml: rewrites the lockfiles, records the
# checksum of every file the build downloads, and checks vulnerabilities and licences.
# Read the diff before committing it: a new checksum is trusted the first time it is seen.
set -euo pipefail
cd "$(dirname "$0")/.."

# An empty Gradle home: what is cached already is not downloaded, so it would get no checksum, and
# the build would then stop on any other machine.
export GRADLE_USER_HOME="$PWD/build/update-dependencies"
rm -rf "$GRADLE_USER_HOME"
clean_up() {
    ./gradlew --stop >/dev/null || true
    # Gradle lets go of its files a moment after it stops.
    for _ in 1 2 3 4 5; do rm -rf "$GRADLE_USER_HOME" 2>/dev/null && return; sleep 2; done
    echo "left behind: $GRADLE_USER_HOME" >&2
}
trap clean_up EXIT

# Start from no checksums, so that packages no longer used do not stay trusted.
python3 - <<'PY'
import pathlib, re
path = pathlib.Path("gradle/verification-metadata.xml")
path.write_text(re.sub(r"<components>.*</components>", "<components/>", path.read_text(), flags=re.S))
PY

./gradlew --no-configuration-cache --no-build-cache -I scripts/resolve-all.init.gradle.kts \
    --write-locks --write-verification-metadata sha256 \
    resolveEverything spotlessCheck detekt test :core:rules:koverVerify \
    :app:verifyRoborazziDevDebug :feature:library:verifyRoborazziDebug :feature:search:verifyRoborazziDebug :feature:welcome:verifyRoborazziDebug \
    :app:lintBetaDebug :app:assembleBetaDebug :app:assembleDevDebug \
    :app:assembleProdRelease :core:data:assembleDebugAndroidTest

aapt2=$(sed -nE 's/.*name="aapt2" version="([^"]+)".*/\1/p' gradle/verification-metadata.xml)
./gradlew --no-configuration-cache -I scripts/resolve-all.init.gradle.kts -Paapt2="$aapt2" \
    --write-verification-metadata sha256 :app:resolveAapt2

python3 scripts/check-dependencies.py
