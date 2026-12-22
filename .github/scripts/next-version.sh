#!/bin/sh
# next-version.sh <released version>: puts the snapshot version that follows it in Cargo.toml and Cargo.lock, and
# prints it.
set -eu
released=$1
cd "$(dirname "$0")/../../rust"
number=${released%%-*}
case $released in
*-*) next=$number-SNAPSHOT ;;
*) next=${number%.*}.$((${number##*.} + 1))-SNAPSHOT ;;
esac
export released next
perl -0pi -e 's/^version = "\Q$ENV{released}\E"$/version = "$ENV{next}"/m or die "not at $ENV{released}\n"' Cargo.toml
perl -0pi -e 's/^(name = "kotlinformat"\nversion = )"\Q$ENV{released}\E"$/$1"$ENV{next}"/m or die "not at $ENV{released}\n"' \
    Cargo.lock
echo "$next"
