#!/bin/sh
# package.sh <version> <executables dir> <IntelliJ plugin zip> <output dir>: writes the files of a GitHub release.
set -eu
version=$1
root=$(cd "$(dirname "$0")/../.." && pwd)
executables=$(cd "$2" && pwd)
plugin=$3
mkdir -p "$4"
out=$(cd "$4" && pwd)
# Workflow artifacts lose the permission to run a file.
chmod +x "$executables"/*/kotlinformat*
for platform in linux-arm64 linux-x64 macos-arm64 macos-x64; do
    tar -czf "$out/kotlinformat-$version-$platform.tar.gz" \
        -C "$executables/$platform" kotlinformat -C "$root" LICENSE
done
zip -qj "$out/kotlinformat-$version-windows-x64.zip" "$executables/windows-x64/kotlinformat.exe" "$root/LICENSE"
(cd "$executables" && zip -q "$out/kotlinformat-$version-all-platforms.zip" */kotlinformat*)
cp "$plugin" "$out/kotlinformat-intellij-$version.zip"
cd "$out"
shasum -a 256 kotlinformat-* >SHA256SUMS
