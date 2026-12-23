#!/usr/bin/env bash
# After changing a version in gradle/libs.versions.toml: rewrites the lockfiles, records the
# checksum of every file the build downloads, and checks vulnerabilities and licences.
# Read the diff before committing it: a new checksum is trusted the first time it is seen.
set -euo pipefail
cd "$(dirname "$0")/.."

# Start from no checksums, so that packages no longer used do not stay trusted.
python3 - <<'PY'
import pathlib, re
path = pathlib.Path("gradle/verification-metadata.xml")
path.write_text(re.sub(r"<components>.*</components>", "<components/>", path.read_text(), flags=re.S))
PY

./gradlew --no-configuration-cache -I scripts/resolve-all.init.gradle.kts \
    --write-locks --write-verification-metadata sha256 \
    resolveEverything spotlessCheck detekt test :core:rules:koverVerify \
    :app:verifyRoborazziDevDebug :app:lintBetaDebug :app:assembleBetaDebug :app:assembleDevDebug \
    :app:assembleProdRelease :core:data:assembleDebugAndroidTest

aapt2=$(sed -nE 's/.*name="aapt2" version="([^"]+)".*/\1/p' gradle/verification-metadata.xml)
./gradlew --no-configuration-cache -I scripts/resolve-all.init.gradle.kts -Paapt2="$aapt2" \
    --write-verification-metadata sha256 :app:resolveAapt2

python3 scripts/check-dependencies.py
