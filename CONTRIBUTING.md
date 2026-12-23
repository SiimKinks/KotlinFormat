# Contributing to KotlinFormat

[docs/DESIGN.md](docs/DESIGN.md) is the reference for formatting behavior: the output contract, the pipeline, every
rewrite rule and layout decision, and configuration. Read it before changing the formatter, and update it in the same
change as any rule, layout or option change.

## Build

The formatter is written in Rust. The Gradle and IDE plugins are written in Kotlin and bundle its executable, which
their builds compile with Cargo. Building everything takes a current stable Rust toolchain and a JDK 21 toolchain. The
commands below run from the repository root.

```sh
cargo build --locked --release --manifest-path rust/Cargo.toml   # rust/target/release/kotlinformat
cargo test --locked --manifest-path rust/Cargo.toml
./gradlew build
./gradlew format
```

- `cargo test` covers the rules, layout, options, cache and command line, and runs every fixture. CI also requires
  `cargo fmt --check` and `cargo clippy --locked --all-targets -- -D warnings` to pass in `rust/`.
- `./gradlew build` builds the executable and the Gradle plugin, runs the plugin's tests, and fails when a Kotlin file
  in this repository is not formatted. It doesn't run the Rust tests.
- `./gradlew format` formats this repository with the formatter built from these sources. Run it before finishing any
  change to a Kotlin file.
- `./gradlew -p intellij-plugin buildPlugin` builds the IDE plugin. `intellij-plugin` is a Gradle build of its own
  that includes this one, so `./gradlew build` never downloads an IDE.

The plugins' builds bundle the executable for the computer they run on. To bundle all supported platforms, pass
`-Pkotlinformat.binaries=<dir>` with a directory that holds `linux-arm64/kotlinformat`, `linux-x64/kotlinformat`,
`macos-arm64/kotlinformat` and `macos-x64/kotlinformat`. The build fails when one is missing. Every CI run keeps these
files as its artifacts.

The version of the formatter and both plugins is the `version` in `rust/Cargo.toml`. After changing it, run
`cargo update --workspace --offline` in `rust/`, which updates `Cargo.lock` to match. Builds with `--locked` fail until
then.

For a profile-guided build on Unix, install `rustup component add llvm-tools` and run `rust/verification/profile.sh`. It
trains on this repository and its fixtures and produces `rust/target/pgo/release/kotlinformat`. Keep benchmark inputs
separate from that training set.

## Modules

| Module | Contents |
|---|---|
| `rust` | The formatter and its command line. Its Gradle project provides the executables that the plugins bundle |
| `gradle-plugin` | Gradle plugin with the `kotlinformat` and `kotlinformatCheck` tasks, published as `com.siimkinks.kotlinformat:kotlinformat-plugin` |
| `intellij-plugin` | Plugin for IntelliJ IDEA and Android Studio. It is not published |
| `compiler-trees` | Prints the Kotlin compiler's syntax trees, to compare the formatter's with. Only a test tool |

## Changing the formatter

- Every layout or rule change needs fixtures in `rust/tests/fixtures`: `<name>.input.kt` and `<name>.expected.kt`, plus
  `<name>.kotlinformat` for options other than the defaults. Review generated expected files by hand.
- A layout or rule change reformats this repository too. Run `./gradlew format` and keep the reformatted sources in
  the same change.
- Run the formatter on real code with the `corpus` example (below). It must report zero failures.
- Rule order is part of the output contract. Append new rules deliberately.

## Continuous integration

`.github/workflows/ci.yml` runs on every push to `main` and every pull request:

- the Rust tests on every platform the plugins bundle an executable for, followed by a build of that executable, and the
  Rust format and lint checks
- the `corpus` check and the syntax tree comparison on a pinned commit of kotlinx.coroutines
- `./gradlew build`, which includes the check that this repository is formatted, and the IDE plugin's tests and build,
  with the executables of all platforms bundled
