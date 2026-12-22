#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
profile=$(mktemp -d "${TMPDIR:-/tmp}/kotlinformat-pgo.XXXXXXXX")
trap 'rm -rf "$profile"' EXIT
host=$(rustc -vV | sed -n 's/^host: //p')
llvm="$(rustc --print sysroot)/lib/rustlib/$host/bin/llvm-profdata"
if [ ! -x "$llvm" ]; then
    echo 'Install llvm-tools with rustup component add llvm-tools' >&2
    exit 2
fi
RUSTFLAGS="-Cprofile-generate=$profile" cargo build --locked --release --bin kotlinformat --target-dir "$profile/build"
train() {
    "$profile/build/release/kotlinformat" --check --no-cache "$@" || [ "$?" -eq 1 ]
}
train ..
mkdir "$profile/fixtures"
cp ../core/src/test/resources/fixtures/*.kt ../core/src/test/resources/fixtures/*.kts "$profile/fixtures/"
train "$profile/fixtures"
"$llvm" merge -o "$profile/merged.profdata" "$profile"/*.profraw
RUSTFLAGS="-Cprofile-use=$profile/merged.profdata" cargo build --locked --release --bin kotlinformat --target-dir target/pgo
