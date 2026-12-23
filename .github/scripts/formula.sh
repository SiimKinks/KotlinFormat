#!/bin/sh
# formula.sh <version> <release dir> [<url>]: prints the Homebrew formula for the files that package.sh wrote. They are
# downloaded from the GitHub release unless another URL is given.
set -eu
version=$1
sums=$2/SHA256SUMS
url=${3:-https://github.com/SiimKinks/KotlinFormat/releases/download/v$version}

archive() {
    file=kotlinformat-$version-$1.tar.gz
    sum=$(awk -v file="$file" '$2 == file { print $1 }' "$sums")
    if [ -z "$sum" ]; then
        echo "$sums has no $file" >&2
        exit 1
    fi
    printf '      url "%s"\n      sha256 "%s"' "$url/$file" "$sum"
}

macos_arm64=$(archive macos-arm64)
macos_x64=$(archive macos-x64)
linux_arm64=$(archive linux-arm64)
linux_x64=$(archive linux-x64)

cat <<EOF
class Kotlinformat < Formula
  desc "Formatter for Kotlin code"
  homepage "https://github.com/SiimKinks/KotlinFormat"
  version "$version"
  license "Apache-2.0"

  on_macos do
    on_arm do
$macos_arm64
    end
    on_intel do
$macos_x64
    end
  end

  on_linux do
    on_arm do
$linux_arm64
    end
    on_intel do
$linux_x64
    end
  end

  def install
    bin.install "kotlinformat"
  end

  test do
    assert_equal "kotlinformat #{version}", shell_output("#{bin}/kotlinformat --version").strip
  end
end
EOF