- the Gradle plugin's tests on Apple silicon as well. The Rust tests for Apple silicon run in that job too, and its
  executable is built on an Intel Mac, so no other job waits for one of GitHub's scarce Apple silicon machines

It pins the Rust version in `RUSTUP_TOOLCHAIN`. `verifyPlugin` doesn't run in CI.

## Releasing

Change the version from `<version>-SNAPSHOT` to `<version>` and push it to `main`. When every CI job has passed, CI

1. tags that commit `v<version>` and creates a GitHub release with the files below, which CI built and tested in the same
   run
2. commits the Homebrew formula for the release, `Formula/kotlinformat.rb`, and the next version, `1.0.1-SNAPSHOT` after
   `1.0.0`, to `main`, so pull before you continue

A version with a suffix, such as `1.0.0-rc.1`, becomes a prerelease and is followed by `1.0.0-SNAPSHOT`. Once the formula
has a stable version, prereleases don't change it. A version that already has a tag is never released again. When a job
fails, for example because GitHub had no machine for it, re-run the failed jobs and the release continues.

| File | Contents |
|---|---|
| `kotlinformat-<version>-<platform>.tar.gz` | The command for one platform |
| `kotlinformat-<version>-all-platforms.zip` | The commands for all platforms, for `-Pkotlinformat.binaries` |
| `kotlinformat-intellij-<version>.zip` | The IDE plugin |
| `SHA256SUMS` | Checksums of the files above |

Every CI run builds these files and keeps them as its `release` artifact, so a run on a snapshot version shows what a
release would contain. Each run also installs the command from these files with Homebrew, through a formula written by the
same script, `.github/scripts/formula.sh`.

## Testing

- `cargo test` formats each fixture, which must give its expected file, stay unchanged when formatted again, and format
  to the same output after its whitespace is randomly perturbed.
- The `corpus` example formats every Kotlin file under one or more directories, with the default options and at
  `maxLineLength = 60`. It fails when formatting fails or a second run changes the output, and reports which node types
  are most often still copied through. A shallow clone of
  [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) is a good corpus.

  ```sh
  cargo run --release --locked --manifest-path rust/Cargo.toml --example corpus -- path/to/code
  ```
- The `compare_trees` example compares the parser's syntax trees with those of the Kotlin compiler. Run it after
  changing the parser or upgrading `kotlin` in `gradle/libs.versions.toml`, in a shell that reports a failure anywhere
  in a pipeline. Set `src` to the absolute path of another directory of Kotlin sources to compare a larger corpus.

  ```sh
  set -o pipefail
  src=$PWD/rust/tests/fixtures
  ./gradlew -q :compiler-trees:run --args="$src" |
    cargo run --quiet --locked --manifest-path rust/Cargo.toml --example compare_trees -- "$src"
  ```
- The `cmp` example compares output with a directory of expected files with the same relative paths, with the default
  options at the given width. Both directories should contain only the Kotlin files under test. Pass the expected
  directory twice to check idempotence.

  ```sh
  cargo run --release --locked --manifest-path rust/Cargo.toml --example cmp -- INPUT EXPECTED 120
  ```
- `./gradlew -p intellij-plugin test` runs the IDE plugin's tests in a headless IDE, which Gradle downloads once. They
  reformat and save real files through the IDE with the executable built from these sources.
  `./gradlew -p intellij-plugin verifyPlugin` checks the plugin's use of IDE classes against the oldest IDE it
  supports and the latest stable IntelliJ IDEA, which Gradle downloads once per release. Format on save extends a class
  of the IDE's `impl` package, which a new IDE release may change, so run it when a new IDE version comes out and before
  a release. `"-PverifierIde=<path to an installed IDE>"` adds that IDE to the check, and
  `./gradlew -p intellij-plugin runIde` starts an IDE with the plugin installed.

## License

By contributing, you agree that your contributions are licensed under the [Apache License 2.0](LICENSE).
