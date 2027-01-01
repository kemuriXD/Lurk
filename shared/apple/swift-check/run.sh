#!/bin/bash
# Builds the exported core as Xcode would, links Check.swift against it and runs that in a simulator.
# Usage: run.sh ios|tvos [system version], without a version on the newest one
set -euo pipefail

min=18.0 # LurkSdk.APPLE_MIN
case "${1:-}" in
    ios) sdk=iphonesimulator setting=IPHONEOS_DEPLOYMENT_TARGET runtime=iOS ;;
    tvos) sdk=appletvsimulator setting=TVOS_DEPLOYMENT_TARGET runtime=tvOS ;;
    *) echo "Usage: $0 ios|tvos [system version]" >&2; exit 2 ;;
esac

cd "$(dirname "$0")/../../.."
out="$PWD/shared/apple/build/swift-check/$1"
rm -rf "$out"
mkdir -p "$out"

# What Xcode sets for a build phase.
env CONFIGURATION=Debug SDK_NAME="$sdk$min" ARCHS=arm64 TARGET_BUILD_DIR="$out" BUILT_PRODUCTS_DIR="$out" \
    FRAMEWORKS_FOLDER_PATH=Frameworks ENABLE_USER_SCRIPT_SANDBOXING=NO \
    DEPLOYMENT_TARGET_SETTING_NAME="$setting" "$setting=$min" \
    ./gradlew :shared:apple:embedSwiftExportForXcode --stacktrace

maps=()
while IFS= read -r map; do maps+=(-Xcc "-fmodule-map-file=$map"); done < <(find "$out" -name '*.modulemap')

# Only a file of this name may have code outside of functions when there are several.
cp shared/apple/swift-check/Check.swift "$out/main.swift"

# The storage driver mentions two SQLite calls that Apple leaves out. Xcode strips such dead code too.
xcrun --sdk "$sdk" swiftc -swift-version 5 -target "arm64-apple-$1$min-simulator" \
    -I "$out" "${maps[@]}" -L "$out" -lLurkShared -lsqlite3 -Xlinker -dead_strip \
    -o "$out/check" "$out/main.swift" apps/apple/common/Models/ChatRowModel.swift

# The first device of the wanted or else the newest system, which is the one the Kotlin tests pick.
device=$(xcrun simctl list devices available | awk -v runtime="$runtime" -v version="${2:-}" '
    /^-- / { wanted = ($2 == runtime && (version == "" || $3 == version)); next }
    wanted && match($0, /[0-9A-F-]{36}/) { id = substr($0, RSTART, RLENGTH); wanted = 0 }
    END { print id }')
xcrun simctl spawn --standalone "$device" "$out/check"
